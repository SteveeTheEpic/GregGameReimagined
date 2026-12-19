package de.stevee.greggame.infrastructure.persistence;

import de.stevee.greggame.application.service.PlayerActions;


import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.crafting.RecipeRegistry;

import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.autocrafting.AutoCraftingService;
import de.stevee.greggame.domain.crafting.autocrafting.CraftingPattern;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.AutoFarming;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.item.Tool;
import de.stevee.greggame.domain.inventory.InventoryPins;
import de.stevee.greggame.domain.crafting.modifier.SpeedModifier;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.MachineCatalog;
import de.stevee.greggame.domain.machine.MachineGroups;
import de.stevee.greggame.domain.machine.MachineRegistry;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.machine.PassiveProcessing;
import de.stevee.greggame.domain.machine.SteamSupply;
import de.stevee.greggame.domain.machine.NanochipComplex;
import de.stevee.greggame.domain.machine.NanochipComplex.Command;
import de.stevee.greggame.domain.machine.NanochipModule;
import de.stevee.greggame.domain.machine.HeatingCoil;
import de.stevee.greggame.domain.machine.structure.MachinePart;
import de.stevee.greggame.application.service.HeatingCoilService;
import de.stevee.greggame.domain.process.GameProcess;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.process.ProcessState;
import de.stevee.greggame.application.service.TutorialService;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.domain.quest.StoryArchive;
import de.stevee.greggame.domain.quest.Achievements;
import de.stevee.greggame.domain.quest.QuestTestState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Properties;
import java.util.Map;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class SaveServiceTest {
    @TempDir Path temporaryDirectory;

    @Test
    void steamWorkshopBuildsTheFirstTurbineWithoutEuAndItsPipeSurvivesReload() throws Exception {
        ContentBootstrap.initialize();
        SaveService saves = new SaveService(temporaryDirectory);
        saves.create("before-steam");
        var processes = ProcessManager.getInstance();
        try {
            Energy.setStored(0);
            Energy.restoreGeneratorTicks(Map.of());
            QuestService.getInstance().restore(QuestTestState.through("main.metals"));
            Machines.BOILER.setCount(0);
            Machines.BOILER.setCount(2);
            Machines.STEAM_WORKSHOP.setCount(0);
            Machines.STEAM_WORKSHOP.setCount(1);
            var turbine = Machines.GENERATORS.get(Progression.Tier.ULV);
            turbine.setCount(0);
            var boiler = Machines.BOILER.getOwnedInstances().getFirst();
            var otherBoiler = Machines.BOILER.getOwnedInstances().getLast();
            var workshop = Machines.STEAM_WORKSHOP.getOwnedInstances().getFirst();
            var crush = RecipeRegistry.get("Steam Iron Ore Crushing");
            var balance = RecipeRegistry.get("Steam Turbine Rotor Balancing");
            var generateSteam = RecipeRegistry.get("Boiler Steam Generation");
            otherBoiler.getFluidTank().add(Fluids.STEAM, 4_000);
            Items.IRON_ORE.restoreQuantity(1);
            Items.IRON_DUST.restoreQuantity(0);
            SteamSupply.connect(workshop, boiler);
            for (int tick = 0; tick < 10; tick++) PassiveProcessing.tick();
            assertFalse(crush.getPlan(workshop, 1).craftable());
            assertEquals(4_000, otherBoiler.getFluidTank().quantity(Fluids.STEAM));
            assertTrue(SteamSupply.status(workshop).contains("boiler has no steam"));

            Items.Coal.restoreQuantity(3);
            boiler.getFluidTank().add(Fluids.WATER, 3_000);
            GameProcess burn = generateSteam.startOnMachineExactly(boiler, 1);
            processes.tick(burn.getDurationTicks());
            for (int tick = 0; tick < 5; tick++) PassiveProcessing.tick();
            assertEquals(500, workshop.getFluidTank().quantity(Fluids.STEAM));
            for (int tick = 0; tick < 35; tick++) PassiveProcessing.tick();
            assertEquals(4_000, workshop.getFluidTank().quantity(Fluids.STEAM));
            assertEquals(0, boiler.getFluidTank().quantity(Fluids.STEAM));

            GameProcess crushing = crush.startOnMachineExactly(workshop, 1);
            processes.tick(crushing.getDurationTicks());
            assertEquals(2, Items.IRON_DUST.getQuantity());
            assertTrue(balance.isProgressionUnlocked());
            var buildTurbine = RecipeRegistry.get(turbine.id());
            buildTurbine.itemInputs().forEach(Item::restoreQuantity);
            Items.STEAM_TURBINE_ROTOR.restoreQuantity(0);
            balance.itemInputs().forEach(Item::restoreQuantity);
            GameProcess rotor = balance.startOnMachineExactly(workshop, 1);
            processes.tick(rotor.getDurationTicks());
            GameProcess building = buildTurbine.start(1);
            assertNotNull(building);
            processes.tick(building.getDurationTicks());
            assertEquals(0, Energy.getStored());
            assertEquals(1, turbine.getCount());
            var generator = turbine.getOwnedInstances().getFirst();

            SteamSupply.connect(workshop, null);
            SteamSupply.connect(generator, boiler);
            for (int batch = 0; batch < 2; batch++) {
                var steam = generateSteam.startOnMachineExactly(boiler, 1);
                processes.tick(steam.getDurationTicks());
            }
            for (int tick = 0; tick < 80; tick++) PassiveProcessing.tick();
            Energy.tick();
            assertTrue(Energy.getStored() > 0);
            saves.create("steam-line");

            String boilerId = boiler.id();
            String generatorId = generator.id();
            SteamSupply.connect(generator, null);
            saves.load("steam-line");
            assertEquals(boilerId, MachineRegistry.instanceById(generatorId).getSteamSourceId());
        } finally {
            processes.cancelAll();
            saves.load("before-steam");
        }
    }

    @Test
    void offlineProductionUsesFuelAndFarmCapacityAndIsCommittedOnlyOnce() throws Exception {
        Instant savedAt = Instant.parse("2026-01-01T00:00:00Z");
        var original = new SaveService(temporaryDirectory.resolve("original"));
        original.create("before");
        int woodCapacity = Items.Wood.getCapacity();
        try {
            AutoFarming.restore(Map.of());
            Items.Omnitool.restoreQuantity(1);
            Items.Wood.restoreQuantity(0);
            Items.Wood.setCapacity(3);
            AutoFarming.setActive(Items.Wood, true);
            var generator = Machines.GENERATORS.get(Progression.Tier.ULV);
            generator.setCount(1);
            generator.getOwnedInstance(1).getFluidTank().restore(Map.of(Fluids.STEAM.id(), 8_000L));
            Energy.setCapacity(10_000);
            Energy.setStored(0);
            Energy.restoreGeneratorTicks(Map.of());
            var writer = new SaveService(temporaryDirectory, ignored -> { }, System::nanoTime,
                    () -> savedAt);
            writer.create("offline");

            Instant reopenTime = savedAt.plusSeconds(10);
            var failing = new SaveService(temporaryDirectory, stage -> {
                if (stage == SaveService.SaveStage.COMMIT_RECORD_MOVE) throw new IOException("Interrupted commit");
            }, System::nanoTime, () -> reopenTime);
            assertThrows(IOException.class, () -> failing.load("offline"));
            assertEquals(0, Items.Wood.getQuantity());
            assertEquals(0, Energy.getStored());
            assertEquals(savedAt, writer.listSlots().getFirst().savedAt());

            var reopened = new SaveService(temporaryDirectory, ignored -> { }, System::nanoTime, () -> reopenTime);
            var result = reopened.loadLatestOrInitialize().offline();
            assertEquals(10_000, result.simulatedMillis());
            assertTrue(result.gains().contains("Wood"));
            assertEquals(3, Items.Wood.getQuantity());
            assertEquals(1_600, Energy.getStored());
            assertEquals(0, generator.getOwnedInstance(1).getFluidTank().quantity(Fluids.STEAM));
            assertEquals(800, Energy.snapshotGeneratorTicks().get(generator.getOwnedInstance(1).id()));
            assertEquals(reopenTime, reopened.getLastSavedAt());

            var secondOpen = new SaveService(temporaryDirectory, ignored -> { }, System::nanoTime, () -> reopenTime);
            assertFalse(secondOpen.load("offline").offline().applied());
            assertEquals(1_600, Energy.getStored());
            assertEquals(3, Items.Wood.getQuantity());
        } finally {
            Items.Wood.setCapacity(woodCapacity);
            original.load("before");
        }
    }

    @Test
    void resumingAnInMemoryWorldConsumesItsPauseIntervalOnce() throws Exception {
        var original = new SaveService(temporaryDirectory.resolve("original"));
        original.create("before");
        try {
            var now = new AtomicReference<>(Instant.parse("2026-01-01T00:00:00Z"));
            var saves = new SaveService(temporaryDirectory, ignored -> { }, System::nanoTime, now::get);
            AutoFarming.restore(Map.of());
            Items.Omnitool.restoreQuantity(1);
            Items.Wood.restoreQuantity(0);
            AutoFarming.setActive(Items.Wood, true);
            saves.create("resume");
            saves.markPaused();
            now.set(now.get().minusSeconds(1));
            assertFalse(saves.resumeOffline().applied(), "Clock changes never grant negative time");
            saves.markPaused();
            now.set(now.get().plusSeconds(6));
            assertEquals(6_000, saves.resumeOffline().simulatedMillis());
            assertTrue(Items.Wood.getQuantity() >= 6);
            assertFalse(saves.resumeOffline().applied());
        } finally {
            original.load("before");
        }
    }

    @Test
    void orbitalMiningProvidesTheSurveyDataForStellarProduction() throws Exception {
        ContentBootstrap.initialize();
        var saves = new SaveService(temporaryDirectory);
        saves.create("original");
        var processes = ProcessManager.getInstance();
        try {
            saves.openDeveloperSave();
            var elevator = Machines.SPACE_ELEVATOR.getOwnedInstance(1);
            var eye = Machines.EYE_OF_HARMONY.getOwnedInstance(1);
            var survey = RecipeRegistry.get("UIV Resource Extraction");
            var stellar = RecipeRegistry.get("UMV Resource Extraction");
            var construction = RecipeRegistry.get(Machines.EYE_OF_HARMONY.id());
            Items.ORBITAL_SURVEY_DATA.restoreQuantity(0);
            Items.IRON_ORE.restoreQuantity(0);
            Items.COPPER_ORE.restoreQuantity(0);
            Items.IRON_INGOT.restoreQuantity(0);
            Items.COPPER_INGOT.restoreQuantity(0);
            Items.FOUNDRY_STOCK.restoreQuantity(0);
            assertFalse(construction.getPlan(1).craftable());
            assertFalse(survey.getPlan(elevator, 1).craftable(), "UIV survey needs a hatch upgrade");
            elevator.setEnergyHatchTier(Energy.VF.UIV);
            var initialFuel = elevator.getFluidTank().quantity(Fluids.HYDROGEN_PLASMA);
            for (int i = 0; i < 2; i++) {
                var process = survey.startOnMachineExactly(elevator, 1);
                processes.tick(process.getDurationTicks());
                assertEquals(ProcessState.COMPLETED, process.getState());
            }
            assertEquals(4, Items.ORBITAL_SURVEY_DATA.getQuantity());
            assertEquals(initialFuel - 2_500, elevator.getFluidTank().quantity(Fluids.HYDROGEN_PLASMA));
            assertEquals(400_000, Items.IRON_ORE.getQuantity());
            assertEquals(100_000, Items.COPPER_ORE.getQuantity());
            assertFalse(construction.getPlan(1).craftable(), "Survey data alone cannot pay the construction costs");
            var furnace = Machines.ELECTRIC_BLAST_FURNACE.getOwnedInstance(1);
            var bulkIron = RecipeRegistry.get("Bulk Iron Ore Smelting");
            assertFalse(bulkIron.getPlan(furnace, 1).craftable(), "Bulk smelting needs a UV hatch");
            furnace.setEnergyHatchTier(Energy.VF.UV);
            var smeltingPlan = bulkIron.getPlan(furnace, Long.MAX_VALUE);
            assertTrue(smeltingPlan.craftable(), smeltingPlan.reason());
            assertEquals(100_000L * smeltingPlan.parallel(), smeltingPlan.inputs().get(Items.IRON_ORE).longValue());
            for (String id : List.of("Bulk Iron Ore Smelting", "Bulk Copper Ore Smelting")) {
                var refining = RecipeRegistry.get(id).startOnMachineExactly(furnace, 1);
                processes.tick(refining.getDurationTicks());
                assertEquals(ProcessState.COMPLETED, refining.getState());
            }
            assertEquals(100_000, Items.IRON_INGOT.getQuantity());
            assertEquals(25_000, Items.COPPER_INGOT.getQuantity());
            assertFalse(construction.getPlan(1).craftable(), "Smelted ingots must be packed into Foundry Stock");
            var stockRecipe = RecipeRegistry.get(Items.FOUNDRY_STOCK.id());
            var workstation = Machines.EVENT_HORIZON_FORGE.getOwnedInstance(1);
            Machines.NANO_FORGE.setCount(0);
            Items.CARBON_NANITES.restoreQuantity(0);
            workstation.getFluidTank().restore(Map.of(Fluids.HYDROGEN_PLASMA.id(), 1_000L));
            var synthesis = RecipeRegistry.get("UU-Matter Synthesis").startOnMachineExactly(workstation, 1);
            processes.tick(synthesis.getDurationTicks());
            assertEquals(ProcessState.COMPLETED, synthesis.getState());
            var forgeRecipe = RecipeRegistry.get(Machines.NANO_FORGE.id());
            assertFalse(forgeRecipe.getPlan(workstation, 1).craftable(), "Nano Forge construction needs Carbon Nanites");
            var seedRecipe = RecipeRegistry.get("Carbon Nanite Seed Assembly");
            for (int batch = 0; batch < 2; batch++) {
                var assembly = seedRecipe.startOnMachineExactly(workstation, 1);
                processes.tick(assembly.getDurationTicks());
                assertEquals(ProcessState.COMPLETED, assembly.getState());
            }
            var forgeConstruction = forgeRecipe.startOnMachineExactly(workstation, 1);
            processes.tick(forgeConstruction.getDurationTicks());
            assertEquals(ProcessState.COMPLETED, forgeConstruction.getState());
            var nanoForge = Machines.NANO_FORGE.getOwnedInstance(1);
            PlayerActions.applyStandardAssembly(nanoForge);
            PlayerActions.transferFluid(workstation, nanoForge, Fluids.UU_MATTER, 6_000);
            var carbonRecipe = RecipeRegistry.get(Items.CARBON_NANITES.id());
            var carbonBatch = carbonRecipe.startOnMachineExactly(nanoForge, 1);
            processes.tick(carbonBatch.getDurationTicks());
            assertEquals(ProcessState.COMPLETED, carbonBatch.getState());
            var naniteRecipe = RecipeRegistry.get(Items.IRON_COPPER_FABRICATOR_NANITES.id());
            Items.IRON_COPPER_FABRICATOR_NANITES.restoreQuantity(0);
            var naniteBatch = naniteRecipe.startOnMachineExactly(nanoForge, 1);
            processes.tick(naniteBatch.getDurationTicks());
            assertEquals(ProcessState.COMPLETED, naniteBatch.getState());
            assertEquals(8, Items.IRON_COPPER_FABRICATOR_NANITES.getQuantity());
            assertFalse(construction.getPlan(1).craftable(), "Fabricator Nanites cannot pay the bulk stock cost");
            assertEquals(100_000, Items.IRON_INGOT.getQuantity());
            assertEquals(25_000, Items.COPPER_INGOT.getQuantity());
            for (int batch = 0; batch < 20; batch++) {
                var fabrication = stockRecipe.startOnMachineExactly(workstation, 1);
                processes.tick(fabrication.getDurationTicks());
                assertEquals(ProcessState.COMPLETED, fabrication.getState());
            }
            assertEquals(20, Items.FOUNDRY_STOCK.getQuantity());
            var constructionPlan = construction.getPlan(1);
            assertTrue(constructionPlan.craftable(), constructionPlan.reason());
            var buildEye = construction.startOnMachineExactly(constructionPlan.machine(), 1);
            processes.tick(buildEye.getDurationTicks());
            assertEquals(ProcessState.COMPLETED, buildEye.getState());
            assertEquals(0, Items.IRON_INGOT.getQuantity());
            assertEquals(0, Items.COPPER_INGOT.getQuantity());
            assertEquals(0, Items.FOUNDRY_STOCK.getQuantity());
            assertFalse(stellar.matchesMachine(elevator));
            var earlierStock = Items.SPACETIME_DUST.getQuantity();
            var simulation = stellar.startOnMachineExactly(eye, 1);
            processes.tick(simulation.getDurationTicks());
            assertEquals(ProcessState.COMPLETED, simulation.getState());
            assertEquals(earlierStock + 4_000, Items.SPACETIME_DUST.getQuantity());
            var terrestrial = RecipeRegistry.get("Terrestrial Resource Simulation");
            var oreBatch = terrestrial.startOnMachineExactly(eye, 1);
            processes.tick(oreBatch.getDurationTicks());
            assertEquals(ProcessState.COMPLETED, oreBatch.getState());
            assertEquals(800_000, Items.IRON_ORE.getQuantity());
            assertEquals(200_000, Items.COPPER_ORE.getQuantity());
        } finally {
            processes.cancelAll();
            saves.load("original");
        }
    }

    @Test
    void movedOrbitalAndNanoForgeRepeatSelectionsDoNotInvalidateAWorldSave() throws Exception {
        ContentBootstrap.initialize();
        var saves = new SaveService(temporaryDirectory);
        saves.create("original");
        try {
            saves.openDeveloperSave();
            var legacy = MachineRegistry.get("Large " + Machines.EXOTIC_MATTER_ASSEMBLER.id());
            legacy.getOwnedInstance(1).setCustomName("Legacy extractor");
            Machines.NANO_FORGE.getOwnedInstance(1).setCustomName("Legacy Nano Forge");
            Items.FOUNDRY_STOCK.restoreQuantity(37);
            Items.SILICON_WAFER_SINGULARITY.restoreQuantity(11);
            var xml = new Properties();
            xml.loadFromXML(new java.io.ByteArrayInputStream(saves.exportNetworkSnapshot()));
            String key = xml.stringPropertyNames().stream().filter(candidate -> candidate.endsWith(".customName")
                    && xml.getProperty(candidate).equals("Legacy extractor")).findFirst().orElseThrow();
            xml.setProperty(key.substring(0, key.length() - "customName".length()) + "repeatRecipe",
                    "UEV Resource Extraction");
            String forgeKey = xml.stringPropertyNames().stream().filter(candidate -> candidate.endsWith(".customName")
                    && xml.getProperty(candidate).equals("Legacy Nano Forge")).findFirst().orElseThrow();
            String repeatKey = forgeKey.substring(0, forgeKey.length() - "customName".length()) + "repeatRecipe";
            for (String movedRecipe : List.of("Iron-Copper Nanite Swarm", "Bulk Foundry Nanite Fabrication",
                    "Phase-Locked Silicon Nanites", "Self-Winding Copper Nanites", "Magmatter Plate Singularity")) {
                xml.setProperty(repeatKey, movedRecipe);
                var payload = new java.io.ByteArrayOutputStream();
                xml.storeToXML(payload, null);
                saves.applyNetworkSnapshot(payload.toByteArray());
                assertEquals("Legacy extractor", legacy.getOwnedInstance(1).getCustomName());
                assertTrue(legacy.getOwnedInstance(1).getRepeatRecipeId().isEmpty());
                assertTrue(Machines.NANO_FORGE.getOwnedInstance(1).getRepeatRecipeId().isEmpty(), movedRecipe);
                assertEquals(37, Items.FOUNDRY_STOCK.getQuantity());
                assertEquals(11, Items.SILICON_WAFER_SINGULARITY.getQuantity());
            }
        } finally {
            saves.load("original");
        }
    }

    @Test
    void nanochipRoutesAndBuffersSurviveReloadAndOpticalNeedsTwoWaterGrades() throws Exception {
        ContentBootstrap.initialize();
        var saves = new SaveService(temporaryDirectory);
        saves.create("original");
        try {
            saves.openDeveloperSave();
            var machine = Machines.NANOCHIP_ASSEMBLY_COMPLEX.getOwnedInstance(1);
            var complex = machine.nanochip();
            int slot = 0;
            for (var module : NanochipComplex.PRIMITIVE_LINE) complex.command(Command.INSTALL, module.name(), slot++);
            int matrix = slot - 1;
            int before = Items.ULV_CIRCUIT.getQuantity();
            complex.command(Command.INPUT, "15", matrix);
            complex.command(Command.TOGGLE_ALL, "", 1);
            tickNanochip(200);
            assertEquals(before, Items.ULV_CIRCUIT.getQuantity());
            assertFalse(complex.vacuumLines().isEmpty());
            complex.command(Command.INPUT, "6", matrix);
            tickNanochip(150);
            assertTrue(Items.ULV_CIRCUIT.getQuantity() > before);
            String snapshot = complex.encode();
            saves.save(SaveService.DEVELOPER_SLOT);
            saves.load(SaveService.DEVELOPER_SLOT);
            machine = Machines.NANOCHIP_ASSEMBLY_COMPLEX.getOwnedInstance(1);
            complex = machine.nanochip();
            assertEquals(snapshot, complex.encode());

            complex.command(Command.TOGGLE_ALL, "", 0);
            complex.command(Command.CIRCUIT, "UV", 0);
            complex.command(Command.REMOVE, "", 4);
            complex.command(Command.REMOVE, "", 5);
            complex.command(Command.INSTALL, NanochipModule.STRAND.name(), 4);
            complex.command(Command.INSTALL, NanochipModule.OPTICAL.name(), 5);
            machine.getFluidTank().restore(Map.of(Fluids.PURIFIED_WATER_3.id(), 24_000L));
            int opticalCircuits = Items.UV_CIRCUIT.getQuantity();
            complex.command(Command.TOGGLE_ALL, "", 1);
            tickNanochip(160);
            assertEquals(opticalCircuits, Items.UV_CIRCUIT.getQuantity());
            assertEquals("Requires two purified water grades", complex.slots().get(5).status());
            machine.getFluidTank().add(Fluids.PURIFIED_WATER_4, 24_000);
            tickNanochip(160);
            assertTrue(Items.UV_CIRCUIT.getQuantity() > opticalCircuits);
            assertTrue(machine.getFluidTank().quantity(Fluids.PURIFIED_WATER_3) < 24_000);
            assertTrue(machine.getFluidTank().quantity(Fluids.PURIFIED_WATER_4) < 24_000);
        } finally {
            saves.load("original");
        }
    }

    @Test
    void nanochipMatrixCanRunWithCompressedStockAndNoLooseIngots() throws Exception {
        var saves = new SaveService(temporaryDirectory);
        saves.create("original");
        try {
            saves.openDeveloperSave();
            var complex = Machines.NANOCHIP_ASSEMBLY_COMPLEX.getOwnedInstance(1).nanochip();
            complex.command(Command.INSTALL, NanochipModule.MATRIX.name(), 0);
            complex.command(Command.CIRCUIT, "UEV", 0);
            var snapshot = complex.encode().split("\\|", -1);
            snapshot[4] = "UEV,6,OPTICAL,34;UEV,6,BIO,34;UEV,6,PART,34;UEV,6,STRAND,34";
            complex.restore(String.join("|", snapshot));
            Items.IRON_INGOT.restoreQuantity(0);
            Items.COPPER_INGOT.restoreQuantity(0);
            Items.FOUNDRY_STOCK.restoreQuantity(1);
            int before = Items.UEV_CIRCUIT.getQuantity();
            complex.command(Command.TOGGLE_ALL, "", 1);
            tickNanochip(200);
            assertEquals(before, Items.UEV_CIRCUIT.getQuantity());
            Items.FOUNDRY_STOCK.addQuantity(1);
            tickNanochip(200);
            assertEquals(before + 34, Items.UEV_CIRCUIT.getQuantity());
            assertEquals(0, Items.FOUNDRY_STOCK.getQuantity());
        } finally {
            saves.load("original");
        }
    }

    private static void tickNanochip(int count) {
        for (int tick = 0; tick < count; tick++) {
            Energy.beginProcessTick();
            NanochipComplex.tickAll();
        }
    }

    @Test
    void repeatExtractionSurvivesSavingDuringAnUnfinishedBatch() throws Exception {
        ContentBootstrap.initialize();
        var saves = new SaveService(temporaryDirectory);
        saves.create("original");
        try {
            saves.openDeveloperSave();
            var recipe = RecipeRegistry.get("LV River Gravel Bar Survey");
            assertNotNull(recipe);
            var machine = recipe.machine().getOwnedInstance(1);
            machine.getFluidTank().restore(Map.of(Fluids.WATER.id(), 500L));
            int gravel = Items.Gravel.getQuantity();
            PassiveProcessing.configure(machine, recipe);
            for (int i = 0; i < 5; i++) PassiveProcessing.tick();
            assertTrue(ProcessManager.getInstance().getActive().stream().anyMatch(job -> job.getMachine() == machine));
            assertTrue(saves.saveOnShutdown());
            saves.load(SaveService.DEVELOPER_SLOT);
            assertTrue(ProcessManager.getInstance().getActive().isEmpty());
            assertEquals(gravel, Items.Gravel.getQuantity());
            var reloaded = recipe.machine().getOwnedInstance(1);
            assertEquals(recipe.id(), reloaded.getRepeatRecipeId());
            assertEquals(500, reloaded.getFluidTank().quantity(Fluids.WATER));
            assertEquals(0, reloaded.getItemOutputBuffer().quantity(Items.Gravel));
        } finally {
            PassiveProcessing.cancelRunningBatches();
            saves.load("original");
        }
    }

    @Test
    void parallelFarmingPersistsIndependentProgressAndRespectsInventoryCapacity() throws Exception {
        ContentBootstrap.initialize();
        var saves = new SaveService(temporaryDirectory);
        saves.create("original");
        int capacity = Items.Wood.getCapacity();
        try {
            AutoFarming.restore(Map.of());
            Items.Omnitool.restoreQuantity(1);
            Items.Wood.restoreQuantity(0);
            Items.Sand.restoreQuantity(0);
            Items.Wood.setCapacity(1);
            AutoFarming.setActive(Items.Wood, true);
            for (int i = 1; i < GameProcess.TICKS_PER_SECOND; i++) AutoFarming.tick();
            assertEquals(0, Items.Wood.getQuantity());
            AutoFarming.setActive(Items.Sand, true);
            AutoFarming.tick();
            assertEquals(1, Items.Wood.getQuantity());
            assertEquals(0, Items.Sand.getQuantity());
            for (int i = 0; i < GameProcess.TICKS_PER_SECOND; i++) AutoFarming.tick();
            assertEquals(1, Items.Wood.getQuantity());
            assertEquals(1, Items.Sand.getQuantity());
            saves.create("autofarm");

            AutoFarming.setActive(Items.Wood, false);
            assertEquals(Map.of(Items.Sand, 1), AutoFarming.snapshot());
            saves.load("autofarm");
            assertEquals(Map.of(Items.Wood, 0, Items.Sand, 1), AutoFarming.snapshot());
            Items.Wood.subQuantity(1);
            for (int i = 1; i < GameProcess.TICKS_PER_SECOND; i++) AutoFarming.tick();
            assertEquals(0, Items.Wood.getQuantity());
            assertEquals(2, Items.Sand.getQuantity());
            AutoFarming.tick();
            assertEquals(1, Items.Wood.getQuantity());
        } finally {
            Items.Wood.setCapacity(capacity);
            saves.load("original");
        }
    }

    @Test
    void oldDeveloperSandboxGetsNewTestRigsWithoutLosingExistingMachines() throws Exception {
        var saves = new SaveService(temporaryDirectory);
        saves.create("original");
        try {
            Machines.NANO_FORGE.setCount(1);
            var existing = Machines.NANO_FORGE.getOwnedInstance(1);
            existing.restoreDevelopmentTier(2);
            existing.setCustomName("Original Forge");
            Items.IRON_INGOT.restoreQuantity(600_000_000);
            saves.create(SaveService.DEVELOPER_SLOT);
            saves.load(SaveService.DEVELOPER_SLOT);

            var kept = Machines.NANO_FORGE.getOwnedInstance(1);
            var rig = Machines.NANO_FORGE.getOwnedInstance(2);
            assertEquals("Original Forge", kept.getCustomName());
            assertEquals(2, kept.getDevelopmentTier());
            assertEquals(4, rig.getDevelopmentTier());
            assertTrue(rig.isFormed());
            assertTrue(RecipeRegistry.get("Carbon Nanite Replication").getPlan(rig, 1).craftable());
            assertTrue(Items.IRON_INGOT.getQuantity() >= 600_000_000);
            assertTrue(Items.SILICON_PHASE_CONTROL_NANITES.getQuantity() >= 512);
            assertTrue(QuestService.getInstance().hasUnlock("stargate.complete"));

            Items.Wood.restoreQuantity(7);
            saves.save(SaveService.DEVELOPER_SLOT);
            saves.load(SaveService.DEVELOPER_SLOT);
            assertEquals(7, Items.Wood.getQuantity(), "A current developer save is not restocked on every load");
            assertEquals(2, Machines.NANO_FORGE.getCount(), "Loading does not duplicate test rigs");
        } finally {
            saves.load("original");
        }
    }

    @Test
    void developerSandboxStartsUnlockedAndCanSwitchBackToTheCampaign() throws Exception {
        ContentBootstrap.initialize();
        SaveService saves = new SaveService(temporaryDirectory);
        saves.create("original");
        try {
            Items.Wood.restoreQuantity(2);
            saves.create("campaign");
            Items.Wood.restoreQuantity(3);
            var campaignQuests = QuestService.getInstance().snapshot();

            assertEquals(SaveService.DEVELOPER_SLOT, saves.openDeveloperSave().slotId());
            assertEquals(Energy.VF.MAX, Progression.networkVoltage());
            assertEquals(Energy.getCapacity(), Energy.getStored());
            assertTrue(Items.Wood.getQuantity() >= 512);
            assertTrue(AutoCraftingService.getInstance().isUnlocked());
            var quests = QuestService.getInstance();
            assertEquals(quests.getDefinitions().size(), quests.snapshot().completed().size());
            var achievements = Achievements.visible();
            assertTrue(achievements.size() > 50);
            assertEquals(quests.getDefinitions().size(), achievements.size());
            assertEquals(achievements.size(), achievements.stream().map(achievement -> achievement.milestone().id()).distinct().count());
            assertTrue(achievements.stream().allMatch(Achievements.Achievement::earned));
            assertTrue(MachineRegistry.all().stream().allMatch(machine -> !machine.getOwnedInstances().isEmpty()));
            var unformed = MachineRegistry.allInstances().stream().filter(Machine::isMultiblock)
                    .filter(machine -> MachineCatalog.constructionRecipe(machine.getDefinition()) != null)
                    .filter(machine -> !machine.isFormed()).map(Machine::displayName).toList();
            assertTrue(unformed.isEmpty(), "Unformed sandbox machines: " + unformed);

            Items.Wood.restoreQuantity(7);
            saves.switchSave("campaign");
            assertEquals(3, Items.Wood.getQuantity());
            assertEquals(campaignQuests, quests.snapshot());
            assertThrows(java.nio.file.FileAlreadyExistsException.class, saves::createDeveloperSave);
            saves.openDeveloperSave();
            assertEquals(7, Items.Wood.getQuantity(), "Reopening preserves sandbox changes");
        } finally {
            saves.load("original");
        }
    }

    @Test
    void claimedStoryChapterSurvivesSavingAndLoading() throws Exception {
        ContentBootstrap.initialize();
        var saves = new SaveService(temporaryDirectory);
        var quests = QuestService.getInstance();
        var original = quests.snapshot();
        int planks = Items.Planks.getQuantity();
        int coal = Items.Coal.getQuantity();
        String questId = "main.starter-wood";
        try {
            quests.restore(QuestTestState.through(questId));
            Items.Planks.restoreQuantity(0);
            Items.Coal.restoreQuantity(0);
            assertTrue(quests.claimReward(questId));
            saves.create("claimed");

            quests.restore(QuestService.ProgressSnapshot.empty());
            Items.Planks.restoreQuantity(0);
            Items.Coal.restoreQuantity(0);
            saves.load("claimed");

            assertEquals(QuestService.RewardStatus.CLAIMED, quests.getRewardStatus(questId));
            assertFalse(quests.claimReward(questId));
            assertEquals("last-shift", StoryArchive.claimedReward(questId).id());
            assertEquals(0, Items.Planks.getQuantity());
            assertEquals(0, Items.Coal.getQuantity());
        } finally {
            Items.Planks.restoreQuantity(planks);
            Items.Coal.restoreQuantity(coal);
            quests.restore(original);
        }
    }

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
            testMachineInstance.setProductionPaused(true);
            testMachineInstance.clearModules();
            testMachineInstance.addModule(new de.stevee.greggame.domain.machine.module.Module(
                    "Saved speed", new SpeedModifier(0.6)));
            TutorialService.getInstance().restoreSequence(3, false);
            Recipe activeCraft = new Recipe("Save interruption " + java.util.UUID.randomUUID())
                    .addItem(wood.getAmount(2)).addOutput(Items.Planks.getAmount(1))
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
            testMachineInstance.setProductionPaused(false);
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
            assertTrue(testMachineInstance.isProductionPaused());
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
            assertEquals("14", properties.getProperty("meta.version"));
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
                    save.get(10, java.util.concurrent.TimeUnit.SECONDS);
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
            assertEquals(14, initial.listSlots().getFirst().version());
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
                        if (!allowCommit.await(10, java.util.concurrent.TimeUnit.SECONDS)) {
                            throw new IOException("Timed out waiting to commit");
                        }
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
            assertTrue(captured.await(10, java.util.concurrent.TimeUnit.SECONDS), "Older writer did not capture a snapshot");

            Items.Wood.restoreQuantity(4);
            saves.save("stale");
            allowCommit.countDown();
            ExecutionException failure = assertThrows(ExecutionException.class, () -> olderSave.get(10, java.util.concurrent.TimeUnit.SECONDS));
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
        var clock = new java.util.concurrent.atomic.AtomicLong();
        SaveService saves = new SaveService(temporaryDirectory, stage -> { }, clock::get);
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
                .addItem(input.getAmount(1)).addOutput(new Item("Autosave output " + java.util.UUID.randomUUID()).getAmount(1))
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
            assertFalse(saves.autosaveIfSafe());
            clock.addAndGet(java.util.concurrent.TimeUnit.SECONDS.toNanos(1));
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
