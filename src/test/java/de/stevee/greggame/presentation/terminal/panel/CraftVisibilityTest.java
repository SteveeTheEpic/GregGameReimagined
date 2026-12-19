package de.stevee.greggame.presentation.terminal.panel;


import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.quest.QuestService;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CraftVisibilityTest {
    @Test
    void ordinaryRecipeListTracksEnergyInfrastructureAndAdvancedViewRespectsQuestLocks() {
        ContentBootstrap.initialize();
        Map<Progression.Tier, Integer> originalGenerators = Machines.GENERATORS.entrySet().stream()
                .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().getCount()));
        Map<Progression.Tier, Integer> originalStorage = Machines.ENERGY_STORAGE.entrySet().stream()
                .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().getCount()));
        long originalStored = Energy.getStored();
        long originalBaseCapacity = Energy.getBaseCapacity();
        int originalWood = Items.Wood.getQuantity();
        var originalQuestState = QuestService.getInstance().snapshot();
        try {
            QuestService.getInstance().restore(QuestService.ProgressSnapshot.empty());
            Machines.GENERATORS.values().forEach(machine -> machine.setCount(0));
            Machines.ENERGY_STORAGE.values().forEach(machine -> machine.setCount(0));
            Energy.setCapacity(10_000);
            Energy.setStored(1_000);

            CraftPanel panel = new CraftPanel(new CraftInfoPanel());
            assertTrue(hasRecipe(panel, "Omnitool Wooden"));
            assertFalse(hasRecipe(panel, "Titanium Pattern Matrix"));
            assertFalse(hasRecipe(panel, "Omnitool Maximum Alloy"));

            Items.Wood.restoreQuantity(0);
            panel.refreshAvailabilityNow();
            assertEquals("[MISSING INPUTS] Planks", rowFor(panel, "Planks"));
            Items.Wood.restoreQuantity(1);
            panel.refreshAvailabilityNow();
            assertEquals("[READY] Planks", rowFor(panel, "Planks"));
            assertTrue(hasRecipe(panel, "Omnitool Wooden"),
                    "Inventory changes update craftability without changing tier visibility");

            Machines.GENERATORS.get(Progression.Tier.LV).setCount(1);
            Machines.ENERGY_STORAGE.get(Progression.Tier.LV).setCount(1);
            panel.refreshAvailabilityNow();
            assertFalse(hasRecipe(panel, "Titanium Pattern Matrix"));
            assertFalse(hasRecipe(panel, "Omnitool Maximum Alloy"));

            panel.toggleAdvancedRecipes();
            Machines.GENERATORS.get(Progression.Tier.MV).setCount(1);
            Machines.ENERGY_STORAGE.get(Progression.Tier.MV).setCount(1);
            panel.refreshAvailabilityNow();
            assertFalse(hasRecipe(panel, "Titanium Pattern Matrix"));
            assertFalse(hasRecipe(panel, "Blank Crafting Pattern"));
            assertFalse(hasRecipe(panel, "Omnitool Maximum Alloy"),
                    "Advanced view expands the tier range but does not bypass quest locks");

            Machines.GENERATORS.get(Progression.Tier.HV).setCount(1);
            Machines.ENERGY_STORAGE.get(Progression.Tier.HV).setCount(1);
            panel.refreshAvailabilityNow();
            assertEquals("[LOCKED] Titanium Pattern Matrix", rowFor(panel, "Titanium Pattern Matrix"));
        } finally {
            originalGenerators.forEach((tier, count) -> Machines.GENERATORS.get(tier).setCount(count));
            originalStorage.forEach((tier, count) -> Machines.ENERGY_STORAGE.get(tier).setCount(count));
            Energy.setCapacity(originalBaseCapacity);
            Energy.setStored(originalStored);
            Items.Wood.restoreQuantity(originalWood);
            QuestService.getInstance().restore(originalQuestState);
        }
    }

    private static boolean hasRecipe(CraftPanel panel, String recipeId) {
        try {
            rowFor(panel, recipeId);
            return true;
        } catch (AssertionError notFound) {
            return false;
        }
    }

    private static String rowFor(CraftPanel panel, String recipeId) {
        for (int index = 0; index < panel.getResults().getItemCount(); index++) {
            Runnable row = panel.getResults().getItemAt(index);
            if (row.toString().endsWith("] " + recipeId)) return row.toString();
        }
        throw new AssertionError("Recipe is not visible: " + recipeId);
    }
}
