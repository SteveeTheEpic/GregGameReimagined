package de.stevee.greggame.data.recipe;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.progression.Progression.Tier;

import java.util.function.Consumer;

final class TierWorkshopRecipes {
    private TierWorkshopRecipes() { }

    static void generate(Consumer<Recipe> output) {
        output.accept(recipe(Tier.ULV, "Gravel Washing and Screening", "Ore processing")
                .input(Items.Gravel.getAmount(4)).fluidInput(Fluids.WATER, 1_000)
                .output(Items.Sand.getAmount(3)).output(Items.Flint.getAmount(1)).fluidOutput(Fluids.WASTE_FLUID, 500).build());
        output.accept(recipe(Tier.LV, "Buffered Wastewater Recovery", "Chemical recovery")
                .fluidInput(Fluids.WASTE_FLUID, 4_000).fluidInput(Fluids.CAUSTIC_SOLUTION, 250)
                .output(Items.LimeSludge.getAmount(1)).fluidOutput(Fluids.WATER, 3_000).build());
        output.accept(recipe(Tier.MV, "Continuous Rubber Finishing", "Polymer processing")
                .input(Items.Sulfur.getAmount(2)).fluidInput(Fluids.RUBBER_SOLUTION, 4_000)
                .fluidInput(Fluids.HYDROCHLORIC_ACID, 400)
                .output(Items.RubberSheet.getAmount(5)).fluidOutput(Fluids.WASTE_FLUID, 400).build());
        output.accept(recipe(Tier.HV, "Water-cooled Wafer Dicing", "Semiconductor substrates")
                .input(Items.PurifiedSilicon.getAmount(4)).fluidInput(Fluids.WATER, 1_000)
                .output(Items.SiliconWafer.getAmount(10)).fluidOutput(Fluids.WASTE_FLUID, 1_000).build());
        output.accept(recipe(Tier.EV, "Closed-Die Titanium Gear Forging", "Precision parts")
                .input(Items.TITANIUM_INGOT.getAmount(4)).output(Items.TITANIUM_GEAR.getAmount(3)).build());
        output.accept(recipe(Tier.IV, "Platinum Interconnect Packaging", "Advanced electronics")
                .input(Items.PrintedCircuitBoard.getAmount(2)).input(Items.IntegratedCircuit.getAmount(2))
                .input(Items.PLATINUM_PLATE.getAmount(1)).input(Items.Transistor.getAmount(4))
                .output(Items.AdvancedComponent.getAmount(3)).build());
        output.accept(recipe(Tier.LUV, "Spent Catalyst Recovery", "Platinum-group processing")
                .unlock("chemistry.platinum.catalysts")
                .input(Items.PlatinumGroupCatalyst.getAmount(2)).fluidInput(Fluids.SULFURIC_ACID, 1_000)
                .output(Items.PLATINUM_DUST.getAmount(1)).output(Items.PALLADIUM_DUST.getAmount(1))
                .fluidOutput(Fluids.WASTE_FLUID, 1_000).build());
        output.accept(recipe(Tier.ZPM, "Bulk Atmospheric Gas Separation", "Gas separation")
                .fluidInput(Fluids.AIR, 30_000).fluidOutput(Fluids.NITROGEN, 23_400)
                .fluidOutput(Fluids.OXYGEN, 6_300).fluidOutput(Fluids.WASTE_FLUID, 300).build());
        output.accept(recipe(Tier.UV, "Naquadah Alloy Cable Drawing", "Material forming")
                .input(Items.NAQUADAH_ALLOY_INGOT.getAmount(4)).input(Items.PolyethyleneSheet.getAmount(2))
                .output(Items.NAQUADAH_ALLOY_CABLE.getAmount(4)).build());
        output.accept(recipe(Tier.UHV, "Neutronium Rotor Forging", "Precision parts")
                .input(Items.NEUTRONIUM_PLATE.getAmount(4)).input(Items.NEUTRONIUM_ROD.getAmount(4))
                .output(Items.NEUTRONIUM_ROTOR.getAmount(5)).build());
        output.accept(recipe(Tier.UEV, "Infinity Fastener Cutting", "Precision parts")
                .input(Items.INFINITY_ROD.getAmount(8)).output(Items.INFINITY_BOLT.getAmount(8))
                .output(Items.INFINITY_SCREW.getAmount(8)).build());
        output.accept(recipe(Tier.UIV, "Transcendent Conductor Insulation", "Material forming")
                .input(Items.TRANSCENDENT_METAL_WIRE.getAmount(8)).input(Items.PolyethyleneSheet.getAmount(2))
                .output(Items.TRANSCENDENT_METAL_CABLE.getAmount(8)).build());
        output.accept(recipe(Tier.UMV, "SpaceTime Drive Component Machining", "Precision parts")
                .input(Items.SPACETIME_PLATE.getAmount(8)).input(Items.SPACETIME_ROD.getAmount(4))
                .output(Items.SPACETIME_GEAR.getAmount(4)).output(Items.SPACETIME_ROTOR.getAmount(4)).build());
        output.accept(recipe(Tier.UXV, "Stellar Casing Reclamation", "Material recovery")
                .input(Items.UXV_CASING.getAmount(4)).output(Items.MHD_STAR_MATTER_PLATE.getAmount(2))
                .output(Items.MAGMATTER_PLATE.getAmount(2)).build());
        output.accept(recipe(Tier.OpV, "Eternity Alloy Sheet Rolling", "Material forming")
                .input(Items.ETERNITY_ALLOY_INGOT.getAmount(8)).output(Items.ETERNITY_ALLOY_PLATE.getAmount(6))
                .output(Items.ETERNITY_ALLOY_FOIL.getAmount(8)).build());
        output.accept(recipe(Tier.MAX, "Maximum Alloy Drive Forging", "Precision parts")
                .input(Items.MAXIMUM_ALLOY_PLATE.getAmount(8)).input(Items.MAXIMUM_ALLOY_ROD.getAmount(4))
                .output(Items.MAXIMUM_ALLOY_GEAR.getAmount(4)).output(Items.MAXIMUM_ALLOY_ROTOR.getAmount(4)).build());
        registerAlternateBatches(output);
    }

