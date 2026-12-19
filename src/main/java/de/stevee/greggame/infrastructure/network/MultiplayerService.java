package de.stevee.greggame.infrastructure.network;

import de.stevee.greggame.application.service.PlayerActions;

import static de.stevee.greggame.shared.util.StreamLists.toReadOnlyList;

import de.stevee.greggame.domain.crafting.CraftMultiplier;
import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RecipeRegistry;
import de.stevee.greggame.domain.fluid.Fluid;
import de.stevee.greggame.domain.fluid.FluidRegistry;
import de.stevee.greggame.domain.item.AutoFarming;
import de.stevee.greggame.domain.machine.PassiveProcessing;
import de.stevee.greggame.domain.machine.NanochipComplex;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.ItemRegistry;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.HeatingCoil;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.MachineRegistry;
import de.stevee.greggame.domain.machine.ItemLogistics;
import de.stevee.greggame.domain.machine.SteamSupply;
import de.stevee.greggame.domain.machine.module.Module;
import de.stevee.greggame.domain.machine.module.Modules;
import de.stevee.greggame.domain.machine.structure.MachinePart;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.process.GameProcess;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.process.ProcessState;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import de.stevee.greggame.domain.state.GameStateLock;
import de.stevee.greggame.domain.crafting.autocrafting.AutoCraftingService;
import de.stevee.greggame.application.service.HeatingCoilService;
import de.stevee.greggame.infrastructure.persistence.SaveService;
import lombok.Getter;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.UUID;

/**
 * Direct TCP peer sessions. The host is the sole simulation and persistence authority.
 */
public final class MultiplayerService implements AutoCloseable {
    private static final int HANDSHAKE_MAGIC = 0x4752474D;
    private static final int PROTOCOL_VERSION = 12;
    private static final long MAXIMUM_CRAFT_REQUEST = 0;
    private static final int MAX_COMMAND_BYTES = 4 * 1024;
    private static final int MAX_SNAPSHOT_BYTES = 64 * 1024 * 1024;
    private static final int MAX_PEERS = 16;
    private static final byte SNAPSHOT_MESSAGE = 1;
    private static final byte CRAFT_MESSAGE = 2;
    private static final byte RESULT_MESSAGE = 3;
    private static final byte FARM_MESSAGE = 4;
    private static final byte MACHINE_MESSAGE = 5;
    private static final byte AUTOCRAFT_MESSAGE = 6;
    private static final byte CANCEL_PROCESS_MESSAGE = 7;
    private static final byte PROCESS_EVENT_MESSAGE = 8;
    private static final byte CRAFT_RESULT_MESSAGE = 9;
    private static final byte CLOCK_PING_MESSAGE = 10;
    private static final byte CLOCK_PONG_MESSAGE = 11;
    private static final byte CRAFT_BATCH_MESSAGE = 12;
    private static final byte FARM_BATCH_MESSAGE = 13;
    private static final byte PINNED_ITEM_MESSAGE = 14;
    private static final byte QUEST_REWARD_MESSAGE = 15;
    private static final byte AUTO_FARM_MESSAGE = 16;
    private static final int MAX_CRAFT_BATCH_SIZE = 32;
    private static final int MAX_FARM_BATCH_SIZE = 32;
    private static final int MAX_FARM_BATCH_QUANTITY = 10_000;
    private static final long TICK_NANOS = TimeUnit.MILLISECONDS.toNanos(1_000 / GameProcess.TICKS_PER_SECOND);
    private static final MultiplayerService INSTANCE = new MultiplayerService();

