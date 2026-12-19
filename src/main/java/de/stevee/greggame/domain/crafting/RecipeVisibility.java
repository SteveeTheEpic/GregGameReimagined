package de.stevee.greggame.domain.crafting;

import de.stevee.greggame.domain.crafting.autocrafting.AutomationVisibility;
import de.stevee.greggame.domain.energy.Energy.VF;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.progression.Progression;

import java.util.function.Predicate;
import java.util.function.Supplier;

/** Single policy for recipe catalog visibility; execution feasibility remains in Recipe planning. */
public final class RecipeVisibility {
    private RecipeVisibility() { }

    public static boolean isCraftMenuVisible(Recipe recipe, boolean advanced) {
        if (recipe == null) return false;
        return isVisible(recipe, advanced, AutomationVisibility.isDiscoveryRecipe(recipe));
    }

    public static boolean isVisible(Recipe recipe, boolean advanced) {
        return isVisible(recipe, advanced, false);
    }

    public static boolean isVisible(Recipe recipe, boolean advanced, boolean progressionDiscovery) {
        return isVisible(recipe, advanced, progressionDiscovery, Progression::networkVoltage, Progression::allowsRecipe);
    }

    public static Predicate<Recipe> craftMenuAt(VF voltage, boolean hasGenerator) {
        Supplier<VF> gridVoltage = () -> voltage;
        Predicate<Recipe> hasPower = candidate -> candidate.getRequiredEnergy() == 0
                || hasGenerator && voltage.ordinal() >= candidate.voltage().ordinal();
        return recipe -> recipe != null && isVisible(recipe, false, AutomationVisibility.isDiscoveryRecipe(recipe),
                gridVoltage, hasPower);
    }

    private static boolean isVisible(Recipe recipe, boolean advanced, boolean progressionDiscovery,
                                     Supplier<VF> gridVoltage, Predicate<Recipe> hasPower) {
        if (recipe == null) return false;
        if (AutomationVisibility.isDiscoveryRecipe(recipe) && gridVoltage.get().ordinal() < VF.HV.ordinal()) return false;
        if (progressionDiscovery) return true;
        if (!recipe.isProgressionUnlocked() || !hasPower.test(recipe)) return false;
        if (advanced) return true;
        int visibleTier = Math.min(Progression.Tier.values().length - 1,
                gridVoltage.get().ordinal() + 1);
        int machineTier = machineTier(recipe);
        return recipe.getRequiredVoltage().ordinal() <= visibleTier
                && machineTier <= visibleTier;
    }

    private static int machineTier(Recipe recipe) {
        var selectedMachine = recipe.getSelectedMachine();
        if (selectedMachine != null && recipe.getRequiredMachine() != Machines.NONE
                && !recipe.matchesMachine(selectedMachine)) return Integer.MAX_VALUE;
        return (selectedMachine == null
                ? recipe.getRequiredMachine() : selectedMachine).getVoltageTier().ordinal();
    }
}
