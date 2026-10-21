package de.stevee.API.Craft.recipes;

import de.stevee.API.Craft.Recipe;
import de.stevee.API.Craft.RecipeCatalog;
import de.stevee.API.Craft.RecipeRegistry;
import de.stevee.API.Craft.RealismTier;
import de.stevee.API.Items.Item;
import de.stevee.API.Machine.HeatingCoil;
import de.stevee.API.Machine.Machines;
import de.stevee.API.Progression.Progression;
import de.stevee.API.Progression.Progression.Tier;

import java.util.List;

public final class HeatingCoilRecipes {
    private static final String[][] INPUTS = {
            {"Copper Wire", "8", "Iron Ingot", "2"},
            {"Kanthal Ingot", "4", "Chrome Ingot", "2"},
            {"Kanthal Ingot", "2", "Chrome Ingot", "2", "Stainless Steel Ingot", "2"},
            {"Tungstensteel Ingot", "2", "Chrome Ingot", "2"},
            {"HSS-G Ingot", "4", "Cobalt Ingot", "2"},
            {"Naquadah Ingot", "4", "HSS-G Ingot", "2"},
            {"Naquadah Alloy Ingot", "4", "Cosmic Neutronium Ingot", "2"},
            {"Maximum Alloy Ingot", "4", "Naquadria Ingot", "2"}
    };
    private static final Tier[] UNLOCK_TIERS = {
            Tier.LV, Tier.MV, Tier.MV, Tier.HV, Tier.EV, Tier.LUV, Tier.UV, Tier.UEV
    };

    private HeatingCoilRecipes() { }

    public static void register() {
        HeatingCoil[] coils = HeatingCoil.values();
        for (int i = 0; i < coils.length; i++) {
            HeatingCoil coil = coils[i];
            Tier unlockTier = UNLOCK_TIERS[i];
            Tier workTier = Progression.getInstance().getTiers().get(Math.max(0, unlockTier.ordinal() - 1));
            MachineRecipe.register(coil, INPUTS[i], workTier, unlockTier, i);
        }
    }

    private static final class MachineRecipe {
        private static void register(HeatingCoil coil, String[] inputs, Tier workTier, Tier unlockTier, int index) {
            Recipe.Builder builder = Recipe.builder(coil.displayName())
                    .category("Heating coils")
                    .realismTier(RealismTier.forProcess("Heating coils", coil.displayName(), unlockTier))
                    .machine(Progression.getInstance().stationFor(workTier))
                    .tier(workTier)
                    .energy(Math.max(1, workTier.getVoltage().getVoltage() / 2))
                    .duration(20 + index * 5)
                    .parallel(1)
                    .output(coil.item(), HeatingCoil.BLOCKS_PER_SET)
                    .unlock(Progression.tierKey(unlockTier, "parts"));
            for (int i = 0; i < inputs.length; i += 2) {
                Item input = RecipeCatalog.item(inputs[i]);
                builder.input(input, Integer.parseInt(inputs[i + 1]));
            }
            RecipeRegistry.register(builder.build());
            RecipeCatalog.record("Heating coils");
        }
    }
}
