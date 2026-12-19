package de.stevee.greggame.infrastructure.network;

import de.stevee.greggame.domain.crafting.RecipeRegistry;
import de.stevee.greggame.domain.inventory.InventoryPins;
import de.stevee.greggame.domain.item.AutoFarming;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.domain.quest.StoryArchive;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import de.stevee.greggame.infrastructure.persistence.SaveService;
import de.stevee.greggame.application.service.TutorialService;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class MultiplayerServiceTest {
    private static final int HANDSHAKE_MAGIC = 0x4752474D;
    private static final int PROTOCOL_VERSION = 12;

    @Test
    void networkSnapshotSharesWorldStateButPreservesClientUiPreferences() throws Exception {
        ContentBootstrap.initialize();
        SaveService saves = SaveService.getInstance();
        int originalWood = Items.Wood.getQuantity();
        var originalPins = InventoryPins.snapshot();
        var originalAutoFarm = AutoFarming.snapshot();
        int originalTutorialStep = TutorialService.getInstance().getCurrentStep();
        boolean originalTutorialComplete = TutorialService.getInstance().isCompleted();
        int sharedWood = originalWood < Items.Wood.getCapacity() ? originalWood + 1 : originalWood - 1;
        try {
            Items.Wood.restoreQuantity(sharedWood);
            var jobs = Map.of(Items.Wood, 2, Items.Sand, 4);
            AutoFarming.restore(jobs);
            byte[] snapshot = saves.exportNetworkSnapshot();
            AutoFarming.restore(Map.of());
            Items.Wood.restoreQuantity(originalWood);
            InventoryPins.restore(java.util.List.of(Items.Planks.id()));

            saves.applyNetworkSnapshot(snapshot);

            assertEquals(sharedWood, Items.Wood.getQuantity());
            assertEquals(jobs, AutoFarming.snapshot());
            assertEquals(java.util.List.of(Items.Planks.id()), InventoryPins.snapshot());
        } finally {
            Items.Wood.restoreQuantity(originalWood);
            AutoFarming.restore(originalAutoFarm);
            InventoryPins.restore(originalPins);
            TutorialService.getInstance().restoreSequence(originalTutorialStep, originalTutorialComplete);
        }
    }

    @Test
    void hostAcceptsVersionedPeerAndValidatesCraftRequest() throws Exception {
        ContentBootstrap.initialize();
        MultiplayerService multiplayer = MultiplayerService.getInstance();
        multiplayer.leave();
        int port = multiplayer.host(0);
        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(8_000);
            DataInputStream input = new DataInputStream(socket.getInputStream());
            DataOutputStream output = new DataOutputStream(socket.getOutputStream());
            output.writeInt(HANDSHAKE_MAGIC);
            output.writeInt(PROTOCOL_VERSION);
            output.writeUTF(MultiplayerService.contentFingerprint());
            output.flush();
            boolean accepted = input.readBoolean();
            String rejectionReason = input.readUTF();
            assertTrue(accepted, rejectionReason);
            assertEquals(1, readFrame(input).type(), "Host sends a world snapshot before accepting commands");

            int toolQuantity = Items.Omnitool.getQuantity();
            var originalJobs = AutoFarming.snapshot();
            try {
                AutoFarming.restore(Map.of());
                Items.Omnitool.restoreQuantity(1);
                sendFarmJob(output, Items.Wood.id(), true);
                await(() -> multiplayer.processHostCommands() > 0, "Host did not start wood farming");
                sendFarmJob(output, Items.Sand.id(), true);
                await(() -> multiplayer.processHostCommands() > 0, "Host did not start sand farming");
                assertEquals(Map.of(Items.Wood, 0, Items.Sand, 0), AutoFarming.snapshot());
                sendFarmJob(output, Items.Wood.id(), false);
                await(() -> multiplayer.processHostCommands() > 0, "Host did not stop wood farming");
                assertEquals(Map.of(Items.Sand, 0), AutoFarming.snapshot());
            } finally {
                Items.Omnitool.restoreQuantity(toolQuantity);
                AutoFarming.restore(originalJobs);
            }

            var recipe = RecipeRegistry.all().iterator().next();
            var processes = ProcessManager.getInstance();
            var originalProcesses = processes.getActive();
            ByteArrayOutputStream commandBytes = new ByteArrayOutputStream();
            try (DataOutputStream command = new DataOutputStream(commandBytes)) {
                command.writeUTF("test-craft-request");
                command.writeUTF(recipe.getId());
                command.writeLong(1);
            }
            writeFrame(output, (byte) 2, commandBytes.toByteArray());
            await(() -> multiplayer.processHostCommands() > 0, "Host did not queue the craft command");
            Frame response;
            do {
                response = readFrame(input);
            } while (response.type() == 1 || response.type() == 8);
            assertEquals(9, response.type());
            try (DataInputStream result = new DataInputStream(
                    new java.io.ByteArrayInputStream(response.payload()))) {
                assertEquals("test-craft-request", result.readUTF());
                result.readBoolean();
                result.readUTF();
            }
            processes.getActive().stream().filter(process -> !originalProcesses.contains(process))
                    .forEach(processes::cancel);
            ByteArrayOutputStream batchBytes = new ByteArrayOutputStream();
            try (DataOutputStream batch = new DataOutputStream(batchBytes)) {
                batch.writeInt(2);
                batch.writeUTF("batch-request-1");
                batch.writeUTF("unknown-recipe-1");
                batch.writeLong(1);
                batch.writeUTF("batch-request-2");
                batch.writeUTF("unknown-recipe-2");
                batch.writeLong(1);
            }
            writeFrame(output, (byte) 12, batchBytes.toByteArray());
            await(() -> multiplayer.processHostCommands() > 0, "Host did not queue the craft batch");
            java.util.Set<String> rejectedBatchIds = new java.util.HashSet<>();
            while (rejectedBatchIds.size() < 2) {
                Frame batchResponse = readFrame(input);
                if (batchResponse.type() != 9) continue;
                try (DataInputStream result = new DataInputStream(
                        new java.io.ByteArrayInputStream(batchResponse.payload()))) {
                    rejectedBatchIds.add(result.readUTF());
                    assertFalse(result.readBoolean(), "Unknown recipes should receive host rejection");
                    assertFalse(result.readUTF().isBlank());
                }
            }
            assertEquals(java.util.Set.of("batch-request-1", "batch-request-2"), rejectedBatchIds);

            var quests = QuestService.getInstance();
            var previousProgress = quests.snapshot();
            var previousPins = InventoryPins.snapshot();
            int planks = Items.Planks.getQuantity();
            int coal = Items.Coal.getQuantity();
            int wood = Items.Wood.getQuantity();
            try {
                quests.restore(QuestService.ProgressSnapshot.empty());
                var pinBytes = new ByteArrayOutputStream();
                try (var pin = new DataOutputStream(pinBytes)) {
                    pin.writeUTF(Items.Wood.id());
                }
                writeFrame(output, (byte) 14, pinBytes.toByteArray());
                await(() -> multiplayer.processHostCommands() > 0, "Host did not receive guest pin credit");
                assertEquals(1, quests.getProgress("side.pin-item", 0));
                assertEquals(previousPins, InventoryPins.snapshot(), "Guest pinning should preserve the host's inventory order");

                Items.Planks.restoreQuantity(0);
                Items.Coal.restoreQuantity(0);
                quests.recordItemProduced(Items.Wood.id(), 5);
                var claimBytes = new ByteArrayOutputStream();
                try (var claim = new DataOutputStream(claimBytes)) {
                    claim.writeUTF("main.starter-wood");
                }
                writeFrame(output, (byte) 15, claimBytes.toByteArray());
                await(() -> multiplayer.processHostCommands() > 0, "Host did not receive reward claim");
                writeFrame(output, (byte) 15, claimBytes.toByteArray());
                await(() -> multiplayer.processHostCommands() > 0, "Host did not receive repeated claim");
                assertEquals(QuestService.RewardStatus.CLAIMED, quests.getRewardStatus("main.starter-wood"));
                assertEquals("last-shift", StoryArchive.claimedReward("main.starter-wood").id());
                assertEquals(1, StoryArchive.available().size(), "Repeated requests grant the shared chapter only once");
                assertEquals(0, Items.Planks.getQuantity());
                assertEquals(0, Items.Coal.getQuantity());

                Items.Wood.restoreQuantity(3);
                var maxBytes = new ByteArrayOutputStream();
                try (var max = new DataOutputStream(maxBytes)) {
                    max.writeInt(1);
                    max.writeUTF("maximum-craft");
                    max.writeUTF("Planks");
                    max.writeLong(0);
                }
                writeFrame(output, (byte) 12, maxBytes.toByteArray());
                await(() -> multiplayer.processHostCommands() > 0, "Host did not receive the maximum request");
                var started = processes.getActive().stream().filter(process -> !originalProcesses.contains(process))
                        .findFirst().orElseThrow();
                assertEquals(3, started.getParallel(), "The host must compute the maximum from its current stock");
            } finally {
                processes.getActive().stream().filter(process -> !originalProcesses.contains(process))
                        .forEach(processes::cancel);
                Items.Wood.restoreQuantity(wood);
                Items.Planks.restoreQuantity(planks);
                Items.Coal.restoreQuantity(coal);
                quests.restore(previousProgress);
            }
        } finally {
            multiplayer.leave();
        }
        assertEquals(MultiplayerService.Mode.LOCAL, multiplayer.getMode());
    }

    private static void sendFarmJob(DataOutputStream output, String itemId, boolean active) throws Exception {
        var bytes = new ByteArrayOutputStream();
        try (var command = new DataOutputStream(bytes)) {
            command.writeUTF(itemId);
            command.writeBoolean(active);
        }
        writeFrame(output, (byte) 16, bytes.toByteArray());
    }

    @Test
    void clientJoinsSnapshotHostAndSubmitsCraftRequest() throws Exception {
        ContentBootstrap.initialize();
        MultiplayerService multiplayer = MultiplayerService.getInstance();
        multiplayer.leave();
        CountDownLatch batchReceived = new CountDownLatch(1);
        CountDownLatch farmBatchReceived = new CountDownLatch(1);
        CountDownLatch allowResponses = new CountDownLatch(1);
        try (ServerSocket listener = new ServerSocket(0)) {
            Thread fakeHost = new Thread(() -> serveOneClient(
                    listener, batchReceived, farmBatchReceived, allowResponses),
                    "fake-multiplayer-host");
            fakeHost.setDaemon(true);
            fakeHost.start();
            multiplayer.join("127.0.0.1", listener.getLocalPort());
            await(() -> multiplayer.getMode() != MultiplayerService.Mode.CONNECTING,
                    "Client connection did not resolve");

            assertEquals(MultiplayerService.Mode.CLIENT, multiplayer.getMode(), multiplayer.pollNotification());
            await(multiplayer::hasSynchronizedClock, "Client did not synchronize its clock");
            assertTrue(multiplayer.getClockOffsetMillis() >= 2_000
                    && multiplayer.getClockOffsetMillis() <= 4_000,
                    "Clock offset should reflect the fake host's shifted clock");
            int woodAtJoin = Items.Wood.getQuantity();
            assertEquals(1, multiplayer.getRemoteProcesses().size());
            var remoteProcess = multiplayer.getRemoteProcesses().getFirst();
            assertEquals("remote-process-1", remoteProcess.id());
            assertEquals("Remote test recipe", remoteProcess.recipeName());
            assertTrue(remoteProcess.elapsedTicks() >= 250);
            Thread.sleep(150);
            long interpolatedTicks = multiplayer.getRemoteProcesses().getFirst().elapsedTicks();
            assertTrue(interpolatedTicks > 250 && interpolatedTicks < 300,
                    "Client should interpolate from the host's elapsed-tick anchor, not process creation time");
            assertEquals(woodAtJoin, Items.Wood.getQuantity(),
                    "Visual process interpolation must not mutate shared inventory");
            var processPanel = new de.stevee.greggame.presentation.terminal.panel.ProcessPanel("Processes");
            processPanel.update();
            assertEquals(1, processPanel.getList().getItemCount());
            assertEquals("Remote test recipe",
                    processPanel.getList().getItemAt(0).recipeName());
            var recipe = RecipeRegistry.all().iterator().next();
            assertTrue(multiplayer.requestCraft(recipe, 1));
            assertTrue(multiplayer.requestCraftMaximum(recipe));
            assertEquals(2, multiplayer.getPendingCraftRequests().size());
            assertEquals(2, multiplayer.getRemoteProcesses().stream()
                    .filter(MultiplayerService.RemoteProcess::isPendingConfirmation).count());
            Thread.sleep(120);
            assertTrue(multiplayer.getRemoteProcesses().stream()
                    .filter(MultiplayerService.RemoteProcess::isPendingConfirmation)
                    .allMatch(process -> process.elapsedTicks() > 0),
                    "Pending crafts should simulate visually while awaiting the host");
            assertTrue(batchReceived.await(8, TimeUnit.SECONDS), "Host did not receive a craft batch");
            allowResponses.countDown();
            await(() -> multiplayer.getPendingCraftRequests().isEmpty(),
                    "Host acceptance did not resolve the pending request");
            await(() -> multiplayer.getRemoteProcesses().stream().anyMatch(process ->
                            process.id().equals("remote-process-2")
                                    && process.state() == de.stevee.greggame.domain.process.ProcessState.STALLED),
                    "Authoritative process state event did not reconcile the running timer");
            long stalledTicks = multiplayer.getRemoteProcesses().stream()
                    .filter(process -> process.id().equals("remote-process-2"))
                    .findFirst().orElseThrow().elapsedTicks();
            Thread.sleep(120);
            assertEquals(stalledTicks, multiplayer.getRemoteProcesses().stream()
                    .filter(process -> process.id().equals("remote-process-2"))
                    .findFirst().orElseThrow().elapsedTicks(),
                    "Stalled processes must stop visual interpolation");
            await(() -> multiplayer.getPendingCraftRequests().isEmpty(),
                    "Host accept/reject responses did not resolve all pending requests");
            assertTrue(multiplayer.getPendingCraftRequests().isEmpty());
            for (int i = 0; i < 200; i++) assertTrue(multiplayer.requestFarm(Items.Wood));
            assertTrue(farmBatchReceived.await(8, TimeUnit.SECONDS),
                    "Rapid gather input should be sent as a batch");
            await(() -> {
                String notice = multiplayer.pollNotification(false);
                assertNotEquals("Gathered Wood x200", notice, "Farming success should be silent when disabled");
                return "Gathered Wood x1 (inventory full)".equals(notice);
            }, "The client should still report partial results caused by a full inventory");
            assertEquals(MultiplayerService.Mode.CLIENT, multiplayer.getMode(),
                    "Gathering quickly must not disconnect the client");
            assertEquals(woodAtJoin, Items.Wood.getQuantity(),
                    "Host-confirmed visual processes must not run gameplay callbacks on the client");
        } finally {
            multiplayer.leave();
        }
        assertEquals(MultiplayerService.Mode.LOCAL, multiplayer.getMode());
    }

    private static void serveOneClient(ServerSocket listener, CountDownLatch batchReceived,
                                       CountDownLatch farmBatchReceived, CountDownLatch allowResponses) {
        try (Socket socket = listener.accept()) {
            socket.setSoTimeout(8_000);
            DataInputStream input = new DataInputStream(socket.getInputStream());
            DataOutputStream output = new DataOutputStream(socket.getOutputStream());
            assertEquals(HANDSHAKE_MAGIC, input.readInt());
            assertEquals(PROTOCOL_VERSION, input.readInt());
            assertFalse(input.readUTF().isBlank());
            output.writeBoolean(true);
            output.writeUTF("");
            output.flush();
            byte[] snapshot = SaveService.getInstance().exportNetworkSnapshot();
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            try (DataOutputStream data = new DataOutputStream(body)) {
                data.writeLong(1);
                long hostNow = System.currentTimeMillis() + 3_000;
                data.writeLong(hostNow);
                data.writeInt(snapshot.length);
                data.write(snapshot);
                data.writeInt(1);
                data.writeUTF("remote-process-1");
                data.writeUTF("Remote test recipe");
                data.writeUTF("test-machine");
                data.writeLong(2);
                data.writeLong(1_000);
                data.writeLong(250);
                data.writeUTF("RUNNING");
                data.writeUTF("Processing");
                data.writeLong(hostNow - 120_000);
            }
            writeFrame(output, (byte) 1, body.toByteArray());

            Frame request;
            do {
                request = readFrame(input);
                if (request.type() == 10) {
                    try (DataInputStream ping = new DataInputStream(
                            new java.io.ByteArrayInputStream(request.payload()))) {
                        long id = ping.readLong();
                        long clientSent = ping.readLong();
                        ByteArrayOutputStream pongBytes = new ByteArrayOutputStream();
                        try (DataOutputStream pong = new DataOutputStream(pongBytes)) {
                            pong.writeLong(id);
                            pong.writeLong(clientSent);
                            pong.writeLong(System.currentTimeMillis() + 3_000);
                            pong.writeLong(System.currentTimeMillis() + 3_000);
                        }
                        writeFrame(output, (byte) 11, pongBytes.toByteArray());
                    }
                }
            } while (request.type() == 10);
            assertEquals(12, request.type(), "Client must send queued crafts in one batch");
            List<String> requestIds = new java.util.ArrayList<>();
            try (DataInputStream craftBatch = new DataInputStream(
                    new java.io.ByteArrayInputStream(request.payload()))) {
                int count = craftBatch.readInt();
                assertEquals(2, count);
                for (int i = 0; i < count; i++) {
                    requestIds.add(craftBatch.readUTF());
                    assertFalse(craftBatch.readUTF().isBlank());
                    assertEquals(i == 0 ? 1 : 0, craftBatch.readLong());
                }
                assertEquals(0, craftBatch.available());
            }
            batchReceived.countDown();
            assertTrue(allowResponses.await(8, TimeUnit.SECONDS), "Test did not release craft responses");
            for (int craftCount = 0; craftCount < requestIds.size(); craftCount++) {
                String requestId = requestIds.get(craftCount);
                ByteArrayOutputStream resultBytes = new ByteArrayOutputStream();
                try (DataOutputStream result = new DataOutputStream(resultBytes)) {
                    result.writeUTF(requestId);
                    result.writeBoolean(craftCount == 0);
                    result.writeUTF(craftCount == 0 ? "" : "Not craftable");
                    if (craftCount == 0) {
                        result.writeUTF("remote-process-2");
                        result.writeUTF("Accepted test recipe");
                        result.writeUTF("test-machine");
                        result.writeLong(1);
                        result.writeLong(1_000);
                        result.writeLong(0);
                        result.writeUTF("RUNNING");
                        result.writeUTF("Processing");
                        result.writeLong(System.currentTimeMillis() + 3_000);
                    }
                }
                writeFrame(output, (byte) 9, resultBytes.toByteArray());
                if (craftCount == 0) {
                    ByteArrayOutputStream eventBytes = new ByteArrayOutputStream();
                    try (DataOutputStream event = new DataOutputStream(eventBytes)) {
                        event.writeLong(System.currentTimeMillis() + 3_000);
                        event.writeUTF("remote-process-2");
                        event.writeUTF("Accepted test recipe");
                        event.writeUTF("test-machine");
                        event.writeLong(1);
                        event.writeLong(1_000);
                        event.writeLong(17);
                        event.writeUTF("STALLED");
                        event.writeUTF("Waiting for power");
                        event.writeLong(System.currentTimeMillis() + 3_000);
                    }
                    writeFrame(output, (byte) 8, eventBytes.toByteArray());
                }
            }
            do {
                request = readFrame(input);
                if (request.type() == 10) {
                    try (DataInputStream ping = new DataInputStream(
                            new java.io.ByteArrayInputStream(request.payload()))) {
                        long id = ping.readLong();
                        long clientSent = ping.readLong();
                        ByteArrayOutputStream pongBytes = new ByteArrayOutputStream();
                        try (DataOutputStream pong = new DataOutputStream(pongBytes)) {
                            pong.writeLong(id);
                            pong.writeLong(clientSent);
                            pong.writeLong(System.currentTimeMillis() + 3_000);
                            pong.writeLong(System.currentTimeMillis() + 3_000);
                        }
                        writeFrame(output, (byte) 11, pongBytes.toByteArray());
                    }
                }
            } while (request.type() == 10);
            assertEquals(13, request.type(), "Rapid farm actions must be batched");
            try (DataInputStream farmBatch = new DataInputStream(
                    new java.io.ByteArrayInputStream(request.payload()))) {
                assertEquals(1, farmBatch.readInt());
                assertEquals(Items.Wood.id(), farmBatch.readUTF());
                assertEquals(200, farmBatch.readLong());
                assertEquals(0, farmBatch.available());
            }
            farmBatchReceived.countDown();
            writeFrame(output, (byte) 3, "Gathered Wood x200".getBytes(
                    java.nio.charset.StandardCharsets.UTF_8));
            writeFrame(output, (byte) 3, "Gathered Wood x1 (inventory full)".getBytes(
                    java.nio.charset.StandardCharsets.UTF_8));
            Thread.sleep(2_000);
        } catch (Exception exception) {
            throw new AssertionError("Fake host failed", exception);
        }
    }

    private static void writeFrame(DataOutputStream output, byte type, byte[] payload) throws Exception {
        synchronized (output) {
            output.writeInt(payload.length + 1);
            output.writeByte(type);
            output.write(payload);
            output.flush();
        }
    }

    private static Frame readFrame(DataInputStream input) throws Exception {
        int length = input.readInt();
        assertTrue(length > 0 && length <= 64 * 1024 * 1024);
        byte type = input.readByte();
        return new Frame(type, input.readNBytes(length - 1));
    }

    private static void await(java.util.function.BooleanSupplier condition, String failure) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) return;
            Thread.sleep(20);
        }
        fail(failure);
    }

    private record Frame(byte type, byte[] payload) { }
}