    private final ExecutorService workers = Executors.newCachedThreadPool(task -> {
        Thread thread = new Thread(task, "greggame-multiplayer");
        thread.setDaemon(true);
        return thread;
    });
    private final ScheduledExecutorService broadcaster = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "greggame-multiplayer-snapshot");
        thread.setDaemon(true);
        return thread;
    });
    private final Set<PeerConnection> peers = ConcurrentHashMap.newKeySet();
    private final Semaphore peerSlots = new Semaphore(MAX_PEERS);
    private final ConcurrentLinkedQueue<String> notifications = new ConcurrentLinkedQueue<>();
    private final ArrayBlockingQueue<PendingCommand> pendingCommands = new ArrayBlockingQueue<>(512);
    private final AtomicLong networkSequence = new AtomicLong();
    private final AtomicLong sessionGeneration = new AtomicLong();
    private final AtomicLong clockPingSequence = new AtomicLong();
    private final Map<String, ProcessAnchor> remoteProcessAnchors = new ConcurrentHashMap<>();
    private final Map<String, PendingCraft> pendingCraftRequests = new ConcurrentHashMap<>();
    private final List<QueuedCraft> queuedCraftRequests = new ArrayList<>();
    private final Object craftBatchLock = new Object();
    private final Map<String, Long> queuedFarmRequests = new java.util.HashMap<>();
    private final Object farmBatchLock = new Object();
    private boolean farmBatchScheduled;
    private final Map<Long, ClockPing> clockPings = new ConcurrentHashMap<>();
    private final Map<String, ProcessState> publishedProcessStates = new ConcurrentHashMap<>();
    @Getter
    private volatile Mode mode = Mode.LOCAL;
    private volatile ServerSocket serverSocket;
    private volatile PeerConnection serverConnection;
    @Getter
    private volatile int hostPort = -1;
    private volatile long lastSnapshotNanos;
    @Getter
    private volatile long lastAppliedSequence;
    private volatile List<RemoteProcess> remoteProcesses = List.of();
    @Getter
    private volatile long clockOffsetMillis;
    private volatile long lastClockPingNanos;
    private volatile boolean clockSynchronized;

    private MultiplayerService() { }

    public static MultiplayerService getInstance() { return INSTANCE; }

    public boolean isHost() { return mode == Mode.HOST; }
    public boolean isClient() { return mode == Mode.CLIENT; }

    public List<RemoteProcess> getRemoteProcesses() {
        long now = System.nanoTime();
        List<RemoteProcess> displayProcesses = new ArrayList<>(remoteProcesses);
        pendingCraftRequests.forEach((id, pending) -> {
            long elapsed = Math.min(pending.durationTicks(),
                    Math.max(0, now - pending.startedNanos()) / TICK_NANOS);
            displayProcesses.add(new RemoteProcess("pending-" + id, pending.recipeName(),
                    pending.machineId(), pending.multiplier(), pending.durationTicks(), elapsed,
                    ProcessState.RUNNING, "Awaiting host confirmation", pending.startedAtEpochMillis()));
        });
        return displayProcesses.stream().map(process -> {
            if (process.isPendingConfirmation()) return process;
            ProcessAnchor anchor = remoteProcessAnchors.get(process.id());
            if (anchor == null || process.state() != ProcessState.RUNNING) return process;
            long predicted = Math.min(process.durationTicks(),
                    anchor.elapsedTicks() + Math.max(0, now - anchor.localAnchorNanos()) / TICK_NANOS);
            return withElapsed(process, predicted);
        }).collect(toReadOnlyList());
    }
    public Map<String, String> getPendingCraftRequests() {
        Map<String, String> names = new java.util.HashMap<>();
        pendingCraftRequests.forEach((id, request) -> names.put(id, request.recipeName()));
        return Map.copyOf(names);
    }

    public boolean hasSynchronizedClock() { return clockSynchronized; }

    public String getStatus() {
        return switch (mode) {
            case LOCAL -> "Offline";
            case HOST -> "Hosting on port " + hostPort + " (" + peers.size() + " connected)";
            case CONNECTING -> "Connecting...";
            case CLIENT -> "Connected to host";
        };
    }

    public List<String> getHostEndpoints() {
        int port = hostPort;
        if (!isHost() || port < 1) return List.of();
        var addresses = new java.util.LinkedHashSet<String>();
        try {
            var interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                var network = interfaces.nextElement();
                if (!network.isUp() || network.isLoopback()) continue;
                var entries = network.getInetAddresses();
                while (entries.hasMoreElements()) {
                    var address = entries.nextElement();
                    if (address.isLoopbackAddress() || address.isAnyLocalAddress()
                            || address.isLinkLocalAddress() || address.isMulticastAddress()) continue;
                    String ip = address.getHostAddress();
                    addresses.add(address instanceof java.net.Inet6Address ? "[" + ip + "]:" + port : ip + ":" + port);
                }
            }
        } catch (SocketException ignored) {
            // Keep any addresses found before an interface disappeared.
        }
        return addresses.stream().sorted(java.util.Comparator
                .comparing((String endpoint) -> endpoint.startsWith("["))
                .thenComparing(java.util.Comparator.naturalOrder())).collect(toReadOnlyList());
    }

    private void flushFarmBatch(PeerConnection expectedConnection) {
        List<FarmCommand> batch = new ArrayList<>();
        synchronized (farmBatchLock) {
            farmBatchScheduled = false;
            if (queuedFarmRequests.isEmpty()) return;
            var iterator = queuedFarmRequests.entrySet().iterator();
            while (iterator.hasNext() && batch.size() < MAX_FARM_BATCH_SIZE) {
                var entry = iterator.next();
                long chunk = Math.min(entry.getValue(), MAX_FARM_BATCH_QUANTITY);
                batch.add(new FarmCommand(entry.getKey(), chunk));
                if (entry.getValue() == chunk) iterator.remove();
                else entry.setValue(entry.getValue() - chunk);
            }
            if (!queuedFarmRequests.isEmpty()) {
                farmBatchScheduled = true;
                broadcaster.schedule(() -> flushFarmBatch(expectedConnection), 50, TimeUnit.MILLISECONDS);
            }
        }
        if (mode != Mode.CLIENT || serverConnection != expectedConnection
                || expectedConnection.isClosed()) {
            notifications.add("Queued gather requests could not be sent: host is disconnected");
            return;
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(bytes)) {
                output.writeInt(batch.size());
                for (FarmCommand request : batch) {
                    output.writeUTF(request.itemId());
                    output.writeLong(request.quantity());
                }
            }
            expectedConnection.send(FARM_BATCH_MESSAGE, bytes.toByteArray());
        } catch (IOException exception) {
            notifications.add("Gather batch failed: " + safeMessage(exception));
            expectedConnection.close();
        }
    }

    public synchronized int host(int port) throws IOException {
        if (port < 0 || port > 65_535) throw new IllegalArgumentException("Port must be between 0 and 65535");
        if (mode != Mode.LOCAL) throw new IllegalStateException("Leave the current multiplayer session first");
        ContentBootstrap.initialize();
        ServerSocket opened = new ServerSocket();
        opened.setReuseAddress(true);
        opened.bind(new InetSocketAddress(port), 16);
        serverSocket = opened;
        hostPort = opened.getLocalPort();
        mode = Mode.HOST;
        sessionGeneration.incrementAndGet();
        lastSnapshotNanos = 0;
        publishedProcessStates.clear();
        synchronized (craftBatchLock) { queuedCraftRequests.clear(); }
        synchronized (farmBatchLock) {
            queuedFarmRequests.clear();
            farmBatchScheduled = false;
        }
        ProcessManager.getInstance().getAll().forEach(process ->
                publishedProcessStates.put(process.getId(), process.getState()));
        workers.execute(() -> acceptPeers(opened));
        notifications.add("Hosting multiplayer on port " + hostPort);
        return hostPort;
    }

    public synchronized void join(String host, int port) {
        Objects.requireNonNull(host, "Host address is required");
        if (host.isBlank()) throw new IllegalArgumentException("Host address is required");
        if (port < 1 || port > 65_535) throw new IllegalArgumentException("Port must be between 1 and 65535");
        if (mode != Mode.LOCAL) throw new IllegalStateException("Leave the current multiplayer session first");
        ContentBootstrap.initialize();
        synchronized (GameStateLock.LOCK) {
            if (PassiveProcessing.hasManualProcesses()) {
                throw new IllegalStateException("Finish or cancel local processes before joining a shared world");
            }
            mode = Mode.CONNECTING;
            PassiveProcessing.cancelRunningBatches();
        }
        long generation = sessionGeneration.incrementAndGet();
        workers.execute(() -> connectToHost(host.trim(), port, generation));
    }

    public synchronized void leave() {
        Mode previous = mode;
        sessionGeneration.incrementAndGet();
        mode = Mode.LOCAL;
        lastAppliedSequence = 0;
        remoteProcesses = List.of();
        remoteProcessAnchors.clear();
        pendingCraftRequests.clear();
        synchronized (craftBatchLock) { queuedCraftRequests.clear(); }
        synchronized (farmBatchLock) {
            queuedFarmRequests.clear();
            farmBatchScheduled = false;
        }
        clockPings.clear();
        publishedProcessStates.clear();
        clockOffsetMillis = 0;
        clockSynchronized = false;
        lastClockPingNanos = 0;
        PeerConnection client = serverConnection;
        serverConnection = null;
        if (client != null) client.close();
        for (PeerConnection peer : List.copyOf(peers)) peer.close();
        peers.clear();
        pendingCommands.clear();
        ServerSocket server = serverSocket;
        serverSocket = null;
        hostPort = -1;
        closeQuietly(server);
        if (previous != Mode.LOCAL) notifications.add("Left multiplayer session; local simulation resumed");
    }

    public boolean requestCraft(Recipe recipe, long multiplier) {
        if (multiplier < 1) {
            throw new IllegalArgumentException("Craft quantity must be from 1 to " + CraftMultiplier.MAXIMUM);
        }
        return queueCraft(recipe, multiplier);
    }

    public boolean requestCraftMaximum(Recipe recipe) {
        return queueCraft(recipe, MAXIMUM_CRAFT_REQUEST);
    }

    private boolean queueCraft(Recipe recipe, long multiplier) {
        Objects.requireNonNull(recipe, "Recipe is required");
        if (mode == Mode.CONNECTING) {
            notifications.add("Wait for the host connection before requesting a craft");
            return true;
        }
        if (mode != Mode.CLIENT) return false;
        PeerConnection connection = serverConnection;
        if (connection == null || connection.isClosed()) {
            notifications.add("Craft request failed: multiplayer host is disconnected");
            return true;
        }
        String requestId = UUID.randomUUID().toString();
        boolean maximum = multiplier == MAXIMUM_CRAFT_REQUEST;
        Recipe.Plan plan = maximum ? recipe.getPlan() : recipe.getPlan(multiplier);
        long previewQuantity = maximum ? Math.max(1, plan.parallel()) : multiplier;
        String machineId = plan.machine() == null ? recipe.getRequiredMachine().id() : plan.machine().id();
        long durationTicks = plan.durationTicks() > 0 ? plan.durationTicks()
                : Math.max(1, recipe.getCraftDurationTicks());
        long nowNanos = System.nanoTime();
        pendingCraftRequests.put(requestId, new PendingCraft(recipe.displayName(), machineId, previewQuantity,
                durationTicks, nowNanos, System.currentTimeMillis()));
        QueuedCraft queued = new QueuedCraft(requestId, recipe.getId(), multiplier);
        synchronized (craftBatchLock) {
            queuedCraftRequests.add(queued);
            if (queuedCraftRequests.size() >= MAX_CRAFT_BATCH_SIZE) {
                broadcaster.execute(() -> flushCraftBatch(connection));
            } else {
                broadcaster.schedule(() -> flushCraftBatch(connection), 50, TimeUnit.MILLISECONDS);
            }
        }
        notifications.add("Craft request pending: " + recipe.displayName());
        return true;
    }

    public boolean requestFarm(Item item) {
        Objects.requireNonNull(item, "Item is required");
        if (mode == Mode.CONNECTING) {
            notifications.add("Wait for the host connection before gathering resources");
            return true;
        }
        if (mode != Mode.CLIENT) return false;
        PeerConnection connection = serverConnection;
        if (connection == null || connection.isClosed()) {
            notifications.add("Gather request failed: multiplayer host is disconnected");
            return true;
        }
        synchronized (farmBatchLock) {
            queuedFarmRequests.merge(item.id(), 1L,
                    (current, added) -> Math.min(MAX_FARM_BATCH_QUANTITY, current + added));
            if (!farmBatchScheduled) {
                farmBatchScheduled = true;
                broadcaster.schedule(() -> flushFarmBatch(connection), 50, TimeUnit.MILLISECONDS);
            }
        }
        return true;
    }

    public boolean requestMachineAction(Machine machine, MachineAction action,
                                        String argument, String secondary, long amount) {
        Objects.requireNonNull(machine, "Machine is required");
        Objects.requireNonNull(action, "Machine action is required");
        if (mode == Mode.CONNECTING) {
            notifications.add("Wait for the host connection before changing a machine");
            return true;
        }
        if (mode != Mode.CLIENT) return false;
        return sendRemoteRequest(MACHINE_MESSAGE, output -> {
            output.writeUTF(machine.id());
            output.writeUTF(action.name());
            output.writeUTF(Objects.requireNonNullElse(argument, ""));
            output.writeUTF(Objects.requireNonNullElse(secondary, ""));
            output.writeLong(amount);
        }, "machine action");
    }

    public boolean requestAutoFarm(Item item, boolean active) {
        if (mode == Mode.CONNECTING) {
            notifications.add("Wait for the host connection before changing auto farming");
            return true;
        }
        if (mode != Mode.CLIENT) return false;
        return sendRemoteRequest(AUTO_FARM_MESSAGE, output -> {
            output.writeUTF(item.id());
            output.writeBoolean(active);
        }, "auto farming selection");
    }

    public boolean requestAutoCraft(AutoCraftAction action, String patternId,
                                    String name, String recipeId, long quantity) {
        Objects.requireNonNull(action, "Auto-crafting action is required");
        if (mode == Mode.CONNECTING) {
            notifications.add("Wait for the host connection before changing auto-crafting");
            return true;
        }
        if (mode != Mode.CLIENT) return false;
        return sendRemoteRequest(AUTOCRAFT_MESSAGE, output -> {
            output.writeUTF(action.name());
            output.writeUTF(Objects.requireNonNullElse(patternId, ""));
            output.writeUTF(Objects.requireNonNullElse(name, ""));
            output.writeUTF(Objects.requireNonNullElse(recipeId, ""));
            output.writeLong(quantity);
        }, "auto-crafting action");
    }

    public void requestCancelProcess(String processId) {
        Objects.requireNonNull(processId, "Process ID is required");
        if (mode == Mode.CONNECTING) return;
        if (mode != Mode.CLIENT) return;
        sendRemoteRequest(CANCEL_PROCESS_MESSAGE, output -> output.writeUTF(processId),
                "cancel process");
    }

    public void reportPinnedItem(Item item) {
        if (mode == Mode.CLIENT) {
            sendRemoteRequest(PINNED_ITEM_MESSAGE, output -> output.writeUTF(item.id()), "pin credit");
        }
    }

    public boolean requestQuestReward(String questId) {
        if (mode == Mode.CONNECTING) {
            notifications.add("Wait for the host connection before claiming quest rewards");
            return true;
        }
        if (mode != Mode.CLIENT) return false;
        return sendRemoteRequest(QUEST_REWARD_MESSAGE, output -> output.writeUTF(questId), "quest reward claim");
    }

    public String pollNotification() { return notifications.poll(); }

    public String pollNotification(boolean showFarmingSuccess) {
        String notice;
        do {
            notice = pollNotification();
        } while (!showFarmingSuccess && notice != null && notice.startsWith("Gathered ")
                && !notice.endsWith(" (inventory full)"));
        return notice;
    }

    public int processHostCommands() {
        if (mode != Mode.HOST) return 0;
        int processed = 0;
        PendingCommand pending;
        while (processed < 32 && (pending = pendingCommands.poll()) != null) {
            processed++;
            if (mode != Mode.HOST || pending.peer().isClosed()) continue;
            try {
                handleCommand(pending);
            } catch (IOException | RuntimeException exception) {
                if (pending.type() == CRAFT_MESSAGE || pending.type() == CRAFT_BATCH_MESSAGE) {
                    rejectCraftFrame(pending.peer(), pending.type(), pending.payload(), safeMessage(exception));
                } else {
                    sendResult(pending.peer(), "Request rejected: " + safeMessage(exception));
                }
            }
        }
        return processed;
    }

    public void publishIfHost() {
        sendClockPingIfClient();
        if (mode != Mode.HOST || peers.isEmpty()) return;
        publishProcessEvents();
        long now = System.nanoTime();
        if (now - lastSnapshotNanos < TimeUnit.MILLISECONDS.toNanos(750)) return;
        lastSnapshotNanos = now;
        workers.execute(this::broadcastSnapshot);
    }

    private void acceptPeers(ServerSocket listener) {
        while (mode == Mode.HOST && !listener.isClosed()) {
            try {
                Socket socket = listener.accept();
                socket.setTcpNoDelay(true);
                workers.execute(() -> handleNewPeer(socket));
            } catch (IOException exception) {
                if (!listener.isClosed()) notifications.add("Multiplayer listener stopped: " + safeMessage(exception));
                break;
            }
        }
    }

    private void handleNewPeer(Socket socket) {
        boolean slotReserved = false;
        PeerConnection peer = null;
        try {
            socket.setSoTimeout(10_000);
            DataInputStream input = new DataInputStream(socket.getInputStream());
            DataOutputStream output = new DataOutputStream(socket.getOutputStream());
            int magic = input.readInt();
            int version = input.readInt();
            String fingerprint = input.readUTF();
            String rejection = null;
            if (magic != HANDSHAKE_MAGIC) rejection = "Invalid multiplayer handshake";
            else if (version != PROTOCOL_VERSION) rejection = "Incompatible multiplayer protocol version";
            else if (!contentFingerprint().equals(fingerprint)) rejection = "Game content differs from the host";
            else if (!peerSlots.tryAcquire()) rejection = "Host is full";
            else slotReserved = true;
            if (mode != Mode.HOST) rejection = "Host is no longer accepting peers";
            output.writeBoolean(rejection == null);
            output.writeUTF(rejection == null ? "" : rejection);
            output.flush();
            if (rejection != null) {
                if (slotReserved) peerSlots.release();
                closeQuietly(socket);
                return;
            }
            socket.setSoTimeout(0);
            byte[] snapshot = SaveService.getInstance().exportNetworkSnapshot();
            writeFrame(output, SNAPSHOT_MESSAGE,
                    encodeSnapshot(networkSequence.incrementAndGet(), System.currentTimeMillis(), snapshot,
                            ProcessManager.getInstance().getActive()));
            peer = new PeerConnection(socket, input, output, true);
            slotReserved = false;
            peers.add(peer);
            notifications.add("Peer connected (" + peers.size() + " total)");
            peer.startWriter();
            readHostMessages(peer);
        } catch (IOException | RuntimeException exception) {
            if (peer != null) peer.close();
            else if (slotReserved) peerSlots.release();
            closeQuietly(socket);
            if (mode == Mode.HOST) notifications.add("Peer connection rejected: " + safeMessage(exception));
        }
    }

    private void readHostMessages(PeerConnection peer) {
        try {
            while (mode == Mode.HOST && !peer.isClosed()) {
                Frame frame = readFrame(peer.input, MAX_COMMAND_BYTES);
                if (!peer.allowCommand()) {
                    sendResult(peer, "Request rate exceeded; some input was ignored");
                    continue;
                }
                if (frame.type() == CLOCK_PING_MESSAGE) {
                    handleClockPing(peer, frame.payload());
                    continue;
                }
                if (frame.type() != CRAFT_MESSAGE && frame.type() != CRAFT_BATCH_MESSAGE && frame.type() != FARM_MESSAGE
                        && frame.type() != FARM_BATCH_MESSAGE
                        && frame.type() != MACHINE_MESSAGE && frame.type() != AUTOCRAFT_MESSAGE
                        && frame.type() != CANCEL_PROCESS_MESSAGE && frame.type() != PINNED_ITEM_MESSAGE
                        && frame.type() != QUEST_REWARD_MESSAGE && frame.type() != AUTO_FARM_MESSAGE) {
                    throw new IOException("Unsupported client message");
                }
                if (!pendingCommands.offer(new PendingCommand(frame.type(), frame.payload(), peer))) {
                    if (frame.type() == CRAFT_MESSAGE || frame.type() == CRAFT_BATCH_MESSAGE) {
                        rejectCraftFrame(peer, frame.type(), frame.payload(), "Host is busy; retry the request");
                        continue;
                    }
                    peer.enqueue(RESULT_MESSAGE, "Host is busy; retry the request".getBytes(StandardCharsets.UTF_8));
                }
            }
        } catch (EOFException ignored) {
            // A peer closing its socket is a normal session event.
        } catch (IOException | RuntimeException exception) {
            if (!peer.isClosed()) notifications.add("Peer disconnected: " + safeMessage(exception));
        } finally {
            peers.remove(peer);
            peer.close();
            if (mode == Mode.HOST) notifications.add("Peer disconnected (" + peers.size() + " remaining)");
        }
    }

    private void handleCommand(PendingCommand pending) throws IOException {
        try (DataInputStream command = new DataInputStream(new ByteArrayInputStream(pending.payload()))) {
            if (pending.type() == CRAFT_MESSAGE) {
                String requestId = command.readUTF();
                String recipeId = command.readUTF();
                long multiplier = command.readLong();
                requireNoTrailingData(command, "craft request");
                handleCraftRequest(pending.peer(), requestId, recipeId, multiplier);
            } else if (pending.type() == CRAFT_BATCH_MESSAGE) {
                List<CraftCommand> batch = readCraftBatch(command);
                requireNoTrailingData(command, "craft batch");
                for (CraftCommand craft : batch) {
                    handleCraftRequest(pending.peer(), craft.requestId(), craft.recipeId(), craft.multiplier());
                }
            } else if (pending.type() == FARM_MESSAGE) {
                String itemId = command.readUTF();
                requireNoTrailingData(command, "gather request");
                handleFarmRequest(pending.peer(), itemId, 1);
            } else if (pending.type() == FARM_BATCH_MESSAGE) {
                List<FarmCommand> batch = readFarmBatch(command);
                requireNoTrailingData(command, "gather batch");
                for (FarmCommand farm : batch) {
                    handleFarmRequest(pending.peer(), farm.itemId(), farm.quantity());
                }
            } else if (pending.type() == MACHINE_MESSAGE) {
                String machineId = command.readUTF();
                String action = command.readUTF();
                String argument = command.readUTF();
                String secondary = command.readUTF();
                long amount = command.readLong();
                requireNoTrailingData(command, "machine request");
                handleMachineRequest(pending.peer(), machineId, action, argument, secondary, amount);
            } else if (pending.type() == AUTOCRAFT_MESSAGE) {
                String action = command.readUTF();
                String patternId = command.readUTF();
                String name = command.readUTF();
                String recipeId = command.readUTF();
                long quantity = command.readLong();
                requireNoTrailingData(command, "auto-crafting request");
                handleAutoCraftRequest(pending.peer(), action, patternId, name, recipeId, quantity);
            } else if (pending.type() == CANCEL_PROCESS_MESSAGE) {
                String processId = command.readUTF();
                requireNoTrailingData(command, "cancel-process request");
                handleCancelProcess(pending.peer(), processId);
            } else if (pending.type() == PINNED_ITEM_MESSAGE) {
                String itemId = command.readUTF();
                requireNoTrailingData(command, "pin credit");
                if (ItemRegistry.get(itemId) == null) throw new IllegalArgumentException("Unknown inventory item");
                QuestService.getInstance().recordItemPinned(itemId);
            } else if (pending.type() == QUEST_REWARD_MESSAGE) {
                String questId = command.readUTF();
                requireNoTrailingData(command, "quest reward claim");
                boolean claimed = QuestService.getInstance().claimReward(questId);
                sendResult(pending.peer(), claimed ? "Quest rewards claimed" : "Quest rewards already claimed");
            } else if (pending.type() == AUTO_FARM_MESSAGE) {
                String itemId = command.readUTF();
                boolean active = command.readBoolean();
                requireNoTrailingData(command, "auto farming selection");
                AutoFarming.setActive(ItemRegistry.get(itemId), active);
            }
        }
    }

    private static void requireNoTrailingData(DataInputStream input, String command) throws IOException {
        if (input.available() != 0) throw new IOException("Trailing " + command + " data");
    }

    private void handleCraftRequest(PeerConnection peer, String requestId, String recipeId, long multiplier) {
        try {
            if (requestId.isBlank() || requestId.length() > 64) {
                throw new IllegalArgumentException("Invalid craft request identifier");
            }
            if (multiplier < MAXIMUM_CRAFT_REQUEST) {
                throw new IllegalArgumentException("Craft quantity is outside the supported range");
            }
            Recipe recipe = RecipeRegistry.get(recipeId);
            if (recipe == null) throw new IllegalArgumentException("Unknown recipe");
            GameProcess process;
            synchronized (GameStateLock.LOCK) {
                boolean maximum = multiplier == MAXIMUM_CRAFT_REQUEST;
                Recipe.Plan plan = maximum ? recipe.getPlan() : recipe.getPlan(multiplier);
                if (!plan.craftable()) throw new IllegalStateException(plan.reason());
                if (!maximum && plan.parallel() != multiplier) {
                    throw new IllegalStateException("Maximum is ×%,d. %s"
                            .formatted(plan.parallel(), plan.limitingCondition()));
                }
                process = maximum ? recipe.start(CraftMultiplier.MAXIMUM) : recipe.startWithMultiplier(multiplier);
            }
            if (process == null) throw new IllegalStateException("Recipe could not be started");
            broadcastProcessEvent(process);
            sendCraftResult(peer, requestId, true, "", process);
        } catch (RuntimeException exception) {
            sendCraftResult(peer, requestId, false, safeMessage(exception), null);
        }
    }

    private void handleFarmRequest(PeerConnection peer, String itemId, long requestedQuantity) {
        String result;
        try {
            if (requestedQuantity < 1 || requestedQuantity > MAX_FARM_BATCH_QUANTITY) {
                throw new IllegalArgumentException("Gather quantity is outside the supported range");
            }
            Item item = ItemRegistry.get(itemId);
            if (item == null || !item.farmable) throw new IllegalArgumentException("Unknown gatherable item");
            var tier = Items.highestOmnitoolTier();
            if (tier == null || tier.ordinal() < item.requiredTier) {
                throw new IllegalStateException("Required Omni Tool tier is unavailable");
            }
            long gathered;
            synchronized (GameStateLock.LOCK) {
                gathered = Math.min(requestedQuantity, item.getAvailableOutputCapacity());
                if (gathered > 0) {
                    item.farm(Math.toIntExact(gathered));
                }
            }
            if (gathered == 0) throw new IllegalStateException("No inventory capacity for " + item.displayName());
            result = "Gathered " + item.displayName() + " x" + gathered
                    + (gathered < requestedQuantity ? " (inventory full)" : "");
        } catch (RuntimeException exception) {
            result = "Gather request rejected: " + safeMessage(exception);
        }
        sendResult(peer, result);
    }

    private void handleMachineRequest(PeerConnection peer, String machineId, String actionName,
                                      String argument, String secondary, long amount) {
        String result;
        try {
            Machine machine = MachineRegistry.instanceById(machineId);
            if (machine == null || !machine.isInstance()
                    || machine.getDefinition().getOwnedInstance(machine.getInstanceNumber()) != machine) {
                throw new IllegalArgumentException("Unknown owned machine instance");
            }
            MachineAction action = MachineAction.valueOf(actionName);
            synchronized (GameStateLock.LOCK) {
                switch (action) {
                    case COLLECT_FLUID -> {
                        var fluid = FluidRegistry.get(argument);
                        if (fluid == null || amount < 1 || amount > 1_000_000_000L) {
                            throw new IllegalArgumentException("Invalid fluid collection request");
                        }
                        long collected = Math.min(amount, machine.getFluidTank().availableCapacity());
                        if (collected < 1) throw new IllegalStateException("No free fluid capacity");
                        machine.getFluidTank().add(fluid, collected);
                    }
                    case TRANSFER_FLUID -> {
                        var fluid = FluidRegistry.get(argument);
                        Machine destination = MachineRegistry.instanceById(secondary);
                        if (fluid == null || destination == null || destination == machine
                                || amount < 1 || amount > 1_000_000_000L) {
                            throw new IllegalArgumentException("Invalid fluid transfer request");
                        }
                        if (machine.getFluidTank().transferTo(destination.getFluidTank(), fluid, amount) < 1) {
                            throw new IllegalStateException("No available fluid or destination capacity");
                        }
                    }
                    case SET_PRODUCTION_PAUSED -> {
                        if (amount != 0 && amount != 1) throw new IllegalArgumentException("Invalid pause setting");
                        machine.setProductionPaused(amount == 1);
                    }
                    case SET_FLUID_LOGISTICS -> {
                        if (amount != 0 && amount != 1) throw new IllegalArgumentException("Invalid fluid logistics setting");
                        machine.setFluidLogisticsEnabled(amount == 1);
                    }
                    case SET_ITEM_LOGISTICS -> {
                        if (amount != 0 && amount != 1) throw new IllegalArgumentException("Invalid item logistics setting");
                        machine.setItemLogisticsEnabled(amount == 1);
                    }
                    case SET_ITEM_INPUT_LINK, SET_ITEM_OUTPUT_LINK -> {
                        Item item = ItemRegistry.get(argument);
                        if (item == null || amount < 0 || amount > ItemLogistics.MAX_RATE_PER_TICK) {
                            throw new IllegalArgumentException("Invalid item transport link");
                        }
                        if (action == MachineAction.SET_ITEM_INPUT_LINK) {
                            ItemLogistics.configure(secondary, machine.id(), item, Math.toIntExact(amount));
                        } else {
                            ItemLogistics.configure(machine.id(), secondary, item, Math.toIntExact(amount));
                        }
                    }
                    case SET_STEAM_SOURCE -> {
                        Machine source = MachineRegistry.instanceById(argument);
                        if (!argument.isEmpty() && source == null) throw new IllegalArgumentException("Steam boiler is missing");
                        SteamSupply.connect(machine, source);
                    }
                    case SET_REPEAT_RECIPE -> {
                        Recipe recipe = argument.isEmpty() ? null : RecipeRegistry.get(argument);
                        if (!argument.isEmpty() && recipe == null) throw new IllegalArgumentException("Unknown repeat recipe");
                        PassiveProcessing.configure(machine, recipe);
                    }
                    case NANOCHIP_CONTROL -> machine.nanochip().command(
                            NanochipComplex.Command.valueOf(argument), secondary, Math.toIntExact(amount));
                    case RUN_RECIPE, RUN_RECIPE_EXACT -> {
                        Recipe recipe = RecipeRegistry.get(argument);
                        if (recipe == null || amount < 1) throw new IllegalArgumentException("Invalid machine recipe");
                        GameProcess started = action == MachineAction.RUN_RECIPE_EXACT
                                ? recipe.startOnMachineExactly(machine, amount) : recipe.startOnMachine(machine, amount);
                        if (started == null) {
                            throw new IllegalStateException("Could not reserve recipe inputs or outputs");
                        }
                    }
                    case SET_HATCH_TIER -> de.stevee.greggame.application.service.MultiblockUpgrades.apply(machine,
                            de.stevee.greggame.application.service.MultiblockUpgrades.Kind.HATCH,
                            Energy.VF.valueOf(argument).ordinal());
                    case INSTALL_MULTIBLOCK_UPGRADE -> de.stevee.greggame.application.service.MultiblockUpgrades.apply(
                            machine, de.stevee.greggame.application.service.MultiblockUpgrades.Kind.valueOf(argument),
                            Math.toIntExact(amount));
                    case RENAME -> {
                        if (amount != 0 || !secondary.isEmpty()) {
                            throw new IllegalArgumentException("Invalid machine rename request");
                        }
                        machine.setCustomName(argument);
                    }
                    case SET_PART_COUNT -> {
                        if (amount < 0 || amount > 10_000) throw new IllegalArgumentException("Invalid part count");
                        machine.setPartCount(MachinePart.valueOf(argument), (int) amount);
                    }
                    case VALIDATE_ASSEMBLY -> {
                        if (!machine.isMultiblock()) throw new IllegalStateException("Machine is not a multiblock");
                        machine.validateAssembly();
                    }
                    case CLEAR_ASSEMBLY -> {
                        if (!machine.isMultiblock()) throw new IllegalStateException("Machine is not a multiblock");
                        machine.setCasing(null, 0);
                        for (MachinePart part : MachinePart.values()) machine.setPartCount(part, 0);
                    }
                    case SET_CASING -> {
                        if (!machine.isMultiblock() || argument.isBlank() || amount < 1 || amount > 10_000) {
                            throw new IllegalArgumentException("Invalid casing configuration");
                        }
                        machine.setCasing(argument, (int) amount);
                    }
                    case CONFIGURE_STANDARD -> PlayerActions.applyStandardAssembly(machine);
                    case ASSEMBLE_EXAMPLE -> {
                        if (!machine.isMultiblock()
                                || !machine.getAssembly().getDefinition().id().equals("Industrial Assembler")) {
                            throw new IllegalArgumentException("No example structure is available for this machine");
                        }
                        machine.setCasing("Stainless Steel Casing", 4);
                        machine.setPartCount(MachinePart.ENERGY_INPUT, 1);
                        machine.setPartCount(MachinePart.ITEM_INPUT, 1);
                        machine.setPartCount(MachinePart.ITEM_OUTPUT, 1);
                    }
                    case UPGRADE_COIL -> HeatingCoilService.upgrade(machine, HeatingCoil.valueOf(argument));
                    case INSTALL_MODULE -> {
                        if (machine.getModules().size() >= machine.getMaxModules()) {
                            throw new IllegalStateException("No free module slots on " + machine.displayName());
                        }
                        Module module = switch (argument) {
                            case "speed" -> Modules.speed();
                            case "energy" -> Modules.energy();
                            case "input" -> Modules.input();
                            default -> throw new IllegalArgumentException("Unknown module type");
                        };
                        machine.addModule(module);
                    }
                    case REMOVE_MODULE -> {
                        List<Module> modules = machine.getModules();
                        if (amount < 0 || amount >= modules.size()) {
                            throw new IllegalArgumentException("Unknown installed module");
                        }
                        machine.removeModule(modules.get((int) amount));
                    }
                }
            }
            result = "Updated " + machine.displayName();
        } catch (RuntimeException exception) {
            result = "Machine action rejected: " + safeMessage(exception);
        }
        sendResult(peer, result);
    }

    private void handleAutoCraftRequest(PeerConnection peer, String actionName, String patternId,
                                        String name, String recipeId, long quantity) {
        String result;
        try {
            AutoCraftAction action = AutoCraftAction.valueOf(actionName);
            AutoCraftingService service = AutoCraftingService.getInstance();
            switch (action) {
                case CREATE -> service.createPattern(name);
                case CONFIGURE -> {
                    if (quantity < 1 || quantity > Integer.MAX_VALUE) {
                        throw new IllegalArgumentException("Pattern quantity is outside the supported range");
                    }
                    Recipe recipe = RecipeRegistry.get(recipeId);
                    if (recipe == null) throw new IllegalArgumentException("Unknown recipe");
                    service.configure(patternId, name, recipe, quantity);
                }
                case RENAME -> service.rename(patternId, name);
                case COPY -> service.copy(patternId, name);
                case REQUEST -> service.request(patternId, quantity);
            }
            result = "Auto-crafting request accepted";
        } catch (RuntimeException exception) {
            result = "Auto-crafting request rejected: " + safeMessage(exception);
        }
        sendResult(peer, result);
    }

    private void handleCancelProcess(PeerConnection peer, String processId) {
        String result;
        try {
            GameProcess process = ProcessManager.getInstance().getActive().stream()
                    .filter(candidate -> candidate.getId().equals(processId)).findFirst().orElse(null);
            if (process == null || !ProcessManager.getInstance().cancel(process)) {
                throw new IllegalStateException("Process is no longer active");
            }
            result = "Cancelled host process " + process.getRecipeName();
        } catch (RuntimeException exception) {
            result = "Cancel request rejected: " + safeMessage(exception);
        }
        sendResult(peer, result);
    }

    private void sendResult(PeerConnection peer, String result) {
        peer.enqueue(RESULT_MESSAGE, result.getBytes(StandardCharsets.UTF_8));
    }

    private void sendCraftResult(PeerConnection peer, String requestId, boolean accepted,
                                 String reason, GameProcess process) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(bytes)) {
                output.writeUTF(requestId);
                output.writeBoolean(accepted);
                output.writeUTF(reason.length() > 1_024 ? reason.substring(0, 1_024) : reason);
                if (accepted) writeRemoteProcess(output, process);
            }
            peer.enqueue(CRAFT_RESULT_MESSAGE, bytes.toByteArray());
        } catch (IOException exception) {
            sendResult(peer, "Craft result could not be encoded: " + safeMessage(exception));
        }
    }

    private void rejectCraftFrame(PeerConnection peer, byte type, byte[] payload, String reason) {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(payload))) {
            if (type == CRAFT_BATCH_MESSAGE) {
                List<CraftCommand> batch = readCraftBatch(input);
                for (CraftCommand craft : batch) {
                    sendCraftResult(peer, craft.requestId(), false, reason, null);
                }
            } else {
                String requestId = input.readUTF();
                sendCraftResult(peer, requestId, false, reason, null);
            }
        } catch (IOException exception) {
            sendResult(peer, "Malformed craft request");
        }
    }

    private void flushCraftBatch(PeerConnection expectedConnection) {
        while (true) {
            List<QueuedCraft> batch;
            synchronized (craftBatchLock) {
                if (queuedCraftRequests.isEmpty()) return;
                int count = Math.min(MAX_CRAFT_BATCH_SIZE, queuedCraftRequests.size());
                batch = new ArrayList<>(queuedCraftRequests.subList(0, count));
                queuedCraftRequests.subList(0, count).clear();
            }
            if (mode != Mode.CLIENT || serverConnection != expectedConnection
                    || expectedConnection.isClosed()) {
                batch.forEach(request -> pendingCraftRequests.remove(request.requestId()));
                notifications.add("Queued craft requests could not be sent: host is disconnected");
                return;
            }
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                try (DataOutputStream output = new DataOutputStream(bytes)) {
                    output.writeInt(batch.size());
                    for (QueuedCraft request : batch) {
                        output.writeUTF(request.requestId());
                        output.writeUTF(request.recipeId());
                        output.writeLong(request.multiplier());
                    }
                }
                expectedConnection.send(CRAFT_BATCH_MESSAGE, bytes.toByteArray());
                notifications.add("Sent craft batch (" + batch.size() + " request(s)) to host");
            } catch (IOException exception) {
                batch.forEach(request -> pendingCraftRequests.remove(request.requestId()));
                notifications.add("Craft batch failed: " + safeMessage(exception));
                expectedConnection.close();
                return;
            }
        }
    }

    private static List<CraftCommand> readCraftBatch(DataInputStream input) throws IOException {
        int count = input.readInt();
        if (count < 1 || count > MAX_CRAFT_BATCH_SIZE) throw new IOException("Invalid craft batch size");
        List<CraftCommand> batch = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String requestId = input.readUTF();
            String recipeId = input.readUTF();
            long multiplier = input.readLong();
            if (requestId.isBlank() || requestId.length() > 64 || recipeId.isBlank()
                    || multiplier < MAXIMUM_CRAFT_REQUEST) {
                throw new IOException("Invalid craft request in batch");
            }
            batch.add(new CraftCommand(requestId, recipeId, multiplier));
        }
        return List.copyOf(batch);
    }

    private static List<FarmCommand> readFarmBatch(DataInputStream input) throws IOException {
        int count = input.readInt();
        if (count < 1 || count > MAX_FARM_BATCH_SIZE) throw new IOException("Invalid gather batch size");
        List<FarmCommand> batch = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String itemId = input.readUTF();
            long quantity = input.readLong();
            if (itemId.isBlank() || quantity < 1 || quantity > MAX_FARM_BATCH_QUANTITY) {
                throw new IOException("Invalid gather request in batch");
            }
            batch.add(new FarmCommand(itemId, quantity));
        }
        return List.copyOf(batch);
    }

    private void handleClockPing(PeerConnection peer, byte[] payload) throws IOException {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(payload))) {
            long pingId = input.readLong();
            long clientSentMillis = input.readLong();
            requireNoTrailingData(input, "clock ping");
            long hostReceivedMillis = System.currentTimeMillis();
            long hostSentMillis = System.currentTimeMillis();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(bytes)) {
                output.writeLong(pingId);
                output.writeLong(clientSentMillis);
                output.writeLong(hostReceivedMillis);
                output.writeLong(hostSentMillis);
            }
            peer.enqueue(CLOCK_PONG_MESSAGE, bytes.toByteArray());
        }
    }

    private void handleClockPong(byte[] payload) throws IOException {
        long receivedNanos = System.nanoTime();
        long receivedMillis = System.currentTimeMillis();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(payload))) {
            long pingId = input.readLong();
            long clientSentMillis = input.readLong();
            long hostReceivedMillis = input.readLong();
            long hostSentMillis = input.readLong();
            requireNoTrailingData(input, "clock pong");
            ClockPing ping = clockPings.remove(pingId);
            if (ping == null || ping.clientSentMillis() != clientSentMillis) return;
            long roundTripMillis = TimeUnit.NANOSECONDS.toMillis(receivedNanos - ping.sentNanos());
            if (roundTripMillis < 0 || roundTripMillis > 10_000) return;
            long offset = ((hostReceivedMillis - clientSentMillis)
                    + (hostSentMillis - receivedMillis)) / 2;
            clockOffsetMillis = clockOffsetMillis == 0 ? offset
                    : (clockOffsetMillis * 3 + offset) / 4;
            clockSynchronized = true;
        }
    }

    private void sendClockPingIfClient() {
        if (mode != Mode.CLIENT) return;
        long nowNanos = System.nanoTime();
        if (nowNanos - lastClockPingNanos < TimeUnit.SECONDS.toNanos(2)) return;
        PeerConnection connection = serverConnection;
        if (connection == null || connection.isClosed()) return;
        lastClockPingNanos = nowNanos;
        long pingId = clockPingSequence.incrementAndGet();
        long sentMillis = System.currentTimeMillis();
        clockPings.put(pingId, new ClockPing(sentMillis, nowNanos));
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(bytes)) {
                output.writeLong(pingId);
                output.writeLong(sentMillis);
            }
            connection.send(CLOCK_PING_MESSAGE, bytes.toByteArray());
            if (clockPings.size() > 16) {
                Long oldest = clockPings.keySet().stream().min(Long::compareTo).orElse(null);
                clockPings.remove(oldest);
            }
        } catch (IOException exception) {
            clockPings.remove(pingId);
            connection.close();
        }
    }

    private void connectToHost(String host, int port, long generation) {
        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, port), 5_000);
            socket.setTcpNoDelay(true);
            socket.setSoTimeout(10_000);
            DataInputStream input = new DataInputStream(socket.getInputStream());
            DataOutputStream output = new DataOutputStream(socket.getOutputStream());
            output.writeInt(HANDSHAKE_MAGIC);
            output.writeInt(PROTOCOL_VERSION);
            output.writeUTF(contentFingerprint());
            output.flush();
            boolean accepted = input.readBoolean();
            String reason = input.readUTF();
            if (!accepted) throw new IOException(reason.isBlank() ? "Host rejected the connection" : reason);
            socket.setSoTimeout(0);
            Frame initial = readFrame(input, MAX_SNAPSHOT_BYTES);
            if (initial.type() != SNAPSHOT_MESSAGE) throw new IOException("Host did not send a world snapshot");
            SnapshotData firstSnapshot = decodeSnapshot(initial.payload());
            synchronized (this) {
                if (sessionGeneration.get() != generation || mode != Mode.CONNECTING) {
                    closeQuietly(socket);
                    return;
                }
                SaveService.getInstance().applyNetworkSnapshot(firstSnapshot.payload());
                lastAppliedSequence = firstSnapshot.sequence();
                replaceRemoteProcesses(firstSnapshot.processes(), firstSnapshot.hostNowMillis(),
                        System.nanoTime());
                PeerConnection connection = new PeerConnection(socket, input, output, false);
                serverConnection = connection;
                mode = Mode.CLIENT;
                notifications.add("Joined shared world at " + host + ":" + port);
                workers.execute(() -> readClientMessages(connection));
            }
        } catch (IOException | RuntimeException exception) {
            closeQuietly(socket);
            synchronized (this) {
                if (sessionGeneration.get() == generation) {
                    mode = Mode.LOCAL;
                    serverConnection = null;
                    notifications.add("Could not join multiplayer: " + safeMessage(exception));
                }
            }
        }
    }

    private void readClientMessages(PeerConnection connection) {
        try {
            while (mode == Mode.CLIENT && !connection.isClosed()) {
                Frame frame = readFrame(connection.input, MAX_SNAPSHOT_BYTES);
                if (frame.type() == SNAPSHOT_MESSAGE) {
                    SnapshotData snapshot = decodeSnapshot(frame.payload());
                    if (snapshot.sequence() <= lastAppliedSequence) continue;
                    synchronized (this) {
                        if (mode != Mode.CLIENT || serverConnection != connection) continue;
                        SaveService.getInstance().applyNetworkSnapshot(snapshot.payload());
                        lastAppliedSequence = snapshot.sequence();
                        replaceRemoteProcesses(snapshot.processes(), snapshot.hostNowMillis(),
                                System.nanoTime());
                    }
                } else if (frame.type() == RESULT_MESSAGE) {
                    notifications.add(new String(frame.payload(), StandardCharsets.UTF_8));
                } else if (frame.type() == PROCESS_EVENT_MESSAGE) {
                    DecodedProcessEvent event = decodeProcessEvent(frame.payload());
                    updateRemoteProcess(event.process(), event.hostNowMillis(), System.nanoTime());
                } else if (frame.type() == CRAFT_RESULT_MESSAGE) {
                    handleCraftResult(frame.payload());
                } else if (frame.type() == CLOCK_PONG_MESSAGE) {
                    handleClockPong(frame.payload());
                } else {
                    throw new IOException("Unsupported host message");
                }
            }
        } catch (EOFException ignored) {
            // Host shutdown is handled by the common disconnect path below.
        } catch (IOException | RuntimeException exception) {
            if (!connection.isClosed()) notifications.add("Multiplayer synchronization stopped: "
                    + safeMessage(exception));
        } finally {
            if (serverConnection == connection) {
                serverConnection = null;
                if (mode == Mode.CLIENT) {
                    mode = Mode.LOCAL;
                    remoteProcesses = List.of();
                    remoteProcessAnchors.clear();
                    pendingCraftRequests.clear();
                    synchronized (craftBatchLock) { queuedCraftRequests.clear(); }
                    synchronized (farmBatchLock) {
                        queuedFarmRequests.clear();
                        farmBatchScheduled = false;
                    }
                    clockPings.clear();
                    clockSynchronized = false;
                    clockOffsetMillis = 0;
                    notifications.add("Host disconnected; local simulation resumed");
                }
            }
            connection.close();
        }
    }

    private void broadcastSnapshot() {
        if (mode != Mode.HOST || peers.isEmpty()) return;
        try {
            byte[] payload = SaveService.getInstance().exportNetworkSnapshot();
            byte[] message = encodeSnapshot(networkSequence.incrementAndGet(), System.currentTimeMillis(), payload,
                    ProcessManager.getInstance().getActive());
            for (PeerConnection peer : peers) peer.enqueue(SNAPSHOT_MESSAGE, message);
        } catch (IOException | RuntimeException exception) {
            notifications.add("Shared-world synchronization failed: " + safeMessage(exception));
        }
    }

    private void publishProcessEvents() {
        List<GameProcess> processes = ProcessManager.getInstance().getAll();
        Set<String> currentIds = ConcurrentHashMap.newKeySet();
        for (GameProcess process : processes) {
            currentIds.add(process.getId());
            ProcessState state = process.getState();
            ProcessState previous = publishedProcessStates.put(process.getId(), state);
            if (previous == state) continue;
            broadcastProcessEvent(process);
        }
        publishedProcessStates.keySet().retainAll(currentIds);
    }

    private void broadcastProcessEvent(GameProcess process) {
        try {
            byte[] event = encodeProcessEvent(System.currentTimeMillis(), process);
            for (PeerConnection peer : peers) peer.enqueue(PROCESS_EVENT_MESSAGE, event);
        } catch (IOException exception) {
            notifications.add("Could not publish process update: " + safeMessage(exception));
        }
    }

    private byte[] encodeSnapshot(long sequence, long hostNowMillis, byte[] payload,
                                  List<GameProcess> processes) throws IOException {
        if (payload.length > MAX_SNAPSHOT_BYTES) throw new IOException("World snapshot exceeds network limit");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(payload.length + Long.BYTES + Integer.BYTES);
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeLong(sequence);
            output.writeLong(hostNowMillis);
            output.writeInt(payload.length);
            output.write(payload);
            if (processes.size() > 2_048) throw new IOException("Too many active processes to synchronize");
            output.writeInt(processes.size());
            for (GameProcess process : processes) writeRemoteProcess(output, process);
        }
        if (bytes.size() > MAX_SNAPSHOT_BYTES) throw new IOException("World snapshot exceeds network limit");
        return bytes.toByteArray();
    }

    private static SnapshotData decodeSnapshot(byte[] payload) throws IOException {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(payload))) {
            long sequence = input.readLong();
            long hostNowMillis = input.readLong();
            int length = input.readInt();
            if (sequence < 1 || hostNowMillis < 1 || length < 1
                    || length > MAX_SNAPSHOT_BYTES || length > input.available()) {
                throw new IOException("Invalid world snapshot frame");
            }
            byte[] saveSnapshot = input.readNBytes(length);
            if (saveSnapshot.length != length) throw new IOException("Truncated world save snapshot");
            int processCount = input.readInt();
            if (processCount < 0 || processCount > 2_048) throw new IOException("Invalid process count");
            List<RemoteProcess> processes = new ArrayList<>(processCount);
            for (int index = 0; index < processCount; index++) {
                processes.add(readRemoteProcess(input));
            }
            if (input.available() != 0) throw new IOException("Trailing world snapshot data");
            return new SnapshotData(sequence, hostNowMillis, saveSnapshot, List.copyOf(processes));
        }
    }

    private static void writeRemoteProcess(DataOutputStream output, GameProcess process) throws IOException {
        output.writeUTF(process.getId());
        output.writeUTF(process.getRecipeName());
        output.writeUTF(process.getMachine().id());
        output.writeLong(process.getParallel());
        output.writeLong(process.getDurationTicks());
        output.writeLong(process.getElapsedTicks());
        output.writeUTF(process.getState().name());
        String diagnostic = process.getDiagnostic();
        output.writeUTF(diagnostic.length() > 1_024 ? diagnostic.substring(0, 1_024) : diagnostic);
        output.writeLong(process.getStartedAtEpochMillis());
    }

    private static RemoteProcess readRemoteProcess(DataInputStream input) throws IOException {
        String id = input.readUTF();
        String recipe = input.readUTF();
        String machineId = input.readUTF();
        long parallel = input.readLong();
        long durationTicks = input.readLong();
        long elapsedTicks = input.readLong();
        ProcessState state;
        try {
            state = ProcessState.valueOf(input.readUTF());
        } catch (IllegalArgumentException exception) {
            throw new IOException("Invalid remote process state", exception);
        }
        String diagnostic = input.readUTF();
        long startedAtEpochMillis = input.readLong();
        if (id.isBlank() || recipe.isBlank() || machineId.isBlank()
                || parallel < 1 || durationTicks < 1 || elapsedTicks < 0
                || elapsedTicks > durationTicks || diagnostic.length() > 1_024
                || startedAtEpochMillis < 1) {
            throw new IOException("Invalid remote process data");
        }
        return new RemoteProcess(id, recipe, machineId, parallel, durationTicks,
                elapsedTicks, state, diagnostic, startedAtEpochMillis);
    }

    private static byte[] encodeProcessEvent(long hostNowMillis, GameProcess process) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeLong(hostNowMillis);
            writeRemoteProcess(output, process);
        }
        return bytes.toByteArray();
    }

    private static DecodedProcessEvent decodeProcessEvent(byte[] payload) throws IOException {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(payload))) {
            long hostNowMillis = input.readLong();
            if (hostNowMillis < 1) throw new IOException("Invalid process event timestamp");
            RemoteProcess process = readRemoteProcess(input);
            if (input.available() != 0) throw new IOException("Trailing process event data");
            return new DecodedProcessEvent(hostNowMillis, process);
        }
    }

    private synchronized void replaceRemoteProcesses(List<RemoteProcess> processes, long hostNowMillis,
                                                      long localNowNanos) {
        remoteProcesses = List.copyOf(processes);
        Set<String> processIds = processes.stream().map(RemoteProcess::id)
                .collect(java.util.stream.Collectors.toSet());
        remoteProcessAnchors.keySet().retainAll(processIds);
        for (RemoteProcess process : processes) {
            updateRemoteProcessAnchor(process, hostNowMillis, localNowNanos);
        }
    }

    private synchronized void updateRemoteProcess(RemoteProcess process, long estimatedHostNow,
                                                   long localNowNanos) {
        updateRemoteProcessAnchor(process, estimatedHostNow, localNowNanos);
        List<RemoteProcess> updated = new ArrayList<>(remoteProcesses);
        updated.removeIf(existing -> existing.id().equals(process.id()));
        updated.add(process);
        remoteProcesses = List.copyOf(updated);
    }

    private void updateRemoteProcessAnchor(RemoteProcess process, long hostTimestampMillis,
                                           long localNowNanos) {
        long anchorNanos = localNowNanos;
        if (clockSynchronized) {
            long estimatedHostNowMillis = System.currentTimeMillis() + clockOffsetMillis;
            long messageAgeMillis = Math.max(0, estimatedHostNowMillis - hostTimestampMillis);
            anchorNanos -= TimeUnit.MILLISECONDS.toNanos(messageAgeMillis);
        }
        remoteProcessAnchors.put(process.id(),
                new ProcessAnchor(process.elapsedTicks(), anchorNanos));
    }

    private void handleCraftResult(byte[] payload) throws IOException {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(payload))) {
            String requestId = input.readUTF();
            boolean accepted = input.readBoolean();
            String reason = input.readUTF();
            RemoteProcess process = accepted ? readRemoteProcess(input) : null;
            if (input.available() != 0 || requestId.isBlank() || requestId.length() > 64 || reason.length() > 1_024) {
                throw new IOException("Invalid craft response");
            }
            PendingCraft pending = pendingCraftRequests.remove(requestId);
            if (pending == null) return;
            if (accepted) {
                long hostNow = clockSynchronized
                        ? System.currentTimeMillis() + clockOffsetMillis
                        : process.startedAtEpochMillis();
                updateRemoteProcess(process, hostNow, System.nanoTime());
                notifications.add("Craft request accepted: " + pending.recipeName());
            } else {
                notifications.add("Craft request rejected: " + pending.recipeName() + " (" + reason + ")");
            }
        }
    }

    private static RemoteProcess withElapsed(RemoteProcess process, long elapsedTicks) {
        return new RemoteProcess(process.id(), process.recipeName(), process.machineId(), process.parallel(),
                process.durationTicks(), elapsedTicks, process.state(), process.diagnostic(),
                process.startedAtEpochMillis());
    }

    private static void writeFrame(DataOutputStream output, byte type, byte[] payload) throws IOException {
        if (payload.length > MAX_SNAPSHOT_BYTES) throw new IOException("Network message exceeds size limit");
        if (output != null) {
            output.writeInt(payload.length + 1);
            output.writeByte(type);
            output.write(payload);
            output.flush();
        }
    }

    private boolean sendRemoteRequest(byte type, IoWriter writer, String action) {
        PeerConnection connection = serverConnection;
        if (connection == null || connection.isClosed()) {
            notifications.add("Could not send " + action + ": multiplayer host is disconnected");
            return true;
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(bytes)) {
                writer.write(output);
            }
            connection.send(type, bytes.toByteArray());
        } catch (IOException exception) {
            notifications.add("Could not send " + action + ": " + safeMessage(exception));
            connection.close();
        }
        return true;
    }

    private static Frame readFrame(DataInputStream input, int maximumSize) throws IOException {
        int length;
        length = input.readInt();
        if (length < 1 || length > maximumSize + 1) throw new IOException("Invalid network frame size");
        byte type = input.readByte();
        byte[] payload = input.readNBytes(length - 1);
        if (payload.length != length - 1) throw new EOFException("Truncated network frame");
        return new Frame(type, payload);
    }

    static String contentFingerprint() {
        List<String> contentIds = new ArrayList<>();
        contentIds.addAll(RecipeRegistry.byId().keySet());
        contentIds.addAll(MachineRegistry.byId().keySet());
        contentIds.addAll(FluidRegistry.byId().keySet());
        contentIds.addAll(ItemRegistry.byId().keySet());
        for (Recipe recipe : RecipeRegistry.all()) {
            contentIds.add("recipe=" + recipe.id() + "|" + recipe.getRequiredVoltage().name()
                    + "|" + recipe.getRequiredEnergy() + "|" + recipe.getCraftDurationTicks()
                    + "|" + recipe.getMaximumParallel() + "|" + recipe.getRequiredMachine().id()
                    + "|" + recipe.requiredCoilTemperature());
            recipe.itemInputs().entrySet().stream().sorted(Map.Entry.comparingByKey(
                            java.util.Comparator.comparing(Item::id)))
                    .forEach(entry -> contentIds.add("recipe-input=" + recipe.id() + "|"
                            + entry.getKey().id() + "|" + entry.getValue()));
            recipe.itemOutputs().entrySet().stream().sorted(Map.Entry.comparingByKey(
                            java.util.Comparator.comparing(Item::id)))
                    .forEach(entry -> contentIds.add("recipe-output=" + recipe.id() + "|"
                            + entry.getKey().id() + "|" + entry.getValue()));
            recipe.fluidInputs().entrySet().stream().sorted(Map.Entry.comparingByKey(
                            java.util.Comparator.comparing(Fluid::id)))
                    .forEach(entry -> contentIds.add("recipe-fluid-input=" + recipe.id() + "|"
                            + entry.getKey().id() + "|" + entry.getValue()));
            recipe.fluidOutputs().entrySet().stream().sorted(Map.Entry.comparingByKey(
                            java.util.Comparator.comparing(Fluid::id)))
                    .forEach(entry -> contentIds.add("recipe-fluid-output=" + recipe.id() + "|"
                            + entry.getKey().id() + "|" + entry.getValue()));
        }
        MachineRegistry.all().forEach(machine -> contentIds.add("machine=" + machine.id() + "|"
                + machine.getVoltageTier().name() + "|" + machine.getFamily() + "|"
                + machine.getVariant().name() + "|" + machine.getMaxParallel()));
        contentIds.sort(String.CASE_INSENSITIVE_ORDER);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String id : contentIds) {
                digest.update(id.getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private static String safeMessage(Throwable exception) {
        String message = exception.getMessage();
        return message == null || message.isBlank() ? exception.getClass().getSimpleName() : message;
    }

    private static void closeQuietly(AutoCloseable closeable) {
        if (closeable == null) return;
        try {
            closeable.close();
        } catch (Exception ignored) {
            // Resource cleanup must not mask the network failure being handled.
        }
    }

    @Override
    public void close() {
        leave();
        workers.shutdownNow();
        broadcaster.shutdownNow();
    }

    private void startBroadcasting() {
        broadcaster.scheduleWithFixedDelay(this::publishIfHost, 250, 250, TimeUnit.MILLISECONDS);
    }

    public enum Mode { LOCAL, HOST, CONNECTING, CLIENT }
    public enum MachineAction {
        COLLECT_FLUID, TRANSFER_FLUID, SET_HATCH_TIER, SET_PART_COUNT, VALIDATE_ASSEMBLY,
        CLEAR_ASSEMBLY, SET_CASING, ASSEMBLE_EXAMPLE, UPGRADE_COIL, INSTALL_MODULE, REMOVE_MODULE, RENAME, RUN_RECIPE_EXACT,
        RUN_RECIPE, SET_PRODUCTION_PAUSED, SET_REPEAT_RECIPE, NANOCHIP_CONTROL,
        CONFIGURE_STANDARD, INSTALL_MULTIBLOCK_UPGRADE, SET_FLUID_LOGISTICS, SET_STEAM_SOURCE,
        SET_ITEM_LOGISTICS, SET_ITEM_INPUT_LINK, SET_ITEM_OUTPUT_LINK
    }
    public enum AutoCraftAction { CREATE, CONFIGURE, RENAME, COPY, REQUEST }
    private record Frame(byte type, byte[] payload) { }
    public record RemoteProcess(String id, String recipeName, String machineId, long parallel,
                                long durationTicks, long elapsedTicks, ProcessState state, String diagnostic,
                                long startedAtEpochMillis) {
        public boolean isPendingConfirmation() { return id.startsWith("pending-"); }
    }
    private record PendingCraft(String recipeName, String machineId, long multiplier,
                                long durationTicks, long startedNanos, long startedAtEpochMillis) { }
    private record QueuedCraft(String requestId, String recipeId, long multiplier) { }
    private record CraftCommand(String requestId, String recipeId, long multiplier) { }
    private record FarmCommand(String itemId, long quantity) { }
    private record ProcessAnchor(long elapsedTicks, long localAnchorNanos) { }
    private record ClockPing(long clientSentMillis, long sentNanos) { }
    private record DecodedProcessEvent(long hostNowMillis, RemoteProcess process) { }
    private record SnapshotData(long sequence, long hostNowMillis, byte[] payload,
                                List<RemoteProcess> processes) { }
    @FunctionalInterface
    private interface IoWriter { void write(DataOutputStream output) throws IOException; }

    private final class PeerConnection {
        private final Socket socket;
        private final DataInputStream input;
        private final DataOutputStream output;
        private final boolean hostSide;
        private final ArrayBlockingQueue<Outbound> outbound = new ArrayBlockingQueue<>(64);
        private final AtomicBoolean slotReleased = new AtomicBoolean();
        private volatile boolean closed;
        private long commandWindowStart = System.nanoTime();
        private int commandCount;

        private PeerConnection(Socket socket, DataInputStream input, DataOutputStream output, boolean hostSide) {
            this.socket = socket;
            this.input = input;
            this.output = output;
            this.hostSide = hostSide;
        }

        private void startWriter() {
            if (!hostSide) return;
            workers.execute(() -> {
                try {
                    while (!closed) {
                        Outbound message = outbound.poll(1, TimeUnit.SECONDS);
                        if (message != null) writeFrame(output, message.type(), message.payload());
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                } catch (IOException exception) {
                    close();
                }
            });
        }

        private void enqueue(byte type, byte[] payload) {
            if (closed || !hostSide) return;
            Outbound message = new Outbound(type, payload);
            if (type == SNAPSHOT_MESSAGE) {
                outbound.removeIf(queued -> queued.type() == SNAPSHOT_MESSAGE);
                outbound.offer(message);
                return;
            }
            if (!outbound.offer(message)) {
                outbound.removeIf(queued -> queued.type() == SNAPSHOT_MESSAGE);
                if (!outbound.offer(message)) close();
            }
        }

        private void send(byte type, byte[] payload) throws IOException {
            if (closed) throw new IOException("Peer connection is closed");
            writeFrame(output, type, payload);
        }

        private boolean isClosed() { return closed || socket.isClosed(); }

        private synchronized boolean allowCommand() {
            long now = System.nanoTime();
            if (now - commandWindowStart >= TimeUnit.SECONDS.toNanos(1)) {
                commandWindowStart = now;
                commandCount = 0;
            }
            return ++commandCount <= 120;
        }

        private void close() {
            if (closed) return;
            closed = true;
            closeQuietly(socket);
            if (hostSide && slotReleased.compareAndSet(false, true)) peerSlots.release();
        }
    }

    private record Outbound(byte type, byte[] payload) { }
    private record PendingCommand(byte type, byte[] payload, PeerConnection peer) { }

    static {
        INSTANCE.startBroadcasting();
    }
}
