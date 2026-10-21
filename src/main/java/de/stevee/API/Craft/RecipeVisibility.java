package de.stevee.API.Craft;

import de.stevee.API.Energy.Energy;
import de.stevee.API.Machine.Machines;
import de.stevee.API.Progression.Progression;
import de.stevee.API.Progression.Progression.Tier;

/** Single policy for recipe catalog visibility; execution feasibility remains in Recipe planning. */
public final class RecipeVisibility {
    private RecipeVisibility() { }

    public static boolean isVisible(Recipe recipe, boolean advanced) {
        return isVisible(recipe, advanced, false);
    }

    public static boolean isVisible(Recipe recipe, boolean advanced, boolean progressionDiscovery) {
        if (recipe == null) return false;
        if (progressionDiscovery) return true;
        if (!recipe.isProgressionUnlocked()
                || !Progression.allowsRecipe(recipe)) return false;
        if (advanced) return true;
        int visibleTier = Math.min(Progression.Tier.values().length - 1,
                Energy.getAvailableTier().ordinal() + 1);
        int machineTier = machineTier(recipe);
        return recipe.getRequiredVoltage().ordinal() <= visibleTier
                && machineTier <= visibleTier;
    }

    private static int machineTier(Recipe recipe) {
        var selectedMachine = recipe.getSelectedMachine();
        if (selectedMachine != null && recipe.getRequiredMachine() != Machines.NONE
                && selectedMachine.getDefinition() != recipe.getRequiredMachine()
                && !selectedMachine.canPerformFamilyOf(recipe.getRequiredMachine())) return Integer.MAX_VALUE;
        return (selectedMachine == null
                ? recipe.getRequiredMachine() : selectedMachine).getVoltageTier().ordinal();
    }
}
