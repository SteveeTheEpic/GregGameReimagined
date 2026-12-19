package de.stevee.greggame.data.recipe;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RecipeCatalog;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.progression.Progression.Tier;

import java.util.function.Consumer;

final class TierPlantRecipes {
    private TierPlantRecipes() { }

    static void generate(Consumer<Recipe> output) {
        output.accept(recipe(Tier.ULV, "Batch Timber Carbonization", "Coking and refining")
                .input(Items.Wood.getAmount(8)).fluidInput(Fluids.WATER, 500)
                .output(Items.Charcoal.getAmount(8)).fluidOutput(Fluids.COAL_TAR, 500).build());
        output.accept(recipe(Tier.LV, "Staged Brine Electrolysis", "Electrochemistry")
                .input(Items.Salt.getAmount(4)).fluidInput(Fluids.WATER, 4_000)
                .fluidOutput(Fluids.HYDROGEN, 4_000).fluidOutput(Fluids.CHLORINE, 2_000)
                .fluidOutput(Fluids.CAUSTIC_SOLUTION, 4_000).build());
        output.accept(recipe(Tier.MV, "Stacked Circuit Board Lamination", "Electronics")
                .input(Items.CircuitBoard.getAmount(4)).input(Items.PolyethyleneSheet.getAmount(1))
                .input(Items.COPPER_FOIL.getAmount(4)).output(Items.PrintedCircuitBoard.getAmount(5)).build());
        output.accept(recipe(Tier.HV, "Split-stream Naphtha Cracking", "Petrochemical synthesis")
                .fluidInput(Fluids.NAPHTHA, 4_000).fluidInput(Fluids.STEAM, 4_000)
                .fluidOutput(Fluids.ETHYLENE, 2_250).fluidOutput(Fluids.BUTADIENE, 1_000)
                .fluidOutput(Fluids.HYDROGEN, 500).fluidOutput(Fluids.WASTE_FLUID, 250).build());
        output.accept(recipe(Tier.EV, "Tailings Metal Recovery", "Hydrometallurgy")
                .input(Items.CopperTailings.getAmount(4)).fluidInput(Fluids.SULFURIC_ACID, 1_000)
                .output(Items.COPPER_DUST.getAmount(2)).output(Items.SILVER_DUST.getAmount(1))
                .fluidOutput(Fluids.WASTE_FLUID, 750).build());
        output.accept(recipe(Tier.IV, "Stacked Lead-Acid Cells", "Battery chemistry")
                .input(Items.LEAD_PLATE.getAmount(8)).fluidInput(Fluids.SULFURIC_ACID, 3_000)
                .output(Items.BatteryCell.getAmount(5)).fluidOutput(Fluids.WASTE_FLUID, 1_500).build());
        output.accept(recipe(Tier.LUV, "Palladium Cladding Roll", "Material forming")
                .input(Items.RHODIUM_PLATED_PALLADIUM_INGOT.getAmount(4))
                .output(Items.RHODIUM_PLATED_PALLADIUM_PLATE.getAmount(4)).build());
        output.accept(recipe(Tier.ZPM, "Buffered Naquadah Fuel Blend", "Advanced fuel processing")
                .unlock("chemistry.platinum.industry")
                .input(Items.ENRICHED_NAQUADAH_INGOT.getAmount(2)).input(Items.PlatinumGroupCatalyst.getAmount(1))
                .fluidInput(Fluids.NITRIC_ACID, 2_000)
                .fluidOutput(Fluids.NAQUADAH_FUEL, 2_000).fluidOutput(Fluids.WASTE_FLUID, 500).build());
        output.accept(casing(Tier.UV, "Osmium Batch Finishing")
                .input(Items.OSMIUM_PLATE.getAmount(8)).input(Items.ZPM_CASING.getAmount(1))
                .output(Items.UV_CASING.getAmount(4)).build());
        output.accept(recipe(Tier.UHV, "Neutronium Powder Sintering", "Metallurgy")
                .input(Items.NEUTRONIUM_DUST.getAmount(8)).output(Items.NEUTRONIUM_INGOT.getAmount(4)).build());
        output.accept(recipe(Tier.UEV, "Infinity Stock Rolling and Cutting", "Material forming")
                .input(Items.INFINITY_INGOT.getAmount(4)).output(Items.INFINITY_PLATE.getAmount(3))
                .output(Items.INFINITY_ROD.getAmount(2)).build());
        output.accept(recipe(Tier.UIV, "Transcendent Foil Reduction", "Material forming")
                .input(Items.TRANSCENDENT_METAL_PLATE.getAmount(4)).output(Items.TRANSCENDENT_METAL_FOIL.getAmount(16)).build());
        output.accept(recipe(Tier.UMV, "SpaceTime Cable Bundling", "Material forming")
                .input(Items.SPACETIME_WIRE.getAmount(8)).input(Items.PolyethyleneSheet.getAmount(2))
                .output(Items.SPACETIME_CABLE.getAmount(8)).build());
        output.accept(casing(Tier.UXV, "Stellar Casing Lamination")
                .input(Items.MHD_STAR_MATTER_PLATE.getAmount(6)).input(Items.MAGMATTER_PLATE.getAmount(6))
                .input(Items.UMV_CASING.getAmount(1)).output(Items.UXV_CASING.getAmount(3)).build());
        output.accept(casing(Tier.OpV, "Temporal Casing Reinforcement")
                .input(Items.TRANSCENDENT_METAL_PLATE.getAmount(8)).input(Items.UXV_CASING.getAmount(1))
                .output(Items.OPV_CASING.getAmount(4)).build());
        output.accept(casing(Tier.MAX, "Maximum Alloy Casing Fabrication")
                .input(Items.MAXIMUM_ALLOY_PLATE.getAmount(8))
                .input(RecipeCatalog.item(Tier.MAX.casingName()).getAmount(1))
                .output(Items.MAX_CASING.getAmount(4)).build());
    }

    private static Recipe.Builder casing(Tier tier, String id) {
        return recipe(tier, id, "Tier progression / casings").unlock(Progression.tierKey(tier, "parts"));
    }

    private static Recipe.Builder recipe(Tier tier, String id, String category) {
        var machine = Machines.TIER_PLANTS.get(tier);
        return Recipe.builder(id).category(category).machine(machine).tier(tier)
                .energy(Recipe.euPerTick(tier))
                .duration(100 + 10 * tier.ordinal()).parallel(machine.getMaxParallel());
    }
}
