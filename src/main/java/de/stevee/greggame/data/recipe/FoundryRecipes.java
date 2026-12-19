package de.stevee.greggame.data.recipe;

import de.stevee.greggame.domain.crafting.RealismTier;
import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.progression.Progression.Tier;

import java.util.function.Consumer;

import static de.stevee.greggame.domain.item.Items.*;

final class FoundryRecipes {
    static final int STOCK_PER_SINGULARITY = 20;
    // Retain the recipe ID for quest progress and existing crafting patterns.
    private static final String RECOVERY_RECIPE = "Bulk Foundry Nanite Fabrication";

    private FoundryRecipes() { }

    static void generate(Consumer<Recipe> output) {
        output.accept(base(FOUNDRY_STOCK.id(), 20).displayName(FOUNDRY_STOCK.displayName())
                .unlock(Progression.tierKey(Tier.UEV, "parts")).parallel(24)
                .input(IRON_INGOT.getAmount(Tier.IRON_INGOTS_PER_FOUNDRY_STOCK))
                .input(COPPER_INGOT.getAmount(Tier.COPPER_INGOTS_PER_FOUNDRY_STOCK))
                .output(FOUNDRY_STOCK.getAmount(1)).build());
        output.accept(base(RECOVERY_RECIPE, 120).displayName("Foundry Singularity Stock Recovery")
                .unlock("stargate.quantum").parallel(1).input(FOUNDRY_SINGULARITY.getAmount(1))
                .output(FOUNDRY_STOCK.getAmount(STOCK_PER_SINGULARITY)).build());
    }

    private static Recipe.Builder base(String id, int ticks) {
        return Recipe.builder(id).category("Bulk foundry stock").realismTier(RealismTier.TIER_5)
                .machine(Machines.EVENT_HORIZON_FORGE).tier(Tier.UHV)
                .energy(Recipe.euPerTick(Tier.UHV)).duration(ticks);
    }
}
