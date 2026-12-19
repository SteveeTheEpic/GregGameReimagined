package de.stevee.greggame.domain.crafting;

import de.stevee.greggame.application.service.HeatingCoilService;
import de.stevee.greggame.application.service.PlayerActions;
import de.stevee.greggame.application.service.MultiblockUpgrades;
import de.stevee.greggame.application.scheduler.GameTick;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.energy.Energy.VF;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.HeatingCoil;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.process.ProcessState;
import de.stevee.greggame.domain.quest.Achievements;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.domain.quest.QuestTestState;
import de.stevee.greggame.domain.quest.Quests;
import de.stevee.greggame.infrastructure.persistence.SaveService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.math.BigInteger;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class StargateProjectTest {
    @TempDir Path temporaryDirectory;

    @Test
    void singularityRecipesSupplyTheUnlimitedCapacitorAndRecoverFoundryStock() throws Exception {
        var saves = new SaveService(temporaryDirectory);
        saves.create("original");
        try {
            saves.openDeveloperSave();
            Machines.EVENT_HORIZON_CAPACITOR.setCount(0);
            long finiteCapacity = Energy.getCapacity();
            Energy.add(Long.MAX_VALUE);
            assertEquals(BigInteger.valueOf(finiteCapacity), Energy.getStoredExact());

            var compressor = maxHatch(Machines.BLACK_HOLE_COMPRESSOR);
            compressor.getFluidTank().restore(Map.of(Fluids.STABILIZED_PLASMA.id(), 1_500L));
            Items.IRON_INGOT.restoreQuantity(100_000);
            Items.COPPER_INGOT.restoreQuantity(25_000);
            Items.FOUNDRY_SINGULARITY.restoreQuantity(0);
            Items.FOUNDRY_STOCK.restoreQuantity(0);
            run(Items.FOUNDRY_SINGULARITY.id(), compressor);
            run("Bulk Foundry Nanite Fabrication", Machines.EVENT_HORIZON_FORGE.getOwnedInstance(1));
            assertEquals(0, Items.IRON_INGOT.getQuantity());
            assertEquals(0, Items.COPPER_INGOT.getQuantity());
            assertEquals(0, Items.FOUNDRY_SINGULARITY.getQuantity());
            assertEquals(20, Items.FOUNDRY_STOCK.getQuantity());

            var godforge = maxHatch(Machines.GODFORGE);
            godforge.getFluidTank().restore(Map.of());
            Items.IRON_INGOT.restoreQuantity(100_000_000);
            Items.SPACETIME_PLATE.restoreQuantity(100_000_000);
            Items.IRON_SINGULARITY.restoreQuantity(0);
            Items.SPACETIME_PLATE_SINGULARITY.restoreQuantity(0);
            Items.GRAVITATIONAL_CORE.restoreQuantity(0);
            run("Melt Iron Ingot Lot", godforge);
            PlayerActions.transferFluid(godforge, compressor, Fluids.MOLTEN_IRON, 100_000);
            run(Items.IRON_SINGULARITY.id(), compressor);
            run("Melt SpaceTime Plate Lot", godforge);
            PlayerActions.transferFluid(godforge, compressor, Fluids.MOLTEN_SPACETIME, 72);
            run(Items.SPACETIME_PLATE_SINGULARITY.id(), compressor);
            var assembly = maxHatch(Machines.GENERAL_ADVANCED_ASSEMBLY_LINE);
            assembly.getFluidTank().restore(Map.of(Fluids.STABILIZED_PLASMA.id(), 4_000L));
            run(Items.GRAVITATIONAL_CORE.id(), assembly);

            var capacitor = RecipeRegistry.get(Machines.EVENT_HORIZON_CAPACITOR.id());
            capacitor.itemInputs().forEach((item, amount) -> item.restoreQuantity(Math.max(amount, item.getQuantity())));
            run(capacitor.id(), Machines.SLAM.getOwnedInstance(1));
            assertEquals(0, Items.GRAVITATIONAL_CORE.getQuantity());
            assertTrue(Energy.hasUnlimitedStorage());
            assertTrue(Machines.EVENT_HORIZON_CAPACITOR.getOwnedInstance(1).isUnlimitedEnergyStorage());

            Energy.setStored(Long.MAX_VALUE);
            Energy.tick();
            var charged = Energy.getStoredExact();
            assertTrue(charged.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) > 0);
            saves.create("charged");
            byte[] network = saves.exportNetworkSnapshot();
            Energy.setStored(0);
            saves.load("charged");
            assertEquals(charged, Energy.getStoredExact());
            Energy.setStored(0);
            saves.applyNetworkSnapshot(network);
            assertEquals(charged, Energy.getStoredExact());
            Energy.beginProcessTick();
            assertFalse(Energy.consumeForProcess(1_000_000_000_000_000L, VF.MAX, 1,
                    Machines.SLAM.getOwnedInstance(1)), "Unlimited storage cannot bypass the machine's amperage");
            assertTrue(Energy.consumeForProcess(100, VF.MAX, 1, Machines.SLAM.getOwnedInstance(1)));
            assertEquals(charged.subtract(BigInteger.valueOf(100)), Energy.getStoredExact());
        } finally {
            ProcessManager.getInstance().cancelAll();
            saves.load("original");
        }
    }

    @Test
    void amperageUpgradeAllowsAnOverclockAtTheSameVoltageAndSurvivesReload() throws Exception {
        var saves = new SaveService(temporaryDirectory);
        saves.create("original");
        try {
            saves.openDeveloperSave();
            var machine = maxHatch(Machines.MEGA_BLAST_FURNACE);
            var recipe = Recipe.builder("Same-voltage overclock test").machine(machine).voltage(VF.MAX)
                    .input(Items.Wood.getAmount(1)).output(Items.Planks.getAmount(1)).energy(5_000_000_000L).duration(8).build();
            assertEquals(2, machine.getPortAmperage());
            assertEquals(8, recipe.getPlan(machine, 1).durationTicks());
            MultiblockUpgrades.apply(machine, MultiblockUpgrades.Kind.AMPERAGE, 2);
            saves.create("amperage");
            saves.load("amperage");
            machine = maxHatch(Machines.MEGA_BLAST_FURNACE);
            assertEquals(4, machine.getPortAmperage());
            var accelerated = recipe.getPlan(machine, 1);
            assertTrue(accelerated.craftable(), accelerated.reason());
            assertEquals(VF.MAX, accelerated.operatingVoltage());
            assertEquals(3, accelerated.requiredAmperage());
            assertEquals(4, accelerated.durationTicks());
            assertEquals(80_000_000_000L, accelerated.totalEnergy());
            long previousEnergy = Energy.getStored();
            var process = recipe.startOnMachineExactly(machine, 1);
            ProcessManager.getInstance().tick(4);
            assertEquals(ProcessState.COMPLETED, process.getState());
            assertEquals(previousEnergy - accelerated.totalEnergy(), Energy.getStored());
            MultiblockUpgrades.apply(machine, MultiblockUpgrades.Kind.OVERCLOCK, 0);
            assertEquals(8, recipe.getPlan(machine, 1).durationTicks());
        } finally {
            ProcessManager.getInstance().cancelAll();
            saves.load("original");
        }
    }

    @Test
    void optedInRepeatMachinesAutomaticallySupplyAnEyeOfHarmonySurveyAcrossReload() throws Exception {
        var saves = new SaveService(temporaryDirectory);
        saves.create("original");
        try {
            saves.openDeveloperSave();
            var mixer = maxHatch(Machines.TRANSCENDENT_PLASMA_MIXER);
            var godforge = maxHatch(Machines.GODFORGE);
            var eye = maxHatch(Machines.EYE_OF_HARMONY);
            for (Machine machine : List.of(mixer, godforge, eye)) machine.getFluidTank().restore(Map.of());
            PlayerActions.repeatRecipe(mixer, RecipeRegistry.get("Stellar Hydrogen Separation"));
            PlayerActions.repeatRecipe(godforge, RecipeRegistry.get("Godforge Hydrogen Ionization"));
            PlayerActions.repeatRecipe(eye, RecipeRegistry.get("Stargate Terrestrial Survey"));
            PlayerActions.setFluidLogistics(mixer, true);
            PlayerActions.setFluidLogistics(eye, true);
            int initialOre = Items.IRON_ORE.getQuantity();
            for (int tick = 0; tick < 600; tick++) GameTick.tick();
            assertEquals(0, godforge.getFluidTank().quantity(Fluids.HYDROGEN));
            assertEquals(0, eye.getFluidTank().quantity(Fluids.HYDROGEN_PLASMA));
            assertEquals(initialOre, Items.IRON_ORE.getQuantity());
            PlayerActions.setFluidLogistics(godforge, true);
            saves.create("linked");
            saves.load("linked");
            assertTrue(maxHatch(Machines.TRANSCENDENT_PLASMA_MIXER).isFluidLogisticsEnabled());
            assertTrue(maxHatch(Machines.GODFORGE).isFluidLogisticsEnabled());
            assertTrue(maxHatch(Machines.EYE_OF_HARMONY).isFluidLogisticsEnabled());
            eye = maxHatch(Machines.EYE_OF_HARMONY);
            for (int tick = 0; tick < 2_000 && eye.getItemOutputBuffer().quantity(Items.IRON_ORE) == 0; tick++) GameTick.tick();
            assertEquals(initialOre, Items.IRON_ORE.getQuantity());
            assertEquals(100_000_000, eye.getItemOutputBuffer().quantity(Items.IRON_ORE));
            saves.create("survey-output");
            saves.load("survey-output");
            assertEquals(100_000_000, maxHatch(Machines.EYE_OF_HARMONY).getItemOutputBuffer().quantity(Items.IRON_ORE));
        } finally {
            ProcessManager.getInstance().cancelAll();
            saves.load("original");
        }
    }

    @Test
    void stargateCompressesBillionsAndCompletesThroughItsQuestChapter() throws Exception {
        var saves = new SaveService(temporaryDirectory);
        saves.create("original");
        try {
            saves.openDeveloperSave();
            Machines.STARGATE.setCount(0);
            Machines.EVENT_HORIZON_CAPACITOR.setCount(0);
            Machines.STELLAR_ENERGY_BANK.setCount(0);
            Machines.STELLAR_PLASMA_DYNAMO.setCount(0);
            Machines.BLACK_HOLE_COMPRESSOR.setCount(0);
            var quests = QuestService.getInstance();
            var completed = new HashSet<>(QuestTestState.through("main.max-factory").completed());
            completed.addAll(QuestTestState.through("side.max-extraction").completed());
            quests.restore(new QuestService.ProgressSnapshot(completed, Map.of(), Set.of(), Set.of()));
            assertEquals(QuestService.Status.AVAILABLE, quests.getStatus(Quests.SIDE_STARGATE_SURVEY.id()));
            assertFalse(quests.hasUnlock("stargate.thermal"));

            var eye = maxHatch(Machines.EYE_OF_HARMONY);
            eye.getFluidTank().restore(Map.of(Fluids.HYDROGEN.id(), 60_000L, Fluids.HYDROGEN_PLASMA.id(), 30_000L));
            Items.IRON_ORE.restoreQuantity(0);
            run("Stargate Terrestrial Survey", eye);
            run("Stargate Dense Matter Survey", eye);
            run("Stargate Stellar Matter Survey", eye);
            assertEquals(100_000_000, Items.IRON_ORE.getQuantity());
            assertTrue(quests.hasUnlock("stargate.thermal"));

            var godforge = maxHatch(Machines.GODFORGE);
            var megaBlast = maxHatch(Machines.MEGA_BLAST_FURNACE);
            var plasmaForge = maxHatch(Machines.PLASMA_FORGE);
            var mixer = maxHatch(Machines.TRANSCENDENT_PLASMA_MIXER);
            godforge.getFluidTank().restore(Map.of());
            plasmaForge.getFluidTank().restore(Map.of());
            mixer.getFluidTank().restore(Map.of(Fluids.WATER.id(), 240_000L, Fluids.AIR.id(), 150_000L));
            godforge.restoreHeatingCoil(null);
            assertFalse(RecipeRegistry.get("Godforge Eternity Melting").getPlan(godforge, 1).craftable());
            HeatingCoilService.upgrade(godforge, HeatingCoil.TRITANIUM);
            run("Mega Blast Steelmaking", megaBlast);
            run("Godforge Eternity Melting", godforge);
            assertEquals(100_000L, godforge.getFluidTank().quantity(Fluids.MOLTEN_ETERNITY));
            run("Godforge Eternity Casting", godforge);
            run("Stellar Hydrogen Separation", mixer);
            run("Stellar Nitrogen Separation", mixer);
            PlayerActions.transferFluid(mixer, godforge, Fluids.HYDROGEN, 125_000);
            run("Godforge Hydrogen Ionization", godforge);
            PlayerActions.transferFluid(godforge, plasmaForge, Fluids.HYDROGEN_PLASMA, 80_000);
            run("Dimensionally Shifted Plasma Production", plasmaForge);
            PlayerActions.transferFluid(plasmaForge, mixer, Fluids.SHIFTED_PLASMA, 80_000);
            run("Stellar Plasma Stabilization", mixer);
            assertTrue(quests.hasUnlock("stargate.quantum"));

            var transformer = maxHatch(Machines.QUANTUM_FORCE_TRANSFORMER);
            transformer.getFluidTank().restore(Map.of());
            PlayerActions.transferFluid(mixer, transformer, Fluids.STABILIZED_PLASMA, 8_000);
            run("QFT Naquadah Line Bypass", transformer);
            run("QFT Silicon Line Bypass", transformer);
            var precise = maxHatch(Machines.PRECISE_ASSEMBLER);
            precise.getFluidTank().restore(Map.of(Fluids.WATER.id(), 60_000L));
            run("Godforge Bulk Copper Smelting", godforge);
            run("Precision Silicon Wafer Run", precise);
            run("Precision Copper Conductor Run", precise);
            run("Godforge Neutronium Plate Consolidation", godforge);
            var compressor = maxHatch(Machines.ADVANCED_IMPLOSION_COMPRESSOR);
            compressor.getFluidTank().restore(Map.of());
            PlayerActions.transferFluid(mixer, compressor, Fluids.STABILIZED_PLASMA, 4_000);
            run("Neutronium Lattice Compaction", compressor);
            assertTrue(quests.hasUnlock("stargate.power"));
            assertFalse(quests.hasUnlock("stargate.fabrication"));
            var slam = Machines.SLAM.getOwnedInstance(1);
            PlayerActions.transferFluid(mixer, transformer, Fluids.STABILIZED_PLASMA, 4_000);
            run(Items.BLACK_HOLE_OPENER.id(), transformer);
            run(Machines.BLACK_HOLE_COMPRESSOR.id(), slam);
            var blackHole = maxHatch(Machines.BLACK_HOLE_COMPRESSOR);
            PlayerActions.applyStandardAssembly(blackHole);
            var nanoForge = maxHatch(Machines.NANO_FORGE);
            blackHole.getFluidTank().restore(Map.of(Fluids.STABILIZED_PLASMA.id(), 75_000L));
            nanoForge.getFluidTank().restore(Map.of(Fluids.UU_MATTER.id(), 100_000L));
            for (Machine definition : List.of(Machines.STELLAR_ENERGY_BANK, Machines.STELLAR_PLASMA_DYNAMO)) {
                var construction = RecipeRegistry.get(definition.id());
                construction.itemInputs().forEach((item, count) -> item.restoreQuantity(Math.max(count, item.getQuantity())));
                run(construction.id(), slam);
            }
            var dynamo = maxHatch(Machines.STELLAR_PLASMA_DYNAMO);
            PlayerActions.applyStandardAssembly(dynamo);
            PlayerActions.transferFluid(mixer, dynamo, Fluids.STABILIZED_PLASMA, 20_000);
            Energy.setStored(0);
            Energy.tick();
            assertTrue(Energy.getStored() >= 2_000_000_000_000_000L);
            assertTrue(quests.hasUnlock("stargate.fabrication"));

            var originalStockCosts = Map.of(
                    Items.STARGATE_RING_SEGMENT,
                    Map.of(Items.ETERNITY_ALLOY_PLATE, 1_200_000_000, Items.TITANIUM_PLATE, 900_000_000,
                            Items.STEEL_PLATE, 900_000_000),
                    Items.STARGATE_CHEVRON_ARRAY,
                    Map.of(Items.NAQUADAH_ALLOY_PLATE, 1_100_000_000, Items.MHD_STAR_MATTER_PLATE, 1_000_000_000,
                            Items.COPPER_INGOT, 900_000_000),
                    Items.STARGATE_HORIZON_LENS,
                    Map.of(Items.SPACETIME_PLATE, 1_100_000_000, Items.TRANSCENDENT_METAL_PLATE, 1_000_000_000,
                            Items.INFINITY_PLATE, 900_000_000),
                    Items.STARGATE_WORMHOLE_CORE,
                    Map.of(Items.MAXIMUM_ALLOY_PLATE, 1_200_000_000, Items.HYPOGEN_PLATE, 1_000_000_000,
                            Items.COMPRESSED_NEUTRONIUM_LATTICE, 800_000_000),
                    Items.STARGATE_ADDRESS_MATRIX,
                    Map.of(Items.SiliconWafer, 1_000_000_000, Items.COPPER_FINE_WIRE, 1_000_000_000,
                            Items.MAGMATTER_PLATE, 1_000_000_000));
            var partNanites = Map.of(
                    Items.STARGATE_ADDRESS_MATRIX, Set.of(Items.SILICON_PHASE_CONTROL_NANITES, Items.COPPER_WINDING_NANITES),
                    Items.STARGATE_WORMHOLE_CORE, Set.of(Items.MAGMATTER_FIELD_NANITES));
            for (var nanites : partNanites.values()) {
                for (Item nanite : nanites) {
                    nanite.restoreQuantity(0);
                    run(nanite.id(), nanoForge);
                    assertEquals(8, nanite.getQuantity());
                }
            }
            var assembly = maxHatch(Machines.GENERAL_ADVANCED_ASSEMBLY_LINE);
            assembly.getFluidTank().restore(Map.of(Fluids.STABILIZED_PLASMA.id(), 100_000L));
            for (Item part : originalStockCosts.keySet()) {
                part.restoreQuantity(0);
                var recipe = RecipeRegistry.get(part.id());
                assertEquals(Math.multiplyExact(VF.MAX.getVoltage(), 800L), recipe.getRequiredEnergy());
                var nanites = partNanites.getOrDefault(part, Set.of());
                assertEquals(4 + nanites.size(), recipe.itemInputs().size());
                assertEquals(40, recipe.itemInputs().get(Items.FOUNDRY_STOCK));
                Items.FOUNDRY_STOCK.restoreQuantity(40);
                var stockCosts = originalStockCosts.get(part);
                stockCosts.forEach(Item::restoreQuantity);
                Set<Item> consumedStocks = new HashSet<>();
                for (var input : recipe.itemInputs().entrySet()) {
                    Item compressed = input.getKey();
                    if (compressed == Items.FOUNDRY_STOCK) continue;
                    if (nanites.contains(compressed)) {
                        assertEquals(4, input.getValue());
                        continue;
                    }
                    var compression = RecipeRegistry.get(compressed.id());
                    assertEquals(Map.of(compressed, 1), compression.itemOutputs());
                    var meltFluid = compressed == Items.SPACETIME_PLATE_SINGULARITY ? Fluids.MOLTEN_SPACETIME
                            : compressed == Items.COPPER_INGOT_SINGULARITY ? Fluids.MOLTEN_COPPER : null;
                    String meltId = meltFluid == Fluids.MOLTEN_SPACETIME ? "Melt SpaceTime Plate Lot" : "Melt Copper Ingot Lot";
                    var stockRecipe = meltFluid == null ? compression : RecipeRegistry.get(meltId);
                    var raw = stockRecipe.itemInputs().entrySet().stream()
                            .filter(entry -> stockCosts.containsKey(entry.getKey())).findFirst().orElseThrow();
                    assertEquals(100_000_000, raw.getValue());
                    assertTrue(consumedStocks.add(raw.getKey()));
                    assertEquals(stockCosts.get(raw.getKey()), raw.getValue() * input.getValue());
                    compressed.restoreQuantity(0);
                    assertSame(Machines.BLACK_HOLE_COMPRESSOR, compression.machine());
                    for (int lot = 0; lot < input.getValue(); lot++) {
                        if (meltFluid != null) {
                            run(meltId, godforge);
                            PlayerActions.transferFluid(godforge, blackHole, meltFluid, compression.fluidInputs().get(meltFluid));
                        }
                        run(compression.id(), maxHatch(compression.machine()));
                    }
                    assertEquals(0, raw.getKey().getQuantity());
                }
                assertEquals(stockCosts.keySet(), consumedStocks);
                if (part == Items.STARGATE_RING_SEGMENT) {
                    Items.TITANIUM_PLATE_SINGULARITY.subQuantity(1);
                    assertFalse(recipe.getPlan(assembly, 1).craftable());
                    Items.TITANIUM_PLATE_SINGULARITY.addQuantity(1);
                    saves.create("compressed-stock");
                    Items.ETERNITY_PLATE_SINGULARITY.restoreQuantity(0);
                    saves.load("compressed-stock");
                    assertEquals(12, Items.ETERNITY_PLATE_SINGULARITY.getQuantity());
                    assembly = maxHatch(Machines.GENERAL_ADVANCED_ASSEMBLY_LINE);
                    godforge = maxHatch(Machines.GODFORGE);
                    blackHole = maxHatch(Machines.BLACK_HOLE_COMPRESSOR);
                }
                long chargedEnergy = run(part.id(), assembly);
                assertEquals(Energy.getCapacity() - chargedEnergy, Energy.getStored());
                assertEquals(1, part.getQuantity());
                recipe.itemInputs().keySet().forEach(input ->
                        assertEquals(nanites.contains(input) ? 4 : 0, input.getQuantity()));
            }

            assertTrue(quests.hasUnlock("stargate.assembly"));
            var construction = RecipeRegistry.get(Machines.STARGATE.id());
            construction.itemInputs().forEach((item, amount) -> {
                if (!originalStockCosts.containsKey(item)) item.restoreQuantity(amount);
            });
            run(Machines.STARGATE.id(), assembly);
            var gate = Machines.STARGATE.getOwnedInstance(1);
            assertFalse(quests.hasUnlock("stargate.activation"));
            PlayerActions.applyStandardAssembly(gate);
            gate.getFluidTank().add(Fluids.STABILIZED_PLASMA, 100_000);
            var activation = RecipeRegistry.get("Establish the First Wormhole");
            activation.itemInputs().forEach(Item::restoreQuantity);
            Items.STARGATE_LINK_CRYSTAL.restoreQuantity(0);
            run(activation.id(), gate);
            assertEquals(1, Items.STARGATE_LINK_CRYSTAL.getQuantity());
            assertTrue(quests.hasUnlock("stargate.complete"));
            assertTrue(Achievements.visible().stream()
                    .anyMatch(achievement -> achievement.milestone() == Quests.SIDE_STARGATE_ACTIVATION && achievement.earned()));
        } finally {
            ProcessManager.getInstance().cancelAll();
            saves.load("original");
        }
    }

    private static Machine maxHatch(Machine definition) {
        return definition.getOwnedInstance(1).setEnergyHatchTier(VF.MAX);
    }

    private static long run(String id, Machine machine) {
        Energy.setStored(Energy.getCapacity());
        var recipe = RecipeRegistry.get(id);
        var plan = recipe.getPlan(machine, 1);
        assertTrue(plan.craftable(), () -> id + ": " + plan.reason());
        var process = recipe.startOnMachineExactly(machine, 1);
        ProcessManager.getInstance().tick(process.getDurationTicks());
        assertEquals(ProcessState.COMPLETED, process.getState(), id);
        return plan.totalEnergy();
    }
}
