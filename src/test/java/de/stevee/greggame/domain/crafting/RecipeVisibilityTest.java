package de.stevee.greggame.domain.crafting;


import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;

import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.progression.Progression.Tier;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RecipeVisibilityTest {
    @Test
    void energyRecipesRemainRegisteredButRequireARealGeneratorCapability() {
        ContentBootstrap.initialize();
        Recipe poweredRecipe = RecipeRegistry.byId().get("Soldering Alloy");
        Recipe freeRecipe = RecipeRegistry.byId().get("Planks");
        assertNotNull(poweredRecipe);
        assertNotNull(freeRecipe);
        assertTrue(poweredRecipe.getRequiredEnergy() > 0);

        Map<Machine, Integer> counts = Machines.machines.stream().collect(
                java.util.stream.Collectors.toMap(machine -> machine, Machine::getCount));
        long originalCapacity = Energy.getBaseCapacity();
        long originalStored = Energy.getStored();
        Map<String, Integer> originalGeneratorTicks = Energy.snapshotGeneratorTicks();
        try {
            Machines.GENERATORS.values().forEach(machine -> machine.setCount(0));
            Machines.ENERGY_STORAGE.values().forEach(machine -> machine.setCount(0));
            Energy.restoreGeneratorTicks(Map.of());
            Energy.setCapacity(10_000);
            Energy.setStored(5_000);

            assertSame(poweredRecipe, RecipeRegistry.byId().get("Soldering Alloy"),
                    "Visibility must not remove or recreate definitions");
            assertFalse(RecipeVisibility.isVisible(poweredRecipe, true),
                    "Stored EU alone must not unlock powered recipes");
            assertTrue(RecipeVisibility.isVisible(freeRecipe, true),
                    "Zero-energy recipes remain visible without power infrastructure");
            assertBatchPolicyMatchesCraftMenu();

            Machines.GENERATORS.get(Progression.Tier.LV).setCount(1);
            Machines.ENERGY_STORAGE.get(Progression.Tier.LV).setCount(1);
            assertTrue(RecipeVisibility.isVisible(poweredRecipe, true),
                    "A real compatible generator and storage tier expose powered recipes");
            Energy.setStored(0);
            assertTrue(RecipeVisibility.isVisible(poweredRecipe, true),
                    "An empty buffer does not erase unlocked energy capability");
            assertBatchPolicyMatchesCraftMenu();
            assertEquals(1, RecipeRegistry.all().stream()
                    .filter(recipe -> recipe == poweredRecipe).count(),
                    "Visibility refreshes must not duplicate definitions");
        } finally {
            Machines.GENERATORS.values().forEach(machine -> machine.setCount(0));
            Machines.ENERGY_STORAGE.values().forEach(machine -> machine.setCount(0));
            counts.forEach(Machine::setCount);
            Energy.setCapacity(originalCapacity);
            Energy.setStored(originalStored);
            Energy.restoreGeneratorTicks(originalGeneratorTicks);
        }
    }

    private static void assertBatchPolicyMatchesCraftMenu() {
        boolean hasGenerator = Machines.machines.stream().anyMatch(machine -> machine.isGenerator() && machine.getCount() > 0);
        var batch = RecipeVisibility.craftMenuAt(Progression.networkVoltage(), hasGenerator);
        for (Recipe recipe : RecipeRegistry.all()) {
            assertEquals(RecipeVisibility.isCraftMenuVisible(recipe, false), batch.test(recipe), recipe.id());
        }
    }
}
