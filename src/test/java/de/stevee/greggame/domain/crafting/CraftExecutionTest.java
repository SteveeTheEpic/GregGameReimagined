package de.stevee.greggame.domain.crafting;

import de.stevee.greggame.infrastructure.content.ContentBootstrap;

import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.item.Tool;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.machine.PassiveProcessing;
import de.stevee.greggame.domain.machine.structure.MachinePart;
import de.stevee.greggame.domain.machine.structure.StructureDefinition;
import de.stevee.greggame.domain.process.GameProcess;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.process.ProcessState;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.progression.Progression.Tier;
import de.stevee.greggame.presentation.terminal.ui.ModifierState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CraftExecutionTest {
    @BeforeEach
    void resetEnergy() {
        ContentBootstrap.initialize();
        ProcessManager.getInstance().cancelAll();
        ProcessManager.getInstance().clearHistory();
        Machines.GENERATORS.values().forEach(machine -> machine.setCount(0));
        Machines.ENERGY_STORAGE.values().forEach(machine -> machine.setCount(0));
        Energy.restoreGeneratorTicks(java.util.Map.of());
        Energy.setCapacity(10_000);
        Energy.setStored(1_000);
    }

    @Test
    void oneTickRepeatBatchesChainWithoutWaitingForTheIdleRetry() {
        var definition = new Machine(unique("Repeat press")).setCount(1);
        var machine = definition.getOwnedInstance(1);
        var input = new Item(unique("Repeat input"));
        var output = new Item(unique("Repeat output"));
        machine.getItemInputBuffer().restore(java.util.Map.of(input.id(), 3));
        var recipe = new Recipe(unique("Repeat recipe")).requireMachine(definition)
                .addItem(input.getAmount(1)).addOutput(output.getAmount(1)).setCraftDurationTicks(1);
        var processes = ProcessManager.getInstance();
        try {
            PassiveProcessing.configure(machine, recipe);
            for (int tick = 0; tick < 5 && processes.getActive().isEmpty(); tick++) PassiveProcessing.tick();
            assertEquals(1, processes.getActive().size());

            processes.tick(1);
            PassiveProcessing.tick();
            assertEquals(1, machine.getItemOutputBuffer().quantity(output));
            assertEquals(1, processes.getActive().size(), "The next batch should already be queued");

            PassiveProcessing.configure(machine, null);
            processes.tick(1);
            PassiveProcessing.tick();
            assertEquals(2, machine.getItemOutputBuffer().quantity(output));
            assertTrue(processes.getActive().isEmpty());
        } finally {
            PassiveProcessing.cancelRunningBatches();
            RecipeRegistry.unregister(recipe.id());
            definition.setCount(0);
        }
    }

    @Test
    void subTickOverclocksIncreaseParallelWhileRespectingPowerAndExactAmounts() {
        Machines.GENERATORS.get(Tier.HV).setCount(1);
        Machines.ENERGY_STORAGE.get(Tier.HV).setCount(1);
        Energy.setStored(1_000);
        var definition = new Machine(unique("Sub-tick press"), Energy.VF.HV.getVoltage())
                .setVoltageTier(Energy.VF.HV).setMaxParallel(2).setFluidCapacity(100).setCount(1);
        var machine = definition.getOwnedInstance(1);
        var input = new Item(unique("Sub-tick input"));
        var output = new Item(unique("Sub-tick output"));
        input.addQuantity(12);
        var recipe = Recipe.builder(unique("Sub-tick recipe")).machine(definition).voltage(Energy.VF.LV)
                .parallel(2).energy(1).duration(1).input(input.getAmount(1)).output(output.getAmount(1))
                .fluidInput(Fluids.WATER, 10).build();
        try {
            machine.getFluidTank().add(Fluids.WATER, 100);
            var base = recipe.getPlan(machine, 12);
            assertEquals(2, base.parallel());
            assertEquals(0, base.subTickParallelBonus());

            machine.setOverclockingEnabled(true);
            assertEquals(8, recipe.getFluidSupplyBatchLimit(machine, 12));
            assertEquals(4, recipe.getRepeatFluidSupplyBatchLimit(machine));
            var maximum = recipe.getPlan(machine, 12);
            assertEquals(8, maximum.parallel());
            assertEquals(1, maximum.durationTicks());
            assertEquals(6, maximum.subTickParallelBonus());
            assertEquals(2, maximum.overclockLevels());
            assertEquals(128, maximum.totalEnergy());

            var exact = recipe.getPlan(machine, 3);
            assertEquals(3, exact.parallel());
            assertEquals(12, exact.totalEnergy(), "A second overclock adds no throughput to this request");
            Energy.setStored(7);
            assertEquals(2, recipe.getPlan(machine, 12).parallel(), "Low stored EU falls back to the base batch");
            Energy.setStored(1_000);

            var batch = recipe.startOnMachineExactly(machine, 8);
            assertEquals(4, input.getAvailableQuantity());
            assertEquals(0, output.getQuantity());
            ProcessManager.getInstance().tick(1);
            assertEquals(ProcessState.COMPLETED, batch.getState());
            assertEquals(8, output.getQuantity());
            assertEquals(20, machine.getFluidTank().quantity(Fluids.WATER));
            assertEquals(872, Energy.getStored());

            machine.getItemInputBuffer().restore(java.util.Map.of(input.id(), 4));
            var repeated = recipe.startRepeatedBatch(machine);
            assertNotNull(repeated);
            assertEquals(2, repeated.getParallel(), "Repeat production is limited by the remaining fluid");
            ProcessManager.getInstance().tick(1);
            assertEquals(8, output.getQuantity());
            assertEquals(2, machine.getItemOutputBuffer().quantity(output));

            machine.setMaxParallel(3);
            input.addQuantity(4);
            var fractional = Recipe.builder(unique("Fractional recipe")).machine(definition).voltage(Energy.VF.LV)
                    .energy(1).duration(3).input(input.getAmount(1)).output(output.getAmount(1)).build();
            var fractionalPlan = fractional.getPlan(machine);
            assertEquals(1, fractionalPlan.durationTicks());
            assertEquals(4, fractionalPlan.parallel(), "Three lanes at 0.75 ticks allow four, rather than six, crafts");
            assertEquals(1, fractionalPlan.subTickParallelBonus());
        } finally {
            ProcessManager.getInstance().cancelAll();
            definition.setCount(0);
        }
    }

    @Test
    void recipeDurationValuesAreTicksAtTwentyTicksPerSecond() {
        Item input = new Item(unique("Tick Input"));
        input.addQuantity(1);
        Item output = new Item(unique("Tick Output"));
        Recipe recipe = Recipe.builder(unique("Tick Recipe"))
                .input(input.getAmount(1)).output(output.getAmount(1))
                .machine(Machines.CRAFTING_TABLE).energy(0).duration(150).build();

        GameProcess process = recipe.start(1);

        assertEquals(150, recipe.durationTicks());
        assertEquals(150, process.getDurationTicks());
        assertEquals(7.5, process.getDurationTicks() / (double) GameProcess.TICKS_PER_SECOND);
        ProcessManager.getInstance().tick(149);
        assertEquals(ProcessState.RUNNING, process.getState());
        assertEquals(149, process.getElapsedTicks());
        ProcessManager.getInstance().tick(1);
        assertEquals(ProcessState.COMPLETED, process.getState());
        assertEquals(1, output.getQuantity());
    }

    @Test
    void targetedBatchPausesAndResumesOnItsOwnMachine() {
        Item input = new Item(unique("Batch input"));
        Item output = new Item(unique("Batch output"));
        input.addQuantity(4);
        Machine definition = new Machine(unique("Batch press"), 8).setMaxParallel(3).setCount(2);
        Machine first = definition.getOwnedInstances().getFirst();
        Machine second = definition.getOwnedInstances().getLast();
        Recipe recipe = Recipe.builder(unique("Pressing")).machine(definition)
                .input(input.getAmount(1)).output(output.getAmount(1)).parallel(3).duration(10).energy(0).build();
        recipe.setSelectedMachine(first);
        assertThrows(IllegalStateException.class, () -> recipe.startOnMachineExactly(second, 4));
        assertEquals(4, input.getAvailableQuantity(), "An oversized custom request must reserve nothing");
        GameProcess batch = recipe.startOnMachine(second, CraftMultiplier.MAXIMUM);
        assertSame(second, batch.getMachine());
        assertEquals(3, batch.getParallel());
        second.setProductionPaused(true);
        assertThrows(IllegalStateException.class, () -> recipe.startOnMachine(second, 1));
        assertEquals(1, input.getAvailableQuantity());
        assertSame(first, recipe.startOnMachineExactly(first, 1).getMachine());
        ProcessManager.getInstance().tick(10);
        assertEquals(ProcessState.STALLED, batch.getState());
        assertEquals(0, batch.getElapsedTicks());
        assertEquals(1, output.getQuantity());
        second.setProductionPaused(false);
        ProcessManager.getInstance().tick(10);
        assertEquals(ProcessState.COMPLETED, batch.getState());
        assertEquals(4, output.getQuantity());
    }

    @Test
    void outputCapacityFailureDoesNotConsumeInputsOrEnergy() {
        Item input = new Item(unique("Input"));
        input.addQuantity(4);
        Item output = new Item(unique("Output")).setCapacity(1);
        output.addQuantity(1);
        Machine machine = new Machine(unique("Machine"), 8).setCount(1).getOwnedInstances().getFirst();
        Recipe craft = new Recipe(unique("Recipe")).addItem(input.getAmount(1)).addOutput(output.getAmount(1))
                .requireMachine(machine).setRequiredEnergy(50).setCraftDurationTicks(100);

        Recipe.Plan plan = craft.getPlan(machine);
        assertFalse(plan.craftable());
        assertTrue(plan.reason().contains("output capacity"));

        int energyBefore = (int) Energy.getStored();
        craft.craft();
        assertEquals(4, input.quantity);
        assertEquals(1, output.quantity);
        assertEquals(energyBefore, Energy.getStored());
    }

    @Test
    void voltageAndEnergyRequirementsAreCheckedBeforeReservingAnything() {
        Item input = new Item(unique("Input"));
        input.addQuantity(2);
        Item output = new Item(unique("Output"));
        Machine machineDefinition = new Machine(unique("Machine"), 8);
        machineDefinition.setCount(1);
        Machine machine = machineDefinition.getOwnedInstances().getFirst();
        Recipe craft = new Recipe(unique("Recipe")).addItem(input.getAmount(1)).addOutput(output.getAmount(1))
                .requireMachine(machine).setRequiredVoltage(Energy.VF.LV).setRequiredEnergy(5_000)
                .setCraftDurationTicks(100);

        Recipe.Plan voltagePlan = craft.getPlan(machine);
        assertFalse(voltagePlan.craftable());
        assertTrue(voltagePlan.reason().contains("Requires LV"));

        machine.setVoltageTier(Energy.VF.LV);
        Machines.GENERATORS.get(Progression.Tier.LV).setCount(1);
        Machines.ENERGY_STORAGE.get(Progression.Tier.LV).setCount(1);
        Energy.setStored(10);
        Recipe.Plan energyPlan = craft.getPlan(machine);
        assertFalse(energyPlan.craftable());
        assertTrue(energyPlan.reason().contains("Insufficient Energy"));

        craft.craft();
        assertEquals(2, input.quantity);
        assertEquals(0, output.quantity);
        assertEquals(10, Energy.getStored());
        Machines.GENERATORS.get(Progression.Tier.LV).setCount(0);
        Machines.ENERGY_STORAGE.get(Progression.Tier.LV).setCount(0);
    }

    @Test
    void parallelCraftReservesThenDeliversExactlyOnce() {
        Item input = new Item(unique("Input"));
        input.addQuantity(7);
        Item output = new Item(unique("Output")).setCapacity(2);
        Machine machineDefinition = new Machine(unique("Machine"), 32).setMaxParallel(4);
        machineDefinition.setCount(1);
        Machine machine = machineDefinition.getOwnedInstances().getFirst();
        Recipe craft = new Recipe(unique("Recipe")).addItem(input.getAmount(2)).addOutput(output.getAmount(1))
                .requireMachine(machine).setMaximumParallel(3).setRequiredEnergy(20).setCraftDurationTicks(2);

        Recipe.Plan plan = craft.getPlan(machine);
        assertTrue(plan.craftable(), plan.reason());
        assertEquals(2, plan.parallel());
        assertEquals(40, plan.totalEnergy());

        craft.craft();
        GameProcess process = activeProcess(craft);
        assertEquals(7, input.quantity);
        assertEquals(3, input.getAvailableQuantity());
        assertEquals(0, output.quantity);
        assertEquals(1_000, Energy.getStored(), "Energy is drawn as the process advances, not reserved up front");

        ProcessManager.getInstance().tick(1);
        assertEquals(ProcessState.RUNNING, process.getState());
        assertEquals(1, process.getElapsedTicks());
        assertEquals(980, Energy.getStored());
        ProcessManager.getInstance().tick(1);
        assertEquals(ProcessState.COMPLETED, process.getState());
        assertEquals(960, Energy.getStored());
        assertEquals(3, input.quantity);
        assertEquals(2, output.quantity);
        ProcessManager.getInstance().tick(1_000);
        assertEquals(2, output.quantity);
        assertFalse(ProcessManager.getInstance().getActive().contains(process));
    }

    @Test
    void multiplierCraftRejectsRequestedParallelismBeyondCurrentResourceLimits() {
        Item input = new Item(unique("Multiplier Input"));
        input.addQuantity(50);
        Item output = new Item(unique("Multiplier Output"));
        Machine machineDefinition = new Machine(unique("Multiplier Machine"), 32).setMaxParallel(30);
        machineDefinition.setCount(1);
        Machine machine = machineDefinition.getOwnedInstances().getFirst();
        Recipe craft = new Recipe(unique("Multiplier Recipe")).addItem(input.getAmount(1)).addOutput(output.getAmount(2))
                .requireMachine(machine).setMaximumParallel(30).setCraftDurationTicks(50);

        GameProcess eightCrafts = craft.startWithMultiplier(8);
        assertNotNull(eightCrafts);
        assertEquals(8, eightCrafts.getParallel());
        assertEquals(8, eightCrafts.getInputs().get(input));
        assertEquals(16, eightCrafts.getOutputs().get(output));
        ProcessManager.getInstance().tick(50);
        assertEquals(42, input.getQuantity());
        assertEquals(16, output.getQuantity());

        input.restoreQuantity(3);
        Recipe.Plan resourceLimited = craft.getPlan(25);
        assertTrue(resourceLimited.craftable());
        assertEquals(3, resourceLimited.parallel());
        assertNotNull(resourceLimited.limitingCondition());
        assertNull(craft.startWithMultiplier(25), "An infeasible request must not schedule a smaller craft");
        assertEquals(3, input.getQuantity(), "A rejected request leaves inputs untouched");
        assertEquals(16, output.getQuantity(), "A rejected request produces no outputs");
    }

    @Test
    void multiplierCraftRejectsUnsupportedCountsAndDoesNotPartiallyReserveMissingResources() {
        Item input = new Item(unique("Multiplier Input"));
        Item output = new Item(unique("Multiplier Output"));
        Machine machineDefinition = new Machine(unique("Multiplier Machine"), 32).setMaxParallel(30);
        machineDefinition.setCount(1);
        Machine machine = machineDefinition.getOwnedInstances().getFirst();
        Recipe craft = new Recipe(unique("Multiplier Recipe")).addItem(input.getAmount(1)).addOutput(output.getAmount(1))
                .requireMachine(machine).setCraftDurationTicks(50);

        assertThrows(IllegalArgumentException.class, () -> craft.startWithMultiplier(0));
        assertThrows(IllegalArgumentException.class,
                () -> craft.startWithMultiplier(-1));
        assertNull(craft.startWithMultiplier(Long.MAX_VALUE));
        assertNull(craft.startWithMultiplier(8));
        assertEquals(0, input.getQuantity());
        assertEquals(0, output.getQuantity());
        assertTrue(ProcessManager.getInstance().getActive().isEmpty());
    }

    @Test
    void combinedCtrlAndAltMultiplierSchedulesTwoHundredValidatedOperations() {
        Item input = new Item(unique("Combined Modifier Input"));
        input.addQuantity(200);
        Item output = new Item(unique("Combined Modifier Output"));
        Machine machineDefinition = new Machine(unique("Combined Modifier Machine"), 32).setMaxParallel(200);
        machineDefinition.setCount(1);
        Machine machine = machineDefinition.getOwnedInstances().getFirst();
        Recipe craft = new Recipe(unique("Combined Modifier Recipe"))
                .addItem(input.getAmount(1)).addOutput(output.getAmount(1)).requireMachine(machine)
                .setMaximumParallel(200).setCraftDurationTicks(50);

        ModifierState modifiers = new ModifierState();
        modifiers.observe(new com.googlecode.lanterna.input.KeyStroke('x', true, true, false));
        assertEquals(200, modifiers.quantityMultiplier());
        assertEquals(800, modifiers.quantityMultiplier(4));
        GameProcess process = craft.startWithMultiplier(modifiers.quantityMultiplier());
        assertNotNull(process);
        assertEquals(200, process.getParallel());
        assertEquals(200, process.getInputs().get(input));
        assertEquals(200, process.getOutputs().get(output));
        ProcessManager.getInstance().tick(50);
        assertEquals(0, input.getQuantity());
        assertEquals(200, output.getQuantity());
    }

    @Test
    void cancellationRefundsEnergyAndReleasesReservedResources() {
        Item input = new Item(unique("Input"));
        input.addQuantity(3);
        Item output = new Item(unique("Output"));
        Machine machine = new Machine(unique("Machine"), 8).setCount(1).getOwnedInstances().getFirst();
        Recipe craft = new Recipe(unique("Recipe")).addItem(input.getAmount(2)).addOutput(output.getAmount(1))
                .requireMachine(machine).setRequiredEnergy(25).setCraftDurationTicks(20);

        long energyBefore = Energy.getStored();
        craft.craft();
        GameProcess process = activeProcess(craft);
        assertEquals(energyBefore, Energy.getStored());
        ProcessManager.getInstance().tick(1);
        assertEquals(energyBefore - 1, Energy.getStored());
        assertTrue(ProcessManager.getInstance().cancel(process));

        assertEquals(energyBefore, Energy.getStored());
        assertEquals(3, input.getAvailableQuantity());
        assertEquals(0, output.quantity);
        assertEquals(ProcessState.CANCELLED, process.getState());
    }

    @Test
    void processStallsWithoutProgressWhenStoredEnergyRunsOutAndResumesAfterRecharge() {
        Item input = new Item(unique("Input"));
        input.addQuantity(2);
        Item output = new Item(unique("Output"));
        Machine machine = new Machine(unique("Machine"), 8).setCount(1).getOwnedInstances().getFirst();
        Recipe craft = new Recipe(unique("Powered Recipe")).addItem(input.getAmount(1)).addOutput(output.getAmount(1))
                .requireMachine(machine).setRequiredEnergy(100).setCraftDurationTicks(1_000);

        GameProcess process = craft.start(1);
        assertNotNull(process);
        assertEquals(1_000, Energy.getStored(), "Starting reserves ingredients but does not draw energy");
        ProcessManager.getInstance().tick(10);
        assertEquals(10, process.getElapsedTicks());
        assertEquals(999, Energy.getStored());

        Energy.setStored(0);
        ProcessManager.getInstance().tick(10);
        assertEquals(ProcessState.STALLED, process.getState());
        assertEquals(10, process.getElapsedTicks());
        assertEquals(0, Energy.getStored());

        Energy.setStored(5);
        ProcessManager.getInstance().tick(10);
        assertEquals(ProcessState.RUNNING, process.getState());
        assertEquals(20, process.getElapsedTicks());
        assertEquals(4, Energy.getStored());
        assertTrue(ProcessManager.getInstance().cancel(process));
        assertEquals(6, Energy.getStored(), "Cancellation refunds only energy actually consumed");
        assertEquals(2, input.getQuantity());
        assertEquals(0, output.getQuantity());
    }

    @Test
    void invalidMultiblockStallsAndResumesWithoutLosingReservation() {
        StructureDefinition definition = StructureDefinition.builder(unique("Structure"))
                .requires(MachinePart.CASING, 1)
                .tierRange(0, 3)
                .build();
        Machine machineDefinition = new Machine(unique("Machine"), 8).defineMultiblock(definition, 0);
        machineDefinition.setCount(1);
        Machine machine = machineDefinition.getOwnedInstances().getFirst();
        machine.setPartCount(MachinePart.CASING, 1);
        Item input = new Item(unique("Input"));
        input.addQuantity(1);
        Item output = new Item(unique("Output"));
        Recipe craft = new Recipe(unique("Recipe")).addItem(input.getAmount(1)).addOutput(output.getAmount(1))
                .requireMachine(machine).setCraftDurationTicks(100);

        craft.craft();
        GameProcess process = activeProcess(craft);
        machine.setPartCount(MachinePart.CASING, 0);
        ProcessManager.getInstance().tick(100);
        assertEquals(ProcessState.STALLED, process.getState());
        assertEquals(0, process.getElapsedTicks());
        assertEquals(0, input.getAvailableQuantity());
        assertEquals(1, input.quantity);

        machine.setPartCount(MachinePart.CASING, 1);
        ProcessManager.getInstance().tick(100);
        assertEquals(ProcessState.COMPLETED, process.getState());
        assertEquals(0, input.quantity);
        assertEquals(1, output.quantity);
    }

    @Test
    void toolUpgradeChangesTierOnlyAfterCompletionAndRejectsDowngradesWithoutConsumingResources() {
        Tool tool = new Tool(unique("Tool"), Progression.Tier.ULV);
        Tool upgradedTool = new Tool(unique("Upgraded Tool"), Progression.Tier.LV);
        upgradedTool.restoreQuantity(0);
        Item material = new Item(unique("Upgrade Material"));
        material.addQuantity(2);
        Machine machine = new Machine(unique("Tool Bench"), 8).setCount(1).getOwnedInstances().getFirst();
        Recipe upgrade = new Recipe(unique("Tool Upgrade"))
                .addItem(tool.getAmount(1)).addItem(material.getAmount(1)).addOutput(upgradedTool.getAmount(1))
                .requireMachine(machine).requireTool(tool, Progression.Tier.ULV)
                .setToolOutputTier(upgradedTool, Progression.Tier.LV).setCraftDurationTicks(100);

        assertEquals(Recipe.AvailabilityStatus.READY, upgrade.getPlan(machine).availabilityStatus());
        upgrade.craft();
        assertEquals(Progression.Tier.ULV, tool.getProgressionTier(),
                "The source tool remains untouched until the process completes");
        assertEquals(0, upgradedTool.getQuantity());
        ProcessManager.getInstance().tick(100);
        assertEquals(0, tool.getQuantity());
        assertEquals(1, upgradedTool.getQuantity());
        assertEquals(Progression.Tier.LV, upgradedTool.getProgressionTier());
        assertEquals(1, material.getQuantity());

        Recipe downgrade = new Recipe(unique("Tool Downgrade"))
                .addItem(upgradedTool.getAmount(1)).addItem(material.getAmount(1)).addOutput(tool.getAmount(1))
                .requireMachine(machine).setToolOutputTier(tool, Progression.Tier.ULV);
        long energyBefore = Energy.getStored();
        assertEquals(Recipe.AvailabilityStatus.TOOL_TIER,
                downgrade.getPlan(machine).availabilityStatus());
        downgrade.craft();
        assertEquals(Progression.Tier.LV, upgradedTool.getProgressionTier());
        assertEquals(0, tool.getQuantity());
        assertEquals(1, upgradedTool.getQuantity());
        assertEquals(1, material.getQuantity());
        assertEquals(energyBefore, Energy.getStored());
        assertTrue(ProcessManager.getInstance().getActive().isEmpty());
    }

    @Test
    void woodenOmnitoolCreatesAUsableLvToolAndMissingInputsDoNotConsumeOrBlockProgression() {
        ContentBootstrap.initialize();
        Map<String, Integer> original = Items.Items_List.stream()
                .collect(java.util.stream.Collectors.toMap(item -> item.name, Item::getQuantity));
        try {
            Items.Items_List.stream().filter(item -> item instanceof Tool)
                    .forEach(item -> item.restoreQuantity(0));
            Items.Omnitool.restoreQuantity(1);
            Items.Planks.restoreQuantity(5);
            Items.omnitool(Progression.Tier.LV).restoreQuantity(0);

            Recipe woodenTool = RecipeRegistry.byId().get("Omnitool Wooden");
            assertEquals(Progression.Tier.LV, woodenTool.getToolOutputTiers().get(Items.omnitool(Progression.Tier.LV)));
            assertTrue(woodenTool.getPlan().craftable(), woodenTool.getPlan().reason());
            woodenTool.craft();
            ProcessManager.getInstance().tick(150);

            assertEquals(0, Items.Planks.getQuantity());
            assertEquals(1, Items.omnitool(Progression.Tier.LV).getQuantity());
            assertSame(Progression.Tier.LV, Items.highestOmnitoolTier());
            assertTrue(Items.highestOmnitoolTier().ordinal() >= Items.Cobblestone.requiredTier,
                    "The crafted starter tool can now farm the material needed for early progression");

            Items.Planks.restoreQuantity(0);
            assertNull(woodenTool.start(1));
            assertEquals(0, Items.Planks.getQuantity());

            Item input = new Item(unique("Invalid tool input"));
            input.addQuantity(1);
            Tool invalidOutput = new Tool(unique("Unconfigured tool"), Progression.Tier.MV);
            Recipe invalidToolRecipe = new Recipe(unique("Invalid tool output"))
                    .addItem(input.getAmount(1)).addOutput(invalidOutput.getAmount(1))
                    .requireMachine(Machines.CRAFTING_TABLE).setRequiredEnergy(1);
            try {
                assertFalse(invalidToolRecipe.getPlan().craftable());
                assertNull(invalidToolRecipe.start(1));
                assertEquals(1, input.getQuantity(),
                        "An invalid tool result fails before reserving or consuming materials");
            } finally {
                RecipeRegistry.unregister(invalidToolRecipe.getId());
            }
            assertTrue(Progression.getInstance().isUnlocked(Progression.Tier.ULV));
        } finally {
            Items.Items_List.forEach(item -> item.restoreQuantity(original.getOrDefault(item.name, 0)));
            ProcessManager.getInstance().cancelAll();
            ProcessManager.getInstance().clearHistory();
        }
    }

    @Test
    void independentLowerTierToolCreationIsNotBlockedByHigherTierTools() {
        Tool existingHigherTierTool = Items.omnitool(Progression.Tier.HV);
        Tool newLowerTierTool = Items.omnitool(Progression.Tier.ULV);
        int previousHigherQuantity = existingHigherTierTool.getQuantity();
        int previousLowerQuantity = newLowerTierTool.getQuantity();
        Item material = new Item(unique("Tool Material"));
        material.addQuantity(1);
        Machine machine = new Machine(unique("Basic Bench"), 8).setCount(1).getOwnedInstances().getFirst();
        Recipe craft = new Recipe(unique("Independent Tool Recipe"))
                .addItem(material.getAmount(1)).addOutput(newLowerTierTool.getAmount(1))
                .requireMachine(machine).setToolOutputTier(newLowerTierTool, Progression.Tier.ULV)
                .setCraftDurationTicks(100);
        try {
            existingHigherTierTool.restoreQuantity(1);
            newLowerTierTool.restoreQuantity(0);
            assertEquals(Recipe.AvailabilityStatus.READY, craft.getPlan(machine).availabilityStatus());
            craft.craft();
            ProcessManager.getInstance().tick(100);

            assertEquals(1, existingHigherTierTool.getQuantity());
            assertEquals(Progression.Tier.HV, existingHigherTierTool.getProgressionTier());
            assertEquals(1, newLowerTierTool.getQuantity());
        } finally {
            existingHigherTierTool.restoreQuantity(previousHigherQuantity);
            newLowerTierTool.restoreQuantity(previousLowerQuantity);
        }
    }

    @Test
    void missingResourcesHaveTheSameAvailabilityStatusUsedByExecution() {
        Item input = new Item(unique("Missing Input"));
        Item output = new Item(unique("Output"));
        Machine machine = new Machine(unique("Bench"), 8).setCount(1).getOwnedInstances().getFirst();
        Recipe craft = new Recipe(unique("Missing Resource Recipe"))
                .addItem(input.getAmount(1)).addOutput(output.getAmount(1)).requireMachine(machine);

        Recipe.Plan plan = craft.getPlan(machine);
        assertFalse(plan.craftable());
        assertEquals(Recipe.AvailabilityStatus.RESOURCES, plan.availabilityStatus());
        assertTrue(plan.reason().contains(input.name));
    }

    private static GameProcess activeProcess(Recipe craft) {
        List<GameProcess> active = ProcessManager.getInstance().getActive();
        return active.stream()
                .filter(process -> process.getRecipeName().equals(craft.getId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Recipe did not create an active process"));
    }

    private static String unique(String prefix) {
        return prefix + " " + UUID.randomUUID();
    }
}