    private static void registerAlternateBatches(Consumer<Recipe> output) {
        output.accept(recipe(Tier.ULV, "Crushed Stone Screening", "Ore processing")
                .input(Items.Cobblestone.getAmount(4)).fluidInput(Fluids.WATER, 500)
                .output(Items.Gravel.getAmount(4)).fluidOutput(Fluids.WASTE_FLUID, 500).build());
        output.accept(recipe(Tier.LV, "Lime-assisted Water Reclamation", "Chemical recovery")
                .input(Items.Limestone.getAmount(2)).fluidInput(Fluids.WASTE_FLUID, 3_000)
                .output(Items.LimeSludge.getAmount(2)).fluidOutput(Fluids.WATER, 2_000).build());
        output.accept(recipe(Tier.MV, "Blended Latex Sheet Finishing", "Polymer processing")
                .input(Items.Rubber.getAmount(4)).input(Items.Sulfur.getAmount(1))
                .fluidInput(Fluids.RUBBER_SOLUTION, 2_000)
                .output(Items.RubberSheet.getAmount(6)).fluidOutput(Fluids.WASTE_FLUID, 250).build());
        output.accept(recipe(Tier.HV, "Precision Wafer Edge Recovery", "Semiconductor substrates")
                .input(Items.SiliconWafer.getAmount(6)).fluidInput(Fluids.WATER, 500)
                .output(Items.PurifiedSilicon.getAmount(2)).fluidOutput(Fluids.WASTE_FLUID, 500).build());
        output.accept(recipe(Tier.EV, "Tungstensteel Rotor Forging", "Precision parts")
                .input(Items.TUNGSTENSTEEL_PLATE.getAmount(4)).input(Items.TUNGSTENSTEEL_ROD.getAmount(4))
                .output(Items.TUNGSTENSTEEL_ROTOR.getAmount(5)).build());
        output.accept(recipe(Tier.IV, "Platinum-backed Silicon Packaging", "Advanced electronics")
                .input(Items.PhotolithographedWafer.getAmount(4)).input(Items.PLATINUM_PLATE.getAmount(1))
                .input(Items.GOLD_FINE_WIRE.getAmount(2)).output(Items.IntegratedCircuit.getAmount(4)).build());
        output.accept(recipe(Tier.LUV, "Concentrate Catalyst Recovery", "Platinum-group processing")
                .unlock("chemistry.platinum.separation")
                .input(Items.PlatinumGroupConcentrate.getAmount(2)).fluidInput(Fluids.SULFURIC_ACID, 2_000)
                .output(Items.RHODIUM_DUST.getAmount(3)).output(Items.PALLADIUM_DUST.getAmount(2))
                .fluidOutput(Fluids.WASTE_FLUID, 1_500).build());
        output.accept(recipe(Tier.ZPM, "Nitrogen Purge Recovery", "Gas separation")
                .fluidInput(Fluids.AIR, 16_000).fluidInput(Fluids.NITROGEN, 2_000)
                .fluidOutput(Fluids.NITROGEN, 16_000).fluidOutput(Fluids.OXYGEN, 1_500)
                .fluidOutput(Fluids.WASTE_FLUID, 500).build());
        output.accept(recipe(Tier.UV, "Naquadah Alloy Fine Conductor Drawing", "Material forming")
                .input(Items.NAQUADAH_ALLOY_WIRE.getAmount(4))
                .output(Items.NAQUADAH_ALLOY_FINE_WIRE.getAmount(18)).build());
        output.accept(recipe(Tier.UHV, "Neutronium Gear and Blank Forging", "Precision parts")
                .input(Items.NEUTRONIUM_INGOT.getAmount(8))
                .output(Items.NEUTRONIUM_GEAR.getAmount(4)).output(Items.NEUTRONIUM_ROD.getAmount(2)).build());
        output.accept(recipe(Tier.UEV, "Infinity Gear and Screw Finishing", "Precision parts")
                .input(Items.INFINITY_PLATE.getAmount(8)).input(Items.INFINITY_BOLT.getAmount(2))
                .output(Items.INFINITY_GEAR.getAmount(4)).output(Items.INFINITY_SCREW.getAmount(4)).build());
        output.accept(recipe(Tier.UIV, "Transcendent Foil and Lead Lamination", "Material forming")
                .input(Items.TRANSCENDENT_METAL_PLATE.getAmount(4)).input(Items.PolyethyleneSheet.getAmount(1))
                .output(Items.TRANSCENDENT_METAL_FOIL.getAmount(8)).output(Items.TRANSCENDENT_METAL_CABLE.getAmount(2)).build());
        output.accept(recipe(Tier.UMV, "SpaceTime Fastener Machining", "Precision parts")
                .input(Items.SPACETIME_ROD.getAmount(6))
                .output(Items.SPACETIME_BOLT.getAmount(10)).output(Items.SPACETIME_SCREW.getAmount(4)).build());
        output.accept(recipe(Tier.UXV, "Mixed Stellar Blank Reprocessing", "Material recovery")
                .input(Items.MHD_STAR_MATTER_INGOT.getAmount(3)).input(Items.MAGMATTER_INGOT.getAmount(3))
                .output(Items.MHD_STAR_MATTER_PLATE.getAmount(3)).output(Items.MAGMATTER_PLATE.getAmount(3)).build());
        output.accept(recipe(Tier.OpV, "Eternity Alloy Fastener Milling", "Precision parts")
                .input(Items.ETERNITY_ALLOY_ROD.getAmount(6)).output(Items.ETERNITY_ALLOY_BOLT.getAmount(10))
                .output(Items.ETERNITY_ALLOY_SCREW.getAmount(4)).build());
        output.accept(recipe(Tier.MAX, "Maximum Alloy Conductor and Foil Rolling", "Material forming")
                .input(Items.MAXIMUM_ALLOY_INGOT.getAmount(8)).output(Items.MAXIMUM_ALLOY_WIRE.getAmount(5))
                .output(Items.MAXIMUM_ALLOY_FOIL.getAmount(14)).build());
    }

    private static Recipe.Builder recipe(Tier tier, String id, String category) {
        var machine = Machines.TIER_WORKSHOPS.get(tier);
        return Recipe.builder(id).category(category).machine(machine).tier(tier)
                .energy(Recipe.euPerTick(tier))
                .duration(120 + 10 * tier.ordinal()).parallel(machine.getMaxParallel());
    }
}
