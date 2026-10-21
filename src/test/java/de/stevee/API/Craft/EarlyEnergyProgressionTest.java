package de.stevee.API.Craft;


import de.stevee.API.Progression.Progression;
import de.stevee.API.Energy.Energy;
import de.stevee.API.Items.Item;
import de.stevee.API.Machine.Machine;
import de.stevee.API.Machine.Machines;
import de.stevee.API.Process.GameProcess;
import de.stevee.API.Process.ProcessManager;
import de.stevee.API.Process.ProcessState;
import de.stevee.API.Progression.Progression.Tier;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import de.stevee.API.Craft.RecipeRegistry;
import static org.junit.jupiter.api.Assertions.*;

class EarlyEnergyProgressionTest {
    @Test
    void firstGeneratorHasAPowerFreeRecipeChainFromFarmableResources() {
        Machine generator = Machines.GENERATORS.get(Progression.Tier.ULV);
        Recipe recipe = RecipeRegistry.get(generator.name);

        assertNotNull(recipe);
        assertEquals(0, recipe.getRequiredEnergy());
        assertEquals(Machines.CRAFTING_TABLE, recipe.getRequiredMachine());
        for (Item ingredient : recipe.getIngredients().keySet()) {
            assertTrue(canProduceWithoutPower(ingredient, new HashSet<>()),
                    "No power-free route to " + ingredient.name);
        }
        assertTrue(canProduceWithoutPower(de.stevee.API.Items.Items.Charcoal, new HashSet<>()),
                "The starter generator must have an obtainable fuel recipe");
    }

    @Test
    void starterTierRecipesNeverDependOnAnEnergyNetwork() {
        assertTrue(RecipeRegistry.all().stream()
                        .filter(Recipe::isImmutable)
                        .filter(recipe -> recipe.getRequiredVoltage() == Energy.VF.ULV)
                        .allMatch(recipe -> recipe.getRequiredEnergy() == 0),
                "ULV recipes must remain craftable before any generator can be built");
    }

    @Test
    void firstGeneratorCanBeCraftedWithNoStoredEnergy() {
        ProcessManager processes = ProcessManager.getInstance();
        processes.cancelAll();
        processes.clearHistory();
        Machine generator = Machines.GENERATORS.get(Progression.Tier.ULV);
        Recipe recipe = RecipeRegistry.get(generator.name);
        Map<Item, Integer> previousQuantities = new java.util.IdentityHashMap<>();
        recipe.getIngredients().keySet().forEach(item -> previousQuantities.put(item, item.getQuantity()));
        previousQuantities.put(generator, generator.getQuantity());
        long previousEnergy = Energy.getStored();
        GameProcess process = null;
        try {
            Energy.setStored(0);
            recipe.getIngredients().forEach((item, quantity) -> item.restoreQuantity(quantity));
            generator.restoreQuantity(0);

            process = recipe.startWithMultiplier(1);
            assertNotNull(process);
            assertEquals(0, Energy.getStored());
            processes.tick(process.getDurationTicks());

            assertEquals(ProcessState.COMPLETED, process.getState());
            assertEquals(1, generator.getQuantity());
            assertEquals(0, Energy.getStored());
        } finally {
            processes.cancelAll();
            processes.clearHistory();
            previousQuantities.forEach(Item::restoreQuantity);
            Energy.setStored(previousEnergy);
        }
    }

    private static boolean canProduceWithoutPower(Item item, Set<String> ancestry) {
        if (item == de.stevee.API.Items.Items.Omnitool) return true;
        if (item.farmable) {
            if (item.requiredTier <= 0) return true;
            if (item.requiredTier >= Progression.Tier.values().length) return false;
            return canProduceWithoutPower(
                    de.stevee.API.Items.Items.omnitool(Progression.Tier.values()[item.requiredTier]),
                    new HashSet<>(ancestry));
        }
        if (item == Machines.NONE || item == Machines.CRAFTING_TABLE) return true;
        if (!ancestry.add(item.name)) return false;
        try {
            return RecipeRegistry.all().stream()
                    .filter(recipe -> recipe.getProducts().containsKey(item))
                    .filter(recipe -> recipe.getRequiredEnergy() == 0)
                    .anyMatch(recipe -> {
                        Machine requiredMachine = recipe.getRequiredMachine();
                        if (requiredMachine != Machines.NONE && requiredMachine != Machines.CRAFTING_TABLE
                                && !canProduceWithoutPower(requiredMachine, new HashSet<>(ancestry))) {
                            return false;
                        }
                        return recipe.getIngredients().keySet().stream()
                                .allMatch(input -> canProduceWithoutPower(input, new HashSet<>(ancestry)));
                    });
        } finally {
            ancestry.remove(item.name);
        }
    }
}
