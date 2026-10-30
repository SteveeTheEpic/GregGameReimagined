package de.stevee.greggame.infrastructure.persistence;



import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.crafting.RecipeRegistry;

import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.autocrafting.AutoCraftingService;
import de.stevee.greggame.domain.crafting.autocrafting.CraftingPattern;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.item.Tool;
import de.stevee.greggame.domain.inventory.InventoryPins;
import de.stevee.greggame.domain.crafting.modifier.SpeedModifier;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.MachineGroups;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.machine.HeatingCoil;
import de.stevee.greggame.domain.machine.structure.MachinePart;
import de.stevee.greggame.application.service.HeatingCoilService;
import de.stevee.greggame.domain.process.GameProcess;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.process.ProcessState;
import de.stevee.greggame.application.service.TutorialService;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.domain.quest.QuestTestState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.Map;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class SaveServiceTest {
    @TempDir Path temporaryDirectory;

    @Test
    void roundTripsStateAndRecoversFromDamagedNewestGenerationWithoutReplacingIt() throws Exception {
        assertFalse(RecipeRegistry.byId().isEmpty());
        SaveService saves = new SaveService(temporaryDirectory);
        Map<String, Integer> originalQuantities = Items.Items_List.stream()
                .collect(Collectors.toMap(item -> item.name, item -> item.quantity));
        long originalCapacity = Energy.getCapacity();
        long originalStored = Energy.getStored();
        List<String> originalPins = InventoryPins.snapshot();
        int originalTutorialStep = TutorialService.getInstance().getCurrentStep();
        boolean originalTutorialComplete = TutorialService.getInstance().isCompleted();
        var originalModules = Machines.TEST_MACHINE.getModules();
        int originalTestMachineCount = Machines.TEST_MACHINE.getCount();
        List<String> originalMachineNames = Machines.TEST_MACHINE.getOwnedInstances().stream()
                .map(Machine::getCustomName).toList();
        Tool savedTool = Items.omnitool(Progression.Tier.MV);
        Item wood = Items.Wood;
        try {
            InventoryPins.restore(List.of(Items.Wood.name));
            wood.restoreQuantity(17);
            savedTool.addQuantity(1);
            Energy.setStored(73);
            Machines.TEST_MACHINE.setCount(0);
            Machines.TEST_MACHINE.setCount(1);
            Machine testMachineInstance = Machines.TEST_MACHINE.getOwnedInstances().get(0);
            testMachineInstance.setCustomName("Named Test Press");
            testMachineInstance.clearModules();
            testMachineInstance.addModule(new de.stevee.greggame.domain.machine.module.Module(
                    "Saved speed", new SpeedModifier(0.6)));
            TutorialService.getInstance().restoreSequence(3, false);
            Recipe activeCraft = new Recipe("Save interruption " + java.util.UUID.randomUUID())
                    .addItem(wood, 2).addOutput(Items.Planks, 1)
                    .requireMachine(Machines.CRAFTING_TABLE).setRequiredEnergy(20).setCraftDurationTicks(5);
            activeCraft.craft();
            GameProcess activeProcess = ProcessManager.getInstance().getActive().stream()
                    .filter(process -> process.getRecipeName().equals(activeCraft.getId()))
                    .findFirst().orElseThrow();
            assertThrows(IOException.class, () -> saves.create("unit-test"));
            assertEquals(ProcessState.WAITING, activeProcess.getState(),
                    "A save request must not cancel or otherwise mutate an active process");
            assertEquals(17, wood.quantity);
            ProcessManager.getInstance().cancel(activeProcess);
            saves.create("unit-test");
            assertEquals("unit-test", saves.getCurrentSlot());
            assertEquals(17, wood.quantity);
            assertEquals(ProcessState.CANCELLED, activeProcess.getState());

            wood.restoreQuantity(4);
            InventoryPins.restore(List.of(Items.Planks.name));
            Energy.setStored(5);
            savedTool.restoreQuantity(0);
            testMachineInstance.clearModules();
            saves.save("unit-test");
            testMachineInstance.setCustomName("Temporary Rename");
            wood.restoreQuantity(1);
            Energy.setStored(1);
            Path damagedGeneration = latestGeneration("unit-test");
            byte[] damagedBytes = "damaged".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            Files.write(damagedGeneration, damagedBytes);
            SaveService.LoadResult recovered = saves.load("unit-test");
            testMachineInstance = Machines.TEST_MACHINE.getOwnedInstances().getFirst();

            assertTrue(recovered.recoveredFromBackup());
            assertEquals(17, wood.quantity);
            assertEquals(1, savedTool.getQuantity());
            assertEquals(Progression.Tier.MV, savedTool.getProgressionTier());
            assertEquals(73, Energy.getStored());
            assertEquals(List.of(Items.Wood.name), InventoryPins.snapshot());
            assertEquals("Saved speed", testMachineInstance.getModules().getFirst().getName());
            assertEquals("Named Test Press", testMachineInstance.getCustomName());
            assertEquals(0.6, ((SpeedModifier) testMachineInstance.getAllModifiers().getFirst()).multiplier());
            assertEquals(3, TutorialService.getInstance().getCurrentStep());
            assertFalse(TutorialService.getInstance().isCompleted());
            assertTrue(ProcessManager.getInstance().getAll().isEmpty(),
                    "Loading does not retain processes or history from the previous session");
            assertArrayEquals(damagedBytes, Files.readAllBytes(damagedGeneration));
            assertTrue(Files.exists(damagedGeneration), "The damaged generation is preserved for diagnosis");
        } finally {
            ProcessManager.getInstance().cancelAll();
            ProcessManager.getInstance().clearHistory();
            Machines.TEST_MACHINE.setCount(0);
            for (Item item : List.copyOf(Items.Items_List)) item.restoreQuantity(originalQuantities.get(item.name));
            Machines.TEST_MACHINE.setCount(originalTestMachineCount);
            for (int i = 0; i < Math.min(originalMachineNames.size(),
                    Machines.TEST_MACHINE.getOwnedInstances().size()); i++) {
                Machines.TEST_MACHINE.getOwnedInstances().get(i).setCustomName(originalMachineNames.get(i));
            }
            Energy.setCapacity(originalCapacity);
            Energy.setStored(originalStored);
            InventoryPins.restore(originalPins);
            TutorialService.getInstance().restoreSequence(originalTutorialStep, originalTutorialComplete);
            Machines.TEST_MACHINE.clearModules();
            originalModules.forEach(Machines.TEST_MACHINE::addModule);
            saves.delete("unit-test");
        }
    }

    @Test
    void roundTripsCustomMachineGroupsWithTheirOwnedInstances() throws Exception {
        ContentBootstrap.initialize();
        SaveService saves = new SaveService(temporaryDirectory);
        saves.create("machine-groups-before");
        String groupName = "Saved Group " + System.nanoTime();
        try {
            Machines.TEST_MACHINE.setCount(0);
            Machines.TEST_MACHINE.setCount(1);
            Machine instance = Machines.TEST_MACHINE.getOwnedInstances().getFirst();
            MachineGroups.create(groupName);
            MachineGroups.assign(instance.id(), groupName);
            saves.create("machine-groups");

            MachineGroups.assign(instance.id(), "");
            saves.load("machine-groups");

            assertEquals(groupName, MachineGroups.groupFor(instance.id()));
            assertEquals(List.of(instance.id()), MachineGroups.snapshot().get(groupName));
        } finally {
            saves.load("machine-groups-before");
            saves.delete("machine-groups");
            saves.delete("machine-groups-before");
        }
    }

    @Test
    void roundTripsMachineFluidTankContents() throws Exception {
        ContentBootstrap.initialize();
        SaveService saves = new SaveService(temporaryDirectory);
        Machine reactor = Machines.CHEMICAL_REACTOR;
        int originalCount = reactor.getCount();
        try {
            reactor.setCount(0);
            reactor.setCount(1);
            Machine instance = reactor.getOwnedInstances().get(0);
            instance.getFluidTank().restore(Map.of("water", 12_345L));
            saves.create("fluid-state");
            instance.getFluidTank().restore(Map.of());
            saves.load("fluid-state");
            assertEquals(12_345, reactor.getOwnedInstances().get(0).getFluidTank().quantity(Fluids.WATER));
        } finally {
            reactor.setCount(0);
            reactor.setCount(originalCount);
            saves.delete("fluid-state");
        }
    }

    @Test
    void electricBlastFurnaceCoilAndStructureSurviveSaveLoad() throws Exception {
        ContentBootstrap.initialize();
        SaveService saves = new SaveService(temporaryDirectory);
        Machine furnace = Machines.ELECTRIC_BLAST_FURNACE;
        Map<String, Integer> originalQuantities = itemQuantities();
        try {
            furnace.setCount(0);
            furnace.setCount(2);
            Machine installed = furnace.getOwnedInstances().get(0);
            Machine independent = furnace.getOwnedInstances().get(1);
            for (MachinePart part : MachinePart.values()) {
                installed.setPartCount(part, 0);
                independent.setPartCount(part, 0);
            }
            Items.CUPRONICKEL_COIL.restoreQuantity(HeatingCoil.BLOCKS_PER_SET);
            HeatingCoilService.upgrade(installed, HeatingCoil.CUPRONICKEL);
            installed.setCasing("Wrought Iron Casing", 8);
            installed.setPartCount(MachinePart.ENERGY_INPUT, 1);
            installed.setPartCount(MachinePart.ITEM_INPUT, 1);
            installed.setPartCount(MachinePart.ITEM_OUTPUT, 1);
            installed.setEnergyHatchTier(de.stevee.greggame.domain.energy.Energy.VF.MAX);
            installed.setOverclockingEnabled(true);
            Machine testMachine = Machines.TEST_MACHINE;
            testMachine.setCount(2);
            Machine modifiedMachine = testMachine.getOwnedInstances().get(0);
            modifiedMachine.clearModules();
            modifiedMachine.addModule(new de.stevee.greggame.domain.machine.module.Module("Instance speed",
                    new de.stevee.greggame.domain.crafting.modifier.SpeedModifier(0.5)));
            modifiedMachine.setVoltageTier(de.stevee.greggame.domain.energy.Energy.VF.MV);
            assertTrue(installed.isFormed());
            saves.create("ebf-coils");

            furnace.setCount(0);
            testMachine.setCount(0);
            saves.load("ebf-coils");

            installed = furnace.getOwnedInstances().get(0);
            independent = furnace.getOwnedInstances().get(1);
            modifiedMachine = testMachine.getOwnedInstances().get(0);
            Machine unmodifiedMachine = testMachine.getOwnedInstances().get(1);
            assertEquals(HeatingCoil.CUPRONICKEL, installed.getHeatingCoil());
            assertNull(independent.getHeatingCoil());
            assertEquals(0.5, modifiedMachine.getSpeedModifier());
            assertNotEquals(modifiedMachine.getSpeedModifier(), unmodifiedMachine.getSpeedModifier());
            assertEquals(de.stevee.greggame.domain.energy.Energy.VF.MV, modifiedMachine.getVoltageTier());
            assertEquals(Machines.TEST_MACHINE.getVoltageTier(), unmodifiedMachine.getVoltageTier());
            assertNotEquals(modifiedMachine.getVoltageTier(), unmodifiedMachine.getVoltageTier());
            assertEquals(de.stevee.greggame.domain.energy.Energy.VF.MAX, installed.getEnergyHatchTier());
            assertTrue(installed.isOverclockingEnabled());
            assertEquals(HeatingCoil.BLOCKS_PER_SET,
                    installed.getAssembly().getParts().get(MachinePart.HEATING_COIL));
            assertTrue(installed.isFormed());
            assertEquals(2, furnace.getCount());
        } finally {
            furnace.setCount(0);
            restoreQuantities(originalQuantities);
            saves.delete("ebf-coils");
        }
    }

    @Test
        void generatorFuelStateAndPinsRoundTripWithoutDuplicatingEnergy() throws Exception {
            ContentBootstrap.initialize();
            SaveService saves = new SaveService(temporaryDirectory);
            Map<String, Integer> originalQuantities = itemQuantities();
            var originalPatterns = AutoCraftingService.getInstance().snapshotPatterns();
            var originalRequests = AutoCraftingService.getInstance().snapshotRequests();
            long originalBaseCapacity = Energy.getBaseCapacity();
            long originalStored = Energy.getStored();
            Map<String, Integer> originalGeneratorTicks = Energy.snapshotGeneratorTicks();
            List<String> originalPins = InventoryPins.snapshot();
            Machine generator = Machines.GENERATORS.get(Progression.Tier.ULV);
            Machine storage = Machines.ENERGY_STORAGE.get(Progression.Tier.ULV);
            Map<String, Long> originalFuelTank = generator.getFluidTank().snapshot();
            try {
                Machines.GENERATORS.values().forEach(machine -> machine.setCount(0));
                Machines.ENERGY_STORAGE.values().forEach(machine -> machine.setCount(0));
                Energy.restoreGeneratorTicks(Map.of());
                Energy.setCapacity(10_000);
                generator.setCount(1);
                storage.setCount(1);
                Machine generatorInstance = generator.getOwnedInstances().get(0);
                generatorInstance.getFluidTank().restore(Map.of(Fluids.STEAM.id(), 8_000L));
                Items.Charcoal.restoreQuantity(1);
                Energy.setStored(10_100);
                Energy.tick();
                assertEquals(1, Items.Charcoal.getQuantity());
                assertEquals(0, generatorInstance.getFluidTank().available(Fluids.STEAM));
                assertEquals(10_108, Energy.getStored());
                assertEquals(26_000, Energy.getCapacity());
                assertEquals(999, Energy.snapshotGeneratorTicks().get(generatorInstance.id()));
                InventoryPins.restore(List.of(Items.Wood.name, Items.Planks.name));
                saves.create("generator-state");

                generator.setCount(0);
                storage.setCount(0);
                Energy.restoreGeneratorTicks(Map.of());
                Items.Charcoal.restoreQuantity(3);
                Energy.setStored(2);
                InventoryPins.restore(List.of());
                saves.load("generator-state");

                assertEquals(1, generator.getCount());
                assertEquals(1, storage.getCount());
                generatorInstance = generator.getOwnedInstances().get(0);
                assertEquals(1, Items.Charcoal.getQuantity());
                assertEquals(10_108, Energy.getStored());
                assertEquals(999, Energy.snapshotGeneratorTicks().get(generatorInstance.id()));
                assertEquals(List.of(Items.Wood.name, Items.Planks.name), InventoryPins.snapshot());
                Energy.tick();
                assertEquals(10_116, Energy.getStored(), "Restoring a running burn does not consume fuel twice");
                assertEquals(1, Items.Charcoal.getQuantity());
            } finally {
                AutoCraftingService.getInstance().restore(originalPatterns, originalRequests);
                for (Item item : List.copyOf(Items.Items_List)) item.restoreQuantity(originalQuantities.get(item.name));
                Energy.setCapacity(originalBaseCapacity);
                Energy.setStored(originalStored);
                Energy.restoreGeneratorTicks(originalGeneratorTicks);
                generator.getFluidTank().restore(originalFuelTank);
                InventoryPins.restore(originalPins);
                saves.delete("generator-state");
            }
        }

    @Test
    void rejectsDamagedSavesAndLoadsFutureFormatsBestEffort() throws Exception {
        SaveService saves = new SaveService(temporaryDirectory);
        int originalWood = Items.Wood.getQuantity();
        Path file = temporaryDirectory.resolve("broken.sav");
        try {
            Files.writeString(file, "not a save");
            assertThrows(IOException.class, () -> saves.load("broken"));

            Files.deleteIfExists(file);
            assertThrows(IOException.class, () -> saves.load("missing"));

            Items.Wood.restoreQuantity(7);
            saves.create("future");
            file = makeLegacySave("future");
            Properties future = new Properties();
            try (var input = Files.newInputStream(file)) {
                future.loadFromXML(input);
            }
            future.setProperty("meta.version", "99");
            future.setProperty("future.optionalField", "ignored by this version");
            try (var output = Files.newOutputStream(file)) {
                future.storeToXML(output, "future-compatible test", "UTF-8");
            }
            Items.Wood.restoreQuantity(2);
            byte[] futureBytes = Files.readAllBytes(file);
            saves.load("future");
            assertEquals(7, Items.Wood.getQuantity());
            assertArrayEquals(futureBytes, Files.readAllBytes(file),
                    "Best-effort loading does not rewrite a newer save format");
        } finally {
            Items.Wood.restoreQuantity(originalWood);
            saves.delete("broken");
            saves.delete("future");
        }
    }

    @Test
    void sparseInventoryDefaultsMissingItemsAndIgnoresRemovedIdentifiers() throws Exception {
        SaveService saves = new SaveService(temporaryDirectory);
        int originalWood = Items.Wood.getQuantity();
        try {
            Items.Wood.restoreQuantity(0);
            saves.create("invalid-item");
            Path file = makeLegacySave("invalid-item");
            Properties properties = new Properties();
            try (var input = Files.newInputStream(file)) {
                properties.loadFromXML(input);
            }
            properties.remove("item." + encodeId(Items.Wood.name));
            properties.setProperty("item." + encodeId("unregistered-item"), "9");
            properties.setProperty("fluids.machineCount", "1");
            properties.setProperty("fluids.machine.0.machine", encodeId(Machines.CHEMICAL_REACTOR.name));
            properties.setProperty("fluids.machine.0.count", "1");
            properties.setProperty("fluids.machine.0.fluid.0.id", encodeId("removed-fluid"));
            properties.setProperty("fluids.machine.0.fluid.0.amount", "9");
            properties.setProperty("structure." + encodeId("removed-machine") + ".tier", "0");
            properties.setProperty("structure." + encodeId("removed-machine") + ".casing", "");
            properties.setProperty("structure." + encodeId("removed-machine") + ".casingCount", "0");
            properties.setProperty("meta.version", "10");
            try (var output = Files.newOutputStream(file)) {
                properties.storeToXML(output, "removed content compatibility test", "UTF-8");
            }
            byte[] invalidSource = Files.readAllBytes(file);
            Items.Wood.restoreQuantity(4);

            saves.load("invalid-item");
            assertEquals(0, Items.Wood.getQuantity(),
                    "A missing inventory entry defaults to zero for sparse saves");
            assertArrayEquals(invalidSource, Files.readAllBytes(file));
        } finally {
            Items.Wood.restoreQuantity(originalWood);
            saves.delete("invalid-item");
        }
    }

    @Test
    void sparseEncodingOmitsZeroInventoryAndDefaultMachineState() throws Exception {
        SaveService saves = new SaveService(temporaryDirectory);
        Map<String, Integer> originalQuantities = itemQuantities();
        try {
            Items.Wood.restoreQuantity(0);
            Items.Omnitool.restoreQuantity(1);
            Machines.NONE.restoreQuantity(2);
            Machines.CRAFTING_TABLE.restoreQuantity(1);
            saves.create("sparse");
            Properties properties = new Properties();
            try (var input = Files.newInputStream(latestGeneration("sparse"))) {
                properties.loadFromXML(input);
            }
            assertEquals("12", properties.getProperty("meta.version"));
            assertFalse(properties.containsKey("item." + encodeId(Items.Wood.name)));
            assertFalse(properties.containsKey("item." + encodeId(Items.Omnitool.name)));
            assertFalse(properties.containsKey("item." + encodeId(Machines.NONE.name)));
            assertFalse(properties.containsKey("item." + encodeId(Machines.CRAFTING_TABLE.name)));
            assertEquals("0", properties.getProperty("fluids.machineCount"));
            assertFalse(properties.stringPropertyNames().stream().anyMatch(key -> key.startsWith("tool.")));
            Items.Omnitool.restoreQuantity(0);
            Machines.NONE.restoreQuantity(0);
            Machines.CRAFTING_TABLE.restoreQuantity(0);
            saves.load("sparse");
            assertEquals(1, Items.Omnitool.getQuantity());
            assertEquals(2, Machines.NONE.getQuantity());
            assertEquals(1, Machines.CRAFTING_TABLE.getQuantity());
        } finally {
            restoreQuantities(originalQuantities);
            saves.delete("sparse");
        }
    }

    @Test
    void failedLegacyMigrationRollsBackLiveStateAndPreservesTheOriginalSave() throws Exception {
        SaveService setup = new SaveService(temporaryDirectory);
        int originalWood = Items.Wood.getQuantity();
        try {
            Items.Wood.restoreQuantity(9);
            setup.create("legacy-failure");
            Path file = makeLegacySave("legacy-failure");
            Properties properties = new Properties();
            try (var input = Files.newInputStream(file)) {
                properties.loadFromXML(input);
            }
            properties.setProperty("meta.version", "8");
            properties.remove("meta.snapshotSequence");
            try (var output = Files.newOutputStream(file)) {
                properties.storeToXML(output, "legacy migration failure test", "UTF-8");
            }
            byte[] originalSave = Files.readAllBytes(file);
            Items.Wood.restoreQuantity(4);
            SaveService failing = new SaveService(temporaryDirectory, stage -> {
                if (stage == SaveService.SaveStage.COMMIT_RECORD_MOVE) {
                    throw new IOException("injected migration commit failure");
                }
            });

            assertThrows(IOException.class, () -> failing.load("legacy-failure"));

            assertEquals(4, Items.Wood.getQuantity(), "A failed transactional load restores the live state");
            assertArrayEquals(originalSave, Files.readAllBytes(file),
                    "A failed migration never rewrites the source legacy save");
            try (var files = Files.list(temporaryDirectory)) {
                assertEquals(0, files.filter(path -> path.getFileName().toString()
                        .matches("legacy-failure\\.generation-\\d{20}\\.commit")).count());
            }
        } finally {
            Items.Wood.restoreQuantity(originalWood);
            setup.delete("legacy-failure");
        }
    }

    @Test
    void injectedCommitFailuresPreserveThePreviousGenerationByteForByte() throws Exception {
        SaveService saves = new SaveService(temporaryDirectory);
        int originalWood = Items.Wood.getQuantity();
        try {
            Items.Wood.restoreQuantity(5);
            saves.create("faults");
            Path knownGood = latestGeneration("faults");
            byte[] originalPayload = Files.readAllBytes(knownGood);
            Path commit = knownGood.resolveSibling(
                    knownGood.getFileName().toString().replaceFirst("\\.sav$", ".commit"));
            byte[] originalCommit = Files.readAllBytes(commit);

            for (SaveService.SaveStage failedStage : List.of(
                    SaveService.SaveStage.SNAPSHOT,
                    SaveService.SaveStage.CLEANUP_TEMPORARIES,
                    SaveService.SaveStage.SERIALIZATION,
                    SaveService.SaveStage.PARTIAL_TEMPORARY_WRITE,
                    SaveService.SaveStage.PAYLOAD_FORCE,
                    SaveService.SaveStage.PAYLOAD_CLOSE,
                    SaveService.SaveStage.READ_BACK_VALIDATION,
                    SaveService.SaveStage.GENERATION_MOVE,
                    SaveService.SaveStage.COMMIT_RECORD_WRITE,
                    SaveService.SaveStage.COMMIT_RECORD_FORCE,
                    SaveService.SaveStage.COMMIT_RECORD_CLOSE,
                    SaveService.SaveStage.COMMIT_RECORD_MOVE)) {
                Items.Wood.restoreQuantity(6);
                SaveService failing = new SaveService(temporaryDirectory, stage -> {
                    if (stage == failedStage) throw new IOException("injected " + stage);
                });
                assertThrows(IOException.class, () -> failing.save("faults"), failedStage.toString());
                assertArrayEquals(originalPayload, Files.readAllBytes(knownGood), failedStage.toString());
                assertArrayEquals(originalCommit, Files.readAllBytes(commit), failedStage.toString());
                saves.load("faults");
                assertEquals(5, Items.Wood.getQuantity(), failedStage.toString());
            }
        } finally {
            Items.Wood.restoreQuantity(originalWood);
            saves.delete("faults");
        }
    }

    @Test
    void concurrentSaversNeverCorruptOrReplaceANewerSnapshot() throws Exception {
        SaveService initial = new SaveService(temporaryDirectory);
        int originalWood = Items.Wood.getQuantity();
        var executor = Executors.newFixedThreadPool(2);
        try {
            Items.Wood.restoreQuantity(3);
            initial.create("concurrent");
            CountDownLatch start = new CountDownLatch(1);
            var first = executor.submit(() -> {
                start.await();
                new SaveService(temporaryDirectory).save("concurrent");
                return null;
            });
            var second = executor.submit(() -> {
                start.await();
                new SaveService(temporaryDirectory).save("concurrent");
                return null;
            });
            start.countDown();
            int successfulSaves = 0;
            for (var save : List.of(first, second)) {
                try {
                    save.get();
                    successfulSaves++;
                } catch (ExecutionException exception) {
                    assertInstanceOf(IOException.class, exception.getCause());
                    assertTrue(exception.getCause().getMessage().contains("newer snapshot"));
                }
            }

            try (var files = Files.list(temporaryDirectory)) {
                assertEquals(1 + successfulSaves, files.filter(path -> path.getFileName().toString()
                        .matches("concurrent\\.generation-\\d{20}\\.commit")).count());
            }
            assertEquals(12, initial.listSlots().getFirst().version());
            initial.load("concurrent");
            assertEquals(3, Items.Wood.getQuantity());
        } finally {
            executor.shutdownNow();
            Items.Wood.restoreQuantity(originalWood);
            initial.delete("concurrent");
        }
    }

    @Test
    void successfulSavesRetainThreeValidatedRecoveryGenerations() throws Exception {
        SaveService saves = new SaveService(temporaryDirectory);
        int originalWood = Items.Wood.getQuantity();
        try {
            for (int quantity = 1; quantity <= 5; quantity++) {
                Items.Wood.restoreQuantity(quantity);
                if (quantity == 1) saves.create("retention");
                else saves.save("retention");
            }
            try (var files = Files.list(temporaryDirectory)) {
                assertEquals(3, files.filter(path -> path.getFileName().toString()
                        .matches("retention\\.generation-\\d{20}\\.commit")).count());
            }
            saves.load("retention");
            assertEquals(5, Items.Wood.getQuantity());
        } finally {
            Items.Wood.restoreQuantity(originalWood);
            saves.delete("retention");
        }
    }

    @Test
    void anOlderCapturedSnapshotCannotOverwriteANewerCommittedSnapshot() throws Exception {
        SaveService saves = new SaveService(temporaryDirectory);
        int originalWood = Items.Wood.getQuantity();
        var executor = Executors.newSingleThreadExecutor();
        CountDownLatch captured = new CountDownLatch(1);
        CountDownLatch allowCommit = new CountDownLatch(1);
        try {
            Items.Wood.restoreQuantity(2);
            saves.create("stale");
            SaveService olderWriter = new SaveService(temporaryDirectory, stage -> {
                if (stage == SaveService.SaveStage.BEFORE_COMMIT_LOCK) {
                    captured.countDown();
                    try {
                        allowCommit.await();
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                        throw new IOException("Interrupted while waiting to commit", exception);
                    }
                }
            });
            Items.Wood.restoreQuantity(3);
            var olderSave = executor.submit(() -> {
                olderWriter.save("stale");
                return null;
            });
            captured.await();

            Items.Wood.restoreQuantity(4);
            saves.save("stale");
            allowCommit.countDown();
            ExecutionException failure = assertThrows(ExecutionException.class, olderSave::get);
            assertInstanceOf(IOException.class, failure.getCause());
            saves.load("stale");
            assertEquals(4, Items.Wood.getQuantity());
        } finally {
            allowCommit.countDown();
            executor.shutdownNow();
            Items.Wood.restoreQuantity(originalWood);
            saves.delete("stale");
        }
    }

    @Test
    void startupRecoversEarlierGenerationWhenNewestIsDamaged() throws Exception {
        SaveService saves = new SaveService(temporaryDirectory);
        int originalWood = Items.Wood.getQuantity();
        try {
            Items.Wood.restoreQuantity(5);
            saves.create("recovery");
            Items.Wood.restoreQuantity(12);
            saves.save("recovery");

            Path newest = latestGeneration("recovery");
            Files.writeString(newest, "corrupt newest save");
            Items.Wood.restoreQuantity(0);
            SaveService.StartupResult startup = new SaveService(temporaryDirectory).loadLatestOrInitialize();

            assertEquals("recovery", startup.slotId());
            assertFalse(startup.freshGame());
            assertTrue(startup.recoveredFromBackup());
            assertEquals(5, Items.Wood.getQuantity());
            assertTrue(Files.exists(newest),
                    "A damaged save is retained for diagnosis");
        } finally {
            Items.Wood.restoreQuantity(originalWood);
        }
    }

    @Test
    void corruptCommitRecordFallsBackWithoutRewritingEitherGeneration() throws Exception {
        SaveService saves = new SaveService(temporaryDirectory);
        int originalWood = Items.Wood.getQuantity();
        try {
            Items.Wood.restoreQuantity(3);
            saves.create("commit-recovery");
            Items.Wood.restoreQuantity(7);
            saves.save("commit-recovery");
            Path newest = latestGeneration("commit-recovery");
            Path commit = newest.resolveSibling(newest.getFileName().toString().replaceFirst("\\.sav$", ".commit"));
            byte[] brokenCommit = "interrupted commit record".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            Files.write(commit, brokenCommit);
            Items.Wood.restoreQuantity(0);

            SaveService.LoadResult loaded = saves.load("commit-recovery");

            assertTrue(loaded.recoveredFromBackup());
            assertEquals(3, Items.Wood.getQuantity());
            assertArrayEquals(brokenCommit, Files.readAllBytes(commit));
            assertTrue(Files.exists(newest), "Uncommitted or damaged generation data is retained");
        } finally {
            Items.Wood.restoreQuantity(originalWood);
            saves.delete("commit-recovery");
        }
    }

    @Test
    void firstLaunchCreatesAnAutosaveSlotAndCorruptSavesArePreserved() throws Exception {
        Path broken = temporaryDirectory.resolve("broken.sav");
        Files.writeString(broken, "not XML");

        SaveService.StartupResult startup = new SaveService(temporaryDirectory).loadLatestOrInitialize();

        assertFalse(startup.freshGame());
        assertNull(startup.slotId());
        assertTrue(startup.warning().contains("No valid save"));
        assertTrue(Files.exists(broken));
        assertFalse(new SaveService(temporaryDirectory).autosaveIfSafe(),
                "A damaged existing save must not be replaced by an automatic fresh-game save");
    }

    @Test
    void emptyFirstLaunchCreatesAutosaveWithoutAWarning() throws Exception {
        TutorialService.getInstance().restoreSequence(0, false);
        SaveService.StartupResult startup = new SaveService(temporaryDirectory).loadLatestOrInitialize();

        assertTrue(startup.freshGame());
        assertNull(startup.warning());
        assertEquals("Autosave", startup.slotId());
        assertEquals(0, TutorialService.getInstance().getCurrentStep());
        assertFalse(TutorialService.getInstance().isCompleted(),
                "Automatic initialization must not skip the modal tutorial");
    }

    @Test
    void configuredPatternsKeepIdentityNameAndChainAcrossSaveLoad() throws Exception {
        SaveService saves = new SaveService(temporaryDirectory);
        AutoCraftingService autoCrafting = AutoCraftingService.getInstance();
        var originalPatterns = autoCrafting.snapshotPatterns();
        var originalRequests = autoCrafting.snapshotRequests();
        int originalBlanks = Items.BlankPattern.getQuantity();
        int originalMatrix = Items.TitaniumPatternMatrix.getQuantity();
        var originalQuestState = QuestService.getInstance().snapshot();
        try {
            autoCrafting.restore(java.util.List.of(), java.util.List.of());
            Items.TitaniumPatternMatrix.restoreQuantity(1);
            QuestService.getInstance().restore(QuestTestState.withMatrixUnlocked());
            Items.BlankPattern.restoreQuantity(1);
            CraftingPattern pattern = autoCrafting.createPattern("Initial name");
            autoCrafting.configure(pattern.getId(), "Steel line", RecipeRegistry.byId().get("Planks"), 1);
            var chain = pattern.getRecipeIds();
            Items.Wood.restoreQuantity(1);
            Items.Planks.restoreQuantity(0);
            var request = autoCrafting.request(pattern.getId(), 1);
            autoCrafting.tick();
            assertEquals(AutoCraftingService.RequestStatus.RUNNING,
                    request.getStatus());
            ProcessManager.getInstance().cancelAll();
            saves.create("pattern-save");
            assertEquals(AutoCraftingService.RequestStatus.RUNNING,
                    request.getStatus(), "Snapshot capture must not mutate live Auto Crafting state");

            pattern.rename("Changed after saving");
            autoCrafting.restore(java.util.List.of(), java.util.List.of());
            Items.TitaniumPatternMatrix.restoreQuantity(0);
            saves.load("pattern-save");

            assertEquals(1, Items.TitaniumPatternMatrix.getQuantity(),
                    "Loading retains the physical pattern hardware required for eligibility");
            CraftingPattern restored = autoCrafting.getPatterns().stream()
                    .filter(candidate -> candidate.getId().equals(pattern.getId())).findFirst().orElseThrow();
            assertEquals("Steel line", restored.getCustomName());
            assertEquals(chain, restored.getRecipeIds());
            assertEquals("Planks", restored.getTargetItemId());
            assertEquals(1, restored.getQuantity());
            var restoredRequest = autoCrafting.getRequests().stream()
                    .filter(candidate -> candidate.getId().equals(request.getId())).findFirst().orElseThrow();
            assertEquals(AutoCraftingService.RequestStatus.WAITING,
                    restoredRequest.getStatus());
            assertEquals(List.of(1L), restoredRequest.getPending(),
                    "Cancelled in-flight work resumes as pending, without consuming inputs twice");
        } finally {
            ProcessManager.getInstance().cancelAll();
            ProcessManager.getInstance().clearHistory();
            autoCrafting.restore(originalPatterns, originalRequests);
            Items.BlankPattern.restoreQuantity(originalBlanks);
            Items.TitaniumPatternMatrix.restoreQuantity(originalMatrix);
            QuestService.getInstance().restore(originalQuestState);
            saves.delete("pattern-save");
        }
    }

    @Test
    void legacySaveWithPatternMatrixMigratesAutomationUnlock() throws Exception {
        SaveService saves = new SaveService(temporaryDirectory);
        AutoCraftingService autoCrafting = AutoCraftingService.getInstance();
        int originalMatrix = Items.TitaniumPatternMatrix.getQuantity();
        var originalQuestState = QuestService.getInstance().snapshot();
        try {
            Items.TitaniumPatternMatrix.restoreQuantity(1);
            QuestService.getInstance().restore(QuestTestState.withMatrixUnlocked());
            saves.create("legacy-pattern");

            Path file = makeLegacySave("legacy-pattern");
            Properties properties = new Properties();
            try (var input = Files.newInputStream(file)) {
                properties.loadFromXML(input);
            }
            properties.setProperty("meta.version", "6");
            properties.stringPropertyNames().stream()
                    .filter(key -> key.startsWith("quests."))
                    .toList()
                    .forEach(properties::remove);
            try (var output = Files.newOutputStream(file)) {
                properties.storeToXML(output, "legacy quest migration test", "UTF-8");
            }

            Items.TitaniumPatternMatrix.restoreQuantity(0);
            QuestService.getInstance().restore(QuestService.ProgressSnapshot.empty());
            saves.load("legacy-pattern");

            assertEquals(1, Items.TitaniumPatternMatrix.getQuantity());
            assertTrue(QuestService.getInstance().hasUnlock("automation.patterns"));
            assertTrue(autoCrafting.isUnlocked(),
                    "Existing saves with physical pattern hardware retain Auto Crafting access");
        } finally {
            Items.TitaniumPatternMatrix.restoreQuantity(originalMatrix);
            QuestService.getInstance().restore(originalQuestState);
            saves.delete("legacy-pattern");
        }
    }

    @Test
    void versionOneSavesLoadWithTheLegacyDefaultToolTier() throws Exception {
        SaveService saves = new SaveService(temporaryDirectory);
        Map<String, Integer> originalQuantities = itemQuantities();
        try {
            zeroTieredTools();
            saves.create("legacy");
            Path file = makeLegacySave("legacy");
            Properties properties = new Properties();
            try (var input = Files.newInputStream(file)) {
                properties.loadFromXML(input);
            }
            properties.setProperty("meta.version", "1");
            properties.stringPropertyNames().stream().filter(key -> key.startsWith("tool."))
                    .toList().forEach(properties::remove);
            tieredToolItems().stream().map(item -> "item." + encodeId(item.name))
                    .forEach(properties::remove);
            try (var output = Files.newOutputStream(file)) {
                properties.storeToXML(output, "legacy test", "UTF-8");
            }
            byte[] legacyBytes = Files.readAllBytes(file);

            zeroTieredTools();
            saves.load("legacy");

            assertEquals(Progression.Tier.ULV, Items.Omnitool.getProgressionTier());
            assertEquals(0, Items.omnitool(Progression.Tier.HV).getQuantity());
            assertArrayEquals(legacyBytes, Files.readAllBytes(file),
                    "Migration must leave its original legacy generation unchanged");
            assertTrue(latestGeneration("legacy").toFile().exists(),
                    "A validated migrated generation is committed separately");
        } finally {
            restoreQuantities(originalQuantities);
        }
    }

    @Test
    void versionTwoOmnitoolTierMigratesToItsSeparateInventoryStack() throws Exception {
        SaveService saves = new SaveService(temporaryDirectory);
        Map<String, Integer> originalQuantities = itemQuantities();
        try {
            zeroTieredTools();
            Items.Omnitool.restoreQuantity(1);
            saves.create("legacy-v2");

            Path file = makeLegacySave("legacy-v2");
            Properties properties = new Properties();
            try (var input = Files.newInputStream(file)) {
                properties.loadFromXML(input);
            }
            properties.setProperty("meta.version", "2");
            properties.stringPropertyNames().stream().filter(key -> key.startsWith("tool."))
                    .toList().forEach(properties::remove);
            properties.setProperty("tool." + encodeId(Items.Omnitool.name) + ".tier",
                    Integer.toString(Progression.Tier.MV.ordinal()));
            tieredToolItems().stream().map(item -> "item." + encodeId(item.name))
                    .forEach(properties::remove);
            try (var output = Files.newOutputStream(file)) {
                properties.storeToXML(output, "legacy version two test", "UTF-8");
            }

            zeroTieredTools();
            saves.load("legacy-v2");

            assertEquals(0, Items.Omnitool.getQuantity());
            assertEquals(1, Items.omnitool(Progression.Tier.MV).getQuantity());
            assertEquals(Progression.Tier.MV, Items.omnitool(Progression.Tier.MV).getProgressionTier());
        } finally {
            restoreQuantities(originalQuantities);
        }
    }

    @Test
    void versionFiveLegacyOmnitoolCraftsMigrateIntoTheWoodenProgressionTier() throws Exception {
        SaveService saves = new SaveService(temporaryDirectory);
        Map<String, Integer> originalQuantities = itemQuantities();
        try {
            zeroTieredTools();
            Items.Omnitool.restoreQuantity(3);
            Items.omnitool(Progression.Tier.LV).restoreQuantity(0);
            saves.create("legacy-wood-tool");

            Path file = makeLegacySave("legacy-wood-tool");
            Properties properties = new Properties();
            try (var input = Files.newInputStream(file)) {
                properties.loadFromXML(input);
            }
            properties.setProperty("meta.version", "5");
            try (var output = Files.newOutputStream(file)) {
                properties.storeToXML(output, "legacy wood tool test", "UTF-8");
            }

            Items.Omnitool.restoreQuantity(0);
            Items.omnitool(Progression.Tier.LV).restoreQuantity(0);
            saves.load("legacy-wood-tool");

            assertEquals(1, Items.Omnitool.getQuantity(),
                    "The original base tool remains in the legacy tier");
            assertEquals(2, Items.omnitool(Progression.Tier.LV).getQuantity(),
                    "Previously crafted wooden tools are restored with their intended progression tier");
        } finally {
            restoreQuantities(originalQuantities);
            saves.delete("legacy-wood-tool");
        }
    }

    @Test
    void autosaveDefaultsToThirtySecondsAndDefersWithoutMutatingActiveProcesses() throws Exception {
        assertEquals(30_000L, SaveService.getAutosaveIntervalMillis());
        String oldInterval = System.getProperty("greggame.autosaveIntervalSeconds");
        SaveService saves = new SaveService(temporaryDirectory);
        saves.create("autosave-test");
        Item wood = Items.Wood;
        int initialWood = wood.getQuantity();
        Tool tieredTool = Items.omnitool(Progression.Tier.MV);
        int initialToolQuantity = tieredTool.getQuantity();
        long initialEnergy = Energy.getStored();
        long processEnergy = Math.max(initialEnergy, 10);
        Machine machine = new Machine("Autosave machine " + java.util.UUID.randomUUID(), 8).setCount(1);
        Item input = new Item("Autosave input " + java.util.UUID.randomUUID());
        input.addQuantity(1);
        Recipe craft = new Recipe("Autosave process " + java.util.UUID.randomUUID())
                .addItem(input, 1).addOutput(new Item("Autosave output " + java.util.UUID.randomUUID()), 1)
                .requireMachine(machine).setRequiredEnergy(10).setCraftDurationTicks(5_000);
        try {
            Energy.setStored(processEnergy);
            craft.craft();
            GameProcess active = ProcessManager.getInstance().getActive().stream()
                    .filter(process -> process.getRecipeName().equals(craft.getId()))
                    .findFirst().orElseThrow();
            ProcessState stateBeforeAutosave = active.getState();
            assertFalse(saves.autosaveIfSafe());
            assertEquals(stateBeforeAutosave, active.getState());
            assertEquals(0, input.getAvailableQuantity(), "Autosave must not release active reservations");
            assertEquals(initialWood, wood.getQuantity());
            assertEquals(processEnergy, Energy.getStored(),
                    "Starting a process reserves items but draws power only as work advances");
        } finally {
            ProcessManager.getInstance().cancelAll();
        }
        System.setProperty("greggame.autosaveIntervalSeconds", "1");
        try {
            wood.restoreQuantity(initialWood + 3);
            tieredTool.addQuantity(1);
            int savedWood = wood.getQuantity();
            int savedToolTier = tieredTool.getTier();
            int savedToolQuantity = tieredTool.getQuantity();
            long savedEnergy = Energy.getStored();
            Thread.sleep(1_100);
            assertTrue(saves.autosaveIfSafe());
            assertEquals(savedWood, wood.getQuantity());
            assertEquals(savedToolTier, tieredTool.getTier());
            assertEquals(savedToolQuantity, tieredTool.getQuantity());
            assertEquals(savedEnergy, Energy.getStored());
        } finally {
            wood.restoreQuantity(initialWood);
            tieredTool.restoreQuantity(initialToolQuantity);
            Energy.setStored(initialEnergy);
            if (oldInterval == null) System.clearProperty("greggame.autosaveIntervalSeconds");
            else System.setProperty("greggame.autosaveIntervalSeconds", oldInterval);
        }
    }

    private Path latestGeneration(String slotId) throws IOException {
        try (var files = Files.list(temporaryDirectory)) {
            return files.filter(path -> path.getFileName().toString().startsWith(slotId + ".generation-")
                            && path.getFileName().toString().endsWith(".sav"))
                    .max(java.util.Comparator.comparing(path -> path.getFileName().toString()))
                    .orElseThrow();
        }
    }

    private Path makeLegacySave(String slotId) throws IOException {
        Path generation = latestGeneration(slotId);
        String generationName = generation.getFileName().toString();
        Path commit = generation.resolveSibling(generationName.substring(0, generationName.length() - 4) + ".commit");
        Path legacy = temporaryDirectory.resolve(slotId + ".sav");
        Files.copy(generation, legacy);
        Files.delete(generation);
        Files.delete(commit);
        return legacy;
    }

    private static Map<String, Integer> itemQuantities() {
        return Items.Items_List.stream()
                .collect(Collectors.toMap(item -> item.name, Item::getQuantity));
    }

    private static java.util.List<Item> tieredToolItems() {
        return Items.Items_List.stream()
                .filter(item -> item instanceof Tool && item != Items.Omnitool)
                .toList();
    }

    private static void zeroTieredTools() {
        tieredToolItems().forEach(item -> item.restoreQuantity(0));
    }

    private static void restoreQuantities(Map<String, Integer> quantities) {
        quantities.forEach((name, quantity) -> Items.find(name).restoreQuantity(quantity));
    }

    private static String encodeId(String value) {
        return java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
