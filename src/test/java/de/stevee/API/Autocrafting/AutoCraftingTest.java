package de.stevee.API.Autocrafting;



import de.stevee.API.services.AutoCraftingService;
import de.stevee.API.Progression.Progression;
import de.stevee.API.Craft.RecipeRegistry;

import de.stevee.API.Registry.ContentBootstrap;
import de.stevee.API.Craft.Recipe;
import de.stevee.API.Energy.Energy;
import de.stevee.API.Items.Items;
import de.stevee.API.Items.Item;
import de.stevee.API.Machine.Machine;
import de.stevee.API.Machine.Machines;
import de.stevee.API.Process.ProcessManager;
import de.stevee.API.Progression.Progression.Tier;
import de.stevee.API.services.QuestService;
import de.stevee.API.Quest.QuestTestState;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AutoCraftingTest {
    @Test
    void registeredTitaniumMatrixRecipeActuallyUnlocksPatternConfiguration() {
        AutoCraftingService service = AutoCraftingService.getInstance();
        Recipe recipe = RecipeRegistry.byId().get("Titanium Pattern Matrix");
        assertNotNull(recipe);
        Item titaniumPlate = Items.find("Titanium Plate");
        assertNotNull(titaniumPlate);
        assertEquals(2, recipe.getIngredients().get(titaniumPlate));
        assertEquals(1, recipe.getIngredients().get(Items.AdvancedComponent));
        assertTrue(recipe.getProducts().containsKey(Items.TitaniumPatternMatrix));

        Map<Machine, Integer> originalCounts = machineCounts();
        Machine industrialAssemblerDefinition = Machines.INDUSTRIAL_ASSEMBLER;
        Machine industrialAssembler = industrialAssemblerDefinition;
        String originalCasing = industrialAssemblerDefinition.getAssembly().getCasingName();
        int originalCasingCount = industrialAssemblerDefinition.getAssembly().getCasingCount();
        Map<de.stevee.API.Machine.Structure.MachinePart, Integer> originalParts =
                industrialAssemblerDefinition.getAssembly().getParts();
        var originalHatchTier = industrialAssemblerDefinition.getEnergyHatchTier();
        int originalMatrix = Items.TitaniumPatternMatrix.getQuantity();
        int originalTitanium = titaniumPlate.getQuantity();
        int originalAdvanced = Items.AdvancedComponent.getQuantity();
        long originalBaseCapacity = Energy.getBaseCapacity();
        long originalStored = Energy.getStored();
        Map<String, Integer> originalTicks = Energy.snapshotGeneratorTicks();
        var originalQuestState = QuestService.getInstance().snapshot();
        try {
            ProcessManager.getInstance().cancelAll();
            QuestService.getInstance().restore(QuestTestState.through("main.mv-infrastructure"));
            Machines.machines.stream().filter(machine ->
                    machine.getVoltageTier().ordinal() >= Progression.Tier.EV.getVoltage().ordinal())
                    .forEach(machine -> machine.setCount(0));
            Machines.CIRCUIT_ASSEMBLER.setCount(1);
            industrialAssemblerDefinition.setCount(1);
            industrialAssembler = industrialAssemblerDefinition.getOwnedInstances().getFirst();
            industrialAssembler.setCasing("Stainless Steel Casing", 4);
            industrialAssembler.setPartCount(de.stevee.API.Machine.Structure.MachinePart.ENERGY_INPUT, 1);
            industrialAssembler.setPartCount(de.stevee.API.Machine.Structure.MachinePart.ITEM_INPUT, 1);
            industrialAssembler.setPartCount(de.stevee.API.Machine.Structure.MachinePart.ITEM_OUTPUT, 1);
            industrialAssembler.setEnergyHatchTier(de.stevee.API.Energy.Energy.VF.MV);
            Machines.GENERATORS.get(Progression.Tier.MV).setCount(1);
            Machines.ENERGY_STORAGE.get(Progression.Tier.MV).setCount(1);
            Items.TitaniumPatternMatrix.restoreQuantity(0);
            titaniumPlate.restoreQuantity(2);
            Items.AdvancedComponent.restoreQuantity(1);
            Energy.setStored(10_000);
            assertFalse(service.isUnlocked());

            var process = recipe.start(1);
            assertNotNull(process);
            ProcessManager.getInstance().tick(1_200);
            assertEquals(1, Items.TitaniumPatternMatrix.getQuantity());
            assertTrue(service.isUnlocked());
        } finally {
            ProcessManager.getInstance().cancelAll();
            ProcessManager.getInstance().clearHistory();
            industrialAssembler.setCasing(null, 0);
            for (var part : de.stevee.API.Machine.Structure.MachinePart.values()) {
                industrialAssembler.setPartCount(part, 0);
            }
            if (originalCasing != null) {
                industrialAssembler.setCasing(originalCasing, originalCasingCount);
            }
            originalParts.forEach(industrialAssembler::setPartCount);
            industrialAssembler.setEnergyHatchTier(originalHatchTier);
            originalCounts.forEach(Machine::setCount);
            titaniumPlate.restoreQuantity(originalTitanium);
            Items.AdvancedComponent.restoreQuantity(originalAdvanced);
            Items.TitaniumPatternMatrix.restoreQuantity(originalMatrix);
            Energy.setCapacity(originalBaseCapacity);
            Energy.setStored(originalStored);
            Energy.restoreGeneratorTicks(originalTicks);
            QuestService.getInstance().restore(originalQuestState);
        }
    }

    @Test
    void titaniumPatternMatrixUnlocksPatternsWithoutAnEvMachine() {
        AutoCraftingService service = AutoCraftingService.getInstance();
        Map<Machine, Integer> originalCounts = machineCounts();
        int originalPatterns = Items.BlankPattern.getQuantity();
        int originalMatrix = Items.TitaniumPatternMatrix.getQuantity();
        List<AutoCraftingService.PatternSnapshot> originalPatternState = service.snapshotPatterns();
        List<AutoCraftingService.RequestSnapshot> originalRequests = service.snapshotRequests();
        var originalQuestState = QuestService.getInstance().snapshot();
        try {
            QuestService.getInstance().restore(QuestTestState.through("main.mv-infrastructure"));
            Machines.machines.stream()
                    .filter(machine -> machine.getVoltageTier().ordinal() >= Progression.Tier.EV.getVoltage().ordinal())
                    .forEach(machine -> machine.setCount(0));
            Items.BlankPattern.restoreQuantity(1);
            Items.TitaniumPatternMatrix.restoreQuantity(0);
            assertFalse(service.isUnlocked());
            assertThrows(IllegalStateException.class, () -> service.createPattern("bypass"));
            assertEquals(1, Items.BlankPattern.getQuantity());

            Items.TitaniumPatternMatrix.restoreQuantity(1);
            assertFalse(service.isUnlocked(), "Possessing the matrix does not substitute for its quest");
            assertThrows(IllegalStateException.class, () -> service.createPattern("not yet"));
            QuestService.getInstance().recordItemProduced(Items.TitaniumPatternMatrix.name, 1);
            assertTrue(service.isUnlocked());
            assertNotNull(service.createPattern("Titanium unlocked"));
            assertEquals(0, Items.BlankPattern.getQuantity());
        } finally {
            service.restore(originalPatternState, originalRequests);
            originalCounts.forEach(Machine::setCount);
            Items.BlankPattern.restoreQuantity(originalPatterns);
            Items.TitaniumPatternMatrix.restoreQuantity(originalMatrix);
            QuestService.getInstance().restore(originalQuestState);
        }
    }

    @Test
    void patternsKeepIndependentNamesAndDependencyAwareChains() {
        AutoCraftingService service = AutoCraftingService.getInstance();
        Map<Machine, Integer> originalCounts = machineCounts();
        int originalBlanks = Items.BlankPattern.getQuantity();
        int originalMatrix = Items.TitaniumPatternMatrix.getQuantity();
        List<AutoCraftingService.PatternSnapshot> originalPatterns = service.snapshotPatterns();
        List<AutoCraftingService.RequestSnapshot> originalRequests = service.snapshotRequests();
        var originalQuestState = QuestService.getInstance().snapshot();
        try {
            service.restore(List.of(), List.of());
            Items.TitaniumPatternMatrix.restoreQuantity(1);
            QuestService.getInstance().restore(QuestTestState.withMatrixUnlocked());
            Items.BlankPattern.restoreQuantity(2);
            CraftingPattern first = service.createPattern("Plank line");
            service.configure(first.getId(), "Wood to sticks", RecipeRegistry.byId().get("Sticks"), 4);
            CraftingPattern second = service.createPattern("Second line");
            service.configure(second.getId(), "Plank line alternate", RecipeRegistry.byId().get("Planks"), 1);

            RecipeChainPlanner.Plan firstPlan = new RecipeChainPlanner().validate(first);
            assertEquals(List.of("Planks", "Sticks"),
                    firstPlan.steps().stream().map(RecipeChainPlanner.Step::recipeId).toList());
            assertEquals(Map.of("Wood", 1L), firstPlan.baseMaterials());
            var longPlan = new RecipeChainPlanner().plan(Items.Stick.name, 9_000_000_000L, "Sticks");
            assertTrue(longPlan.steps().stream().anyMatch(step -> step.craftCount() > Integer.MAX_VALUE));
            var longRequest = service.request(first.getId(), 9_000_000_000L);
            assertEquals(9_000_000_000L, longRequest.getRequestedQuantity());
            assertTrue(longRequest.getSteps().stream()
                    .anyMatch(step -> step.craftCount() > Integer.MAX_VALUE));

            List<String> savedChain = first.getRecipeIds();
            service.rename(first.getId(), "Steel production");
            assertEquals(savedChain, first.getRecipeIds());
            assertEquals("Plank line alternate", second.getCustomName());
            assertNotEquals(first.getId(), second.getId());
        } finally {
            ProcessManager.getInstance().cancelAll();
            ProcessManager.getInstance().clearHistory();
            service.restore(originalPatterns, originalRequests);
            originalCounts.forEach(Machine::setCount);
            Items.BlankPattern.restoreQuantity(originalBlanks);
            Items.TitaniumPatternMatrix.restoreQuantity(originalMatrix);
            QuestService.getInstance().restore(originalQuestState);
        }
    }

    @Test
    void productionUsesRegisteredCraftProcessesAndDoesNotDoubleSpendConcurrentInputs() {
        AutoCraftingService service = AutoCraftingService.getInstance();
        Map<Machine, Integer> originalCounts = machineCounts();
        List<AutoCraftingService.PatternSnapshot> originalPatterns = service.snapshotPatterns();
        List<AutoCraftingService.RequestSnapshot> originalRequests = service.snapshotRequests();
        int originalBlanks = Items.BlankPattern.getQuantity();
        int originalMatrix = Items.TitaniumPatternMatrix.getQuantity();
        int originalWood = Items.Wood.getQuantity();
        int originalPlanks = Items.Planks.getQuantity();
        int originalSticks = Items.Stick.getQuantity();
        long originalEnergy = Energy.getStored();
        var originalQuestState = QuestService.getInstance().snapshot();
        try {
            ProcessManager.getInstance().cancelAll();
            ProcessManager.getInstance().clearHistory();
            service.restore(List.of(), List.of());
            Items.TitaniumPatternMatrix.restoreQuantity(1);
            QuestService.getInstance().restore(QuestTestState.withMatrixUnlocked());
            Items.BlankPattern.restoreQuantity(1);
            CraftingPattern pattern = service.createPattern("Planks");
            service.configure(pattern.getId(), "Wood to sticks", RecipeRegistry.byId().get("Sticks"), 4);

            Items.Wood.restoreQuantity(1);
            Items.Planks.restoreQuantity(0);
            Energy.setStored(Math.max(originalEnergy, 1_000));
            var first = service.request(pattern.getId(), 1);
            var second = service.request(pattern.getId(), 1);
            service.tick();
            assertEquals(AutoCraftingService.RequestStatus.RUNNING, first.getStatus());
            assertEquals(AutoCraftingService.RequestStatus.WAITING, second.getStatus());
            assertEquals(0, Items.Wood.getAvailableQuantity(),
                    "Only the started craft may reserve the shared wood");

            ProcessManager.getInstance().tick(100);
            service.tick();
            assertEquals(AutoCraftingService.RequestStatus.RUNNING, first.getStatus());
            assertEquals("Sticks", first.getCurrentStep());
            ProcessManager.getInstance().tick(50);
            service.tick();
            assertEquals(AutoCraftingService.RequestStatus.COMPLETED, first.getStatus());
            assertEquals(4, Items.Stick.getQuantity());
            assertEquals(2, Items.Planks.getQuantity(), "The intermediate is consumed by the downstream recipe");
            assertEquals(0, Items.Wood.getQuantity(),
                    "Base input is committed exactly once after real recipe completion");
        } finally {
            ProcessManager.getInstance().cancelAll();
            ProcessManager.getInstance().clearHistory();
            service.restore(originalPatterns, originalRequests);
            originalCounts.forEach(Machine::setCount);
            Items.BlankPattern.restoreQuantity(originalBlanks);
            Items.TitaniumPatternMatrix.restoreQuantity(originalMatrix);
            QuestService.getInstance().restore(originalQuestState);
            Items.Wood.restoreQuantity(originalWood);
            Items.Planks.restoreQuantity(originalPlanks);
            Items.Stick.restoreQuantity(originalSticks);
            Energy.setStored(originalEnergy);
        }
    }

    @Test
    void plannerRejectsCircularRecipeDependenciesWithoutRecursingForever() {
        Item cyclic = new Item("Circular input " + java.util.UUID.randomUUID());
        String recipeId = "Circular recipe " + java.util.UUID.randomUUID();
        new de.stevee.API.Craft.Recipe(recipeId).addItem(cyclic, 1).addOutput(cyclic, 1);

        RecipeChainPlanner.PlanException failure = assertThrows(RecipeChainPlanner.PlanException.class,
                () -> new RecipeChainPlanner().plan(cyclic.name, 1, recipeId));
        assertTrue(failure.getMessage().contains("Circular recipe dependency"));
    }

    @Test
    void restoredPatternWithUnknownRecipeIsMarkedInvalidInsteadOfSubstituted() {
        AutoCraftingService service = AutoCraftingService.getInstance();
        List<AutoCraftingService.PatternSnapshot> originalPatterns = service.snapshotPatterns();
        List<AutoCraftingService.RequestSnapshot> originalRequests = service.snapshotRequests();
        int originalEvMachineCount = Machines.ADVANCED_ASSEMBLER.getCount();
        int originalMatrix = Items.TitaniumPatternMatrix.getQuantity();
        var originalQuestState = QuestService.getInstance().snapshot();
        String patternId = java.util.UUID.randomUUID().toString();
        var invalidPattern = new AutoCraftingService.PatternSnapshot(patternId, "Missing recipe",
                Items.Planks.name, 1, List.of("Removed recipe"), 1, CraftingPattern.FORMAT_VERSION);
        try {
            service.restore(List.of(invalidPattern), List.of());
            Items.TitaniumPatternMatrix.restoreQuantity(1);
            QuestService.getInstance().restore(QuestTestState.withMatrixUnlocked());
            CraftingPattern restored = service.getPatterns().getFirst();

            assertNotNull(restored.getInvalidReason());
            assertThrows(RecipeChainPlanner.PlanException.class,
                    () -> service.request(patternId, 1));
            assertNotNull(restored.getInvalidReason(),
                    "Requesting an invalid stored chain must not replace it with another recipe");
        } finally {
            ProcessManager.getInstance().cancelAll();
            service.restore(originalPatterns, originalRequests);
            Machines.ADVANCED_ASSEMBLER.setCount(originalEvMachineCount);
            Items.TitaniumPatternMatrix.restoreQuantity(originalMatrix);
            QuestService.getInstance().restore(originalQuestState);
        }
    }

    private static Map<Machine, Integer> machineCounts() {
        return Machines.machines.stream().collect(java.util.stream.Collectors.toMap(
                machine -> machine, Machine::getCount));
    }
}
