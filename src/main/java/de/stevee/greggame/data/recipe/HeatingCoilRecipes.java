package de.stevee.greggame.data.recipe;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RecipeCatalog;
import de.stevee.greggame.domain.crafting.RealismTier;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.machine.HeatingCoil;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.progression.Progression.Tier;

import java.util.function.Consumer;

final class HeatingCoilRecipes {
    private static final String[][] INPUTS = {
            {"Copper Wire", "8", "Iron Ingot", "2"},
            {"Kanthal Ingot", "4", "Chrome Ingot", "2"},
            {"Kanthal Ingot", "2", "Chrome Ingot", "2", "Stainless Steel Ingot", "2"},
            {"Tungsten Ingot", "2", "Chrome Ingot", "2"},
            {"Tungstensteel Ingot", "4", "Cobalt Ingot", "2"},
            {"Naquadah Ingot", "4", "HSS-G Ingot", "2"},
            {"Enriched Naquadah Ingot", "4", "Iridium Ingot", "2"},
            {"Osmium Ingot", "4", "Naquadah Alloy Ingot", "2"}
    };
    private static final Tier[] UNLOCK_TIERS = {
            Tier.LV, Tier.MV, Tier.MV, Tier.HV, Tier.EV, Tier.LUV, Tier.UV, Tier.UHV
    };

    private HeatingCoilRecipes() { }

    static void generate(Consumer<Recipe> output) {
        HeatingCoil[] coils = HeatingCoil.values();
        for (int i = 0; i < coils.length; i++) {
            HeatingCoil coil = coils[i];
            Tier unlockTier = UNLOCK_TIERS[i];
            Tier workTier = Progression.getInstance().getTiers().get(Math.max(0, unlockTier.ordinal() - 1));
            output.accept(createRecipe(coil, INPUTS[i], workTier, unlockTier, i));
        }
    }

    private static Recipe createRecipe(HeatingCoil coil, String[] inputs, Tier workTier, Tier unlockTier, int index) {
        Recipe.Builder builder = Recipe.builder(coil.displayName())
                .category("Heating coils")
                .realismTier(RealismTier.forProcess("Heating coils", coil.displayName(), unlockTier))
                .machine(Progression.getInstance().stationFor(workTier))
                .tier(workTier)
                .energy(Recipe.euPerTick(workTier))
                .duration(20 + index * 5)
                .parallel(1)
                .output(coil.item().getAmount(HeatingCoil.BLOCKS_PER_SET))
                .unlock(Progression.tierKey(unlockTier, "parts"));
        for (int i = 0; i < inputs.length; i += 2) {
            Item input = RecipeCatalog.item(inputs[i]);
            builder.input(input.getAmount(Integer.parseInt(inputs[i + 1])));
        }
        return builder.build();
    }
}
