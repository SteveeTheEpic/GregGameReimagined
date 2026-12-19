package de.stevee.greggame.data.recipe;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.progression.Progression.Tier;

import java.util.function.Consumer;

final class IndustrialBatchRecipes {
    private IndustrialBatchRecipes() { }

    static void generate(Consumer<Recipe> output) {
        // ULV
        output.accept(recipe(Tier.ULV, Machines.TIER_PLANTS.get(Tier.ULV),
                "Timber Plank Batching", "Materials")
                .input(Items.Wood.getAmount(4))
                .output(Items.Planks.getAmount(16)).build());
        output.accept(recipe(Tier.ULV, Machines.TIER_PLANTS.get(Tier.ULV),
                "Saw-cut Timber Rods", "Materials")
                .input(Items.Planks.getAmount(8))
                .output(Items.Stick.getAmount(16)).build());
        output.accept(recipe(Tier.ULV, Machines.TIER_WORKSHOPS.get(Tier.ULV),
                "Washed Sand Glass Casting", "Materials")
                .input(Items.Sand.getAmount(8)).fluidInput(Fluids.WATER, 1_000)
                .output(Items.Glass.getAmount(6)).fluidOutput(Fluids.WASTE_FLUID, 1_000).build());
        output.accept(recipe(Tier.ULV, Machines.TIER_WORKSHOPS.get(Tier.ULV),
                "Ballast Stone Sorting", "Ore processing")
                .input(Items.Cobblestone.getAmount(6)).fluidInput(Fluids.WATER, 750)
                .output(Items.Stone.getAmount(4)).output(Items.Gravel.getAmount(2))
                .fluidOutput(Fluids.WASTE_FLUID, 750).build());

        // LV
        output.accept(recipe(Tier.LV, Machines.TIER_PLANTS.get(Tier.LV),
                "Dilute Brine Electrolysis", "Electrochemistry")
                .input(Items.Salt.getAmount(2)).fluidInput(Fluids.WATER, 6_000)
                .fluidOutput(Fluids.HYDROGEN, 1_500).fluidOutput(Fluids.CHLORINE, 750)
                .fluidOutput(Fluids.CAUSTIC_SOLUTION, 2_000).build());
        output.accept(recipe(Tier.LV, Machines.TIER_PLANTS.get(Tier.LV),
                "Alkaline Salt Regeneration", "Chemical recovery")
                .fluidInput(Fluids.CAUSTIC_SOLUTION, 2_000).fluidInput(Fluids.HYDROCHLORIC_ACID, 1_000)
                .output(Items.Salt.getAmount(2)).fluidOutput(Fluids.WATER, 2_000).build());
        output.accept(recipe(Tier.LV, Machines.TIER_WORKSHOPS.get(Tier.LV),
                "Lime Sludge Dewatering", "Chemical recovery")
                .input(Items.LimeSludge.getAmount(4)).fluidInput(Fluids.WASTE_FLUID, 1_000)
                .output(Items.Limestone.getAmount(1)).fluidOutput(Fluids.WATER, 600).build());
        output.accept(recipe(Tier.LV, Machines.TIER_WORKSHOPS.get(Tier.LV),
                "Caustic Sludge Scrubbing", "Chemical recovery")
                .input(Items.Limestone.getAmount(1)).fluidInput(Fluids.WASTE_FLUID, 2_000)
                .fluidInput(Fluids.CAUSTIC_SOLUTION, 500)
                .output(Items.LimeSludge.getAmount(2)).fluidOutput(Fluids.WATER, 1_800).build());

        // MV
        output.accept(recipe(Tier.MV, Machines.TIER_PLANTS.get(Tier.MV),
                "Polyethylene Board Substrate Pressing", "Electronics")
                .input(Items.PolyethyleneSheet.getAmount(2)).input(Items.Glass.getAmount(4))
                .input(Items.COPPER_FOIL.getAmount(4))
                .output(Items.CircuitBoard.getAmount(4)).build());
        output.accept(recipe(Tier.MV, Machines.TIER_PLANTS.get(Tier.MV),
                "Reinforced Printed Board Batching", "Electronics")
                .input(Items.CircuitBoard.getAmount(3)).input(Items.RubberSheet.getAmount(1))
                .input(Items.COPPER_FOIL.getAmount(5))
                .output(Items.PrintedCircuitBoard.getAmount(3)).build());
        output.accept(recipe(Tier.MV, Machines.TIER_WORKSHOPS.get(Tier.MV),
                "Latex Solution Concentration", "Polymer processing")
                .input(Items.Rubber.getAmount(4)).fluidInput(Fluids.WATER, 1_000)
                .fluidOutput(Fluids.RUBBER_SOLUTION, 2_500).fluidOutput(Fluids.WASTE_FLUID, 250).build());
        output.accept(recipe(Tier.MV, Machines.TIER_WORKSHOPS.get(Tier.MV),
                "Dilute Polymer Sheet Curing", "Polymer processing")
                .input(Items.Sulfur.getAmount(1)).fluidInput(Fluids.RUBBER_SOLUTION, 2_000)
                .fluidInput(Fluids.WATER, 500)
                .output(Items.RubberSheet.getAmount(2)).fluidOutput(Fluids.WASTE_FLUID, 750).build());

        // HV
        output.accept(recipe(Tier.HV, Machines.TIER_PLANTS.get(Tier.HV),
                "Hydrogen-assisted Naphtha Cracking", "Petrochemical synthesis")
                .fluidInput(Fluids.NAPHTHA, 3_000).fluidInput(Fluids.HYDROGEN, 1_000)
                .fluidOutput(Fluids.ETHYLENE, 1_800).fluidOutput(Fluids.BUTADIENE, 700)
                .fluidOutput(Fluids.WASTE_FLUID, 500).build());
        output.accept(recipe(Tier.HV, Machines.TIER_PLANTS.get(Tier.HV),
                "Aromatics and Monomer Fractionation", "Petrochemical synthesis")
                .fluidInput(Fluids.NAPHTHA, 4_000).fluidInput(Fluids.STEAM, 2_000)
                .fluidOutput(Fluids.BENZENE, 1_500).fluidOutput(Fluids.ETHYLENE, 1_200)
                .fluidOutput(Fluids.WASTE_FLUID, 1_000).build());
        output.accept(recipe(Tier.HV, Machines.TIER_WORKSHOPS.get(Tier.HV),
                "Fine Silicon Wafer Slicing", "Semiconductor substrates")
                .input(Items.PurifiedSilicon.getAmount(2)).fluidInput(Fluids.WATER, 750)
                .output(Items.SiliconWafer.getAmount(5)).output(Items.MetallurgicalSilicon.getAmount(1))
                .fluidOutput(Fluids.WASTE_FLUID, 750).build());
        output.accept(recipe(Tier.HV, Machines.TIER_WORKSHOPS.get(Tier.HV),
                "Defective Wafer Remelt Feed", "Semiconductor substrates")
                .input(Items.ResistCoatedSiliconWafer.getAmount(4)).fluidInput(Fluids.WATER, 1_000)
                .output(Items.MetallurgicalSilicon.getAmount(1)).fluidOutput(Fluids.WASTE_FLUID, 1_000).build());

        // EV
        output.accept(recipe(Tier.EV, Machines.TIER_PLANTS.get(Tier.EV),
                "Iron Slag Acid Recovery", "Hydrometallurgy")
                .input(Items.IronSlag.getAmount(4)).fluidInput(Fluids.SULFURIC_ACID, 1_500)
                .output(Items.IRON_DUST.getAmount(3)).fluidOutput(Fluids.WASTE_FLUID, 1_000).build());
        output.accept(recipe(Tier.EV, Machines.TIER_PLANTS.get(Tier.EV),
                "Copper Residue Rewashing", "Hydrometallurgy")
                .input(Items.CopperTailings.getAmount(6)).fluidInput(Fluids.WATER, 2_000)
                .output(Items.CopperConcentrate.getAmount(2)).fluidOutput(Fluids.WASTE_FLUID, 1_750).build());
        output.accept(recipe(Tier.EV, Machines.TIER_WORKSHOPS.get(Tier.EV),
                "Titanium Hub and Rod Forging", "Precision parts")
                .input(Items.TITANIUM_INGOT.getAmount(6))
                .output(Items.TITANIUM_GEAR.getAmount(2)).output(Items.TITANIUM_ROD.getAmount(4)).build());
        output.accept(recipe(Tier.EV, Machines.TIER_WORKSHOPS.get(Tier.EV),
                "Tungstensteel Fastener Forging", "Precision parts")
                .input(Items.TUNGSTENSTEEL_ROD.getAmount(8))
                .output(Items.TUNGSTENSTEEL_BOLT.getAmount(10)).output(Items.TUNGSTENSTEEL_SCREW.getAmount(6)).build());

        // IV
        output.accept(recipe(Tier.IV, Machines.TIER_PLANTS.get(Tier.IV),
                "Compact Lead Cell Assembly", "Battery chemistry")
                .input(Items.LEAD_PLATE.getAmount(4)).input(Items.COPPER_FOIL.getAmount(2))
                .fluidInput(Fluids.SULFURIC_ACID, 1_500)
                .output(Items.BatteryCell.getAmount(2)).fluidOutput(Fluids.WASTE_FLUID, 600).build());
        output.accept(recipe(Tier.IV, Machines.TIER_PLANTS.get(Tier.IV),
                "Spent Cell Plate Recovery", "Battery chemistry")
                .input(Items.BatteryCell.getAmount(6)).fluidInput(Fluids.WATER, 2_000)
                .output(Items.LEAD_DUST.getAmount(4)).fluidOutput(Fluids.WASTE_FLUID, 1_500).build());
        output.accept(recipe(Tier.IV, Machines.TIER_WORKSHOPS.get(Tier.IV),
                "Platinum-backed Diode Packaging", "Electronics")
                .input(Items.PhotolithographedWafer.getAmount(4)).input(Items.PLATINUM_PLATE.getAmount(1))
                .input(Items.COPPER_WIRE.getAmount(4))
                .output(Items.Diode.getAmount(10)).build());
        output.accept(recipe(Tier.IV, Machines.TIER_WORKSHOPS.get(Tier.IV),
                "Ruthenium Contact Transistor Batching", "Electronics")
                .input(Items.PhotolithographedWafer.getAmount(4)).input(Items.RUTHENIUM_PLATE.getAmount(1))
                .input(Items.GOLD_WIRE.getAmount(4))
                .output(Items.Transistor.getAmount(10)).build());

        // LUV
        output.accept(recipe(Tier.LUV, Machines.TIER_PLANTS.get(Tier.LUV),
                "Rhodium Cladding Strip Rolling", "Material forming")
                .input(Items.RHODIUM_PLATED_PALLADIUM_INGOT.getAmount(8))
                .output(Items.RHODIUM_PLATED_PALLADIUM_PLATE.getAmount(8)).build());
        output.accept(recipe(Tier.LUV, Machines.TIER_PLANTS.get(Tier.LUV),
                "Palladium and Rhodium Surface Finishing", "Material forming")
                .input(Items.PALLADIUM_INGOT.getAmount(4)).input(Items.RHODIUM_INGOT.getAmount(2))
                .output(Items.RHODIUM_PLATED_PALLADIUM_PLATE.getAmount(3)).build());
        output.accept(recipe(Tier.LUV, Machines.TIER_WORKSHOPS.get(Tier.LUV),
                "Ruthenium and Iridium Recovery", "Platinum-group processing")
                .unlock("chemistry.platinum.separation")
                .input(Items.PlatinumGroupConcentrate.getAmount(2)).fluidInput(Fluids.SULFURIC_ACID, 1_800)
                .output(Items.RUTHENIUM_DUST.getAmount(3)).output(Items.IRIDIUM_DUST.getAmount(2))
                .fluidOutput(Fluids.WASTE_FLUID, 1_400).build());
        output.accept(recipe(Tier.LUV, Machines.TIER_WORKSHOPS.get(Tier.LUV),
                "Concentrate Platinum Enrichment", "Platinum-group processing")
                .unlock("chemistry.platinum.separation")
                .input(Items.PlatinumGroupConcentrate.getAmount(2)).fluidInput(Fluids.HYDROCHLORIC_ACID, 1_500)
                .output(Items.PLATINUM_DUST.getAmount(5)).fluidOutput(Fluids.WASTE_FLUID, 1_300).build());

        // ZPM
        output.accept(recipe(Tier.ZPM, Machines.TIER_PLANTS.get(Tier.ZPM),
                "High-output Naquadah Fuel Blend", "Advanced fuel processing")
                .unlock("chemistry.platinum.industry")
                .input(Items.ENRICHED_NAQUADAH_INGOT.getAmount(3)).input(Items.PlatinumGroupCatalyst.getAmount(2))
                .fluidInput(Fluids.NITRIC_ACID, 3_000)
                .fluidOutput(Fluids.NAQUADAH_FUEL, 3_400).fluidOutput(Fluids.WASTE_FLUID, 1_000).build());
        output.accept(recipe(Tier.ZPM, Machines.TIER_PLANTS.get(Tier.ZPM),
                "Naquadah Fuel Polishing", "Advanced fuel processing")
                .unlock("chemistry.platinum.industry")
                .input(Items.ENRICHED_NAQUADAH_DUST.getAmount(2)).fluidInput(Fluids.NAQUADAH_FUEL, 2_000)
                .fluidOutput(Fluids.NAQUADAH_FUEL, 2_600).fluidOutput(Fluids.WASTE_FLUID, 600).build());
        output.accept(recipe(Tier.ZPM, Machines.TIER_WORKSHOPS.get(Tier.ZPM),
                "Oxygen-rich Air Separation", "Gas separation")
                .fluidInput(Fluids.AIR, 20_000)
                .fluidOutput(Fluids.OXYGEN, 4_100).fluidOutput(Fluids.NITROGEN, 13_500)
                .fluidOutput(Fluids.WASTE_FLUID, 2_400).build());
        output.accept(recipe(Tier.ZPM, Machines.TIER_WORKSHOPS.get(Tier.ZPM),
                "Dry Nitrogen Batch Refining", "Gas separation")
                .fluidInput(Fluids.AIR, 24_000)
                .fluidOutput(Fluids.NITROGEN, 18_000).fluidOutput(Fluids.WASTE_FLUID, 6_000).build());

        // UV
        output.accept(recipe(Tier.UV, Machines.TIER_PLANTS.get(Tier.UV),
                "Osmium Sheet and Rod Finishing", "Material forming")
                .input(Items.OSMIUM_INGOT.getAmount(8))
                .output(Items.OSMIUM_PLATE.getAmount(5)).output(Items.OSMIUM_ROD.getAmount(5)).build());
        output.accept(recipe(Tier.UV, Machines.TIER_PLANTS.get(Tier.UV),
                "Osmium Gear and Rotor Finishing", "Precision parts")
                .input(Items.OSMIUM_PLATE.getAmount(8)).input(Items.OSMIUM_ROD.getAmount(4))
                .output(Items.OSMIUM_GEAR.getAmount(4)).output(Items.OSMIUM_ROTOR.getAmount(4)).build());
        output.accept(recipe(Tier.UV, Machines.TIER_WORKSHOPS.get(Tier.UV),
                "Naquadah Alloy Foil Drawing", "Material forming")
                .input(Items.NAQUADAH_ALLOY_PLATE.getAmount(5))
                .output(Items.NAQUADAH_ALLOY_FOIL.getAmount(20)).build());
        output.accept(recipe(Tier.UV, Machines.TIER_WORKSHOPS.get(Tier.UV),
                "Naquadah Alloy Wire Insulation", "Material forming")
                .input(Items.NAQUADAH_ALLOY_WIRE.getAmount(12)).input(Items.PolyethyleneSheet.getAmount(3))
                .output(Items.NAQUADAH_ALLOY_CABLE.getAmount(12)).build());

        // UHV
        output.accept(recipe(Tier.UHV, Machines.TIER_PLANTS.get(Tier.UHV),
                "Neutronium Compact Plate Sintering", "Metallurgy")
                .input(Items.NEUTRONIUM_DUST.getAmount(12))
                .output(Items.NEUTRONIUM_PLATE.getAmount(6)).build());
        output.accept(recipe(Tier.UHV, Machines.TIER_PLANTS.get(Tier.UHV),
                "Neutronium Blank Consolidation", "Metallurgy")
                .input(Items.NEUTRONIUM_INGOT.getAmount(8))
                .output(Items.NEUTRONIUM_PLATE.getAmount(6)).output(Items.NEUTRONIUM_ROD.getAmount(4)).build());
        output.accept(recipe(Tier.UHV, Machines.TIER_WORKSHOPS.get(Tier.UHV),
                "Neutronium Heavy Hub Forging", "Precision parts")
                .input(Items.NEUTRONIUM_PLATE.getAmount(8)).input(Items.NEUTRONIUM_ROD.getAmount(4))
                .output(Items.NEUTRONIUM_GEAR.getAmount(3)).output(Items.NEUTRONIUM_ROTOR.getAmount(3)).build());
        output.accept(recipe(Tier.UHV, Machines.TIER_WORKSHOPS.get(Tier.UHV),
                "Neutronium Fastener Forging", "Precision parts")
                .input(Items.NEUTRONIUM_ROD.getAmount(8))
                .output(Items.NEUTRONIUM_BOLT.getAmount(12)).output(Items.NEUTRONIUM_SCREW.getAmount(6)).build());

        // UEV
        output.accept(recipe(Tier.UEV, Machines.TIER_PLANTS.get(Tier.UEV),
                "Infinity Foil and Plate Rolling", "Material forming")
                .input(Items.INFINITY_INGOT.getAmount(8))
                .output(Items.INFINITY_PLATE.getAmount(6)).output(Items.INFINITY_FOIL.getAmount(8)).build());
        output.accept(recipe(Tier.UEV, Machines.TIER_PLANTS.get(Tier.UEV),
                "Infinity Wire Rod Rolling", "Material forming")
                .input(Items.INFINITY_INGOT.getAmount(6))
                .output(Items.INFINITY_WIRE.getAmount(9)).output(Items.INFINITY_ROD.getAmount(3)).build());
        output.accept(recipe(Tier.UEV, Machines.TIER_WORKSHOPS.get(Tier.UEV),
                "Infinity Bolt Heading", "Precision parts")
                .input(Items.INFINITY_ROD.getAmount(8))
                .output(Items.INFINITY_BOLT.getAmount(18)).build());
        output.accept(recipe(Tier.UEV, Machines.TIER_WORKSHOPS.get(Tier.UEV),
                "Infinity Rotor Threaded Assembly", "Precision parts")
                .input(Items.INFINITY_PLATE.getAmount(6)).input(Items.INFINITY_SCREW.getAmount(4))
                .output(Items.INFINITY_ROTOR.getAmount(5)).build());

        // UIV
        output.accept(recipe(Tier.UIV, Machines.TIER_PLANTS.get(Tier.UIV),
                "Transcendent Wire and Foil Reduction", "Material forming")
                .input(Items.TRANSCENDENT_METAL_INGOT.getAmount(8))
                .output(Items.TRANSCENDENT_METAL_WIRE.getAmount(8)).output(Items.TRANSCENDENT_METAL_FOIL.getAmount(12)).build());
        output.accept(recipe(Tier.UIV, Machines.TIER_PLANTS.get(Tier.UIV),
                "Transcendent Fine Strand Drawing", "Material forming")
                .input(Items.TRANSCENDENT_METAL_WIRE.getAmount(6))
                .output(Items.TRANSCENDENT_METAL_FINE_WIRE.getAmount(26)).build());
        output.accept(recipe(Tier.UIV, Machines.TIER_WORKSHOPS.get(Tier.UIV),
                "Transcendent Polymer Cable Batching", "Material forming")
                .input(Items.TRANSCENDENT_METAL_WIRE.getAmount(12)).input(Items.RubberSheet.getAmount(3))
                .output(Items.TRANSCENDENT_METAL_CABLE.getAmount(12)).build());
        output.accept(recipe(Tier.UIV, Machines.TIER_WORKSHOPS.get(Tier.UIV),
                "Transcendent Cable Reclamation", "Material recovery")
                .input(Items.TRANSCENDENT_METAL_CABLE.getAmount(8))
                .output(Items.TRANSCENDENT_METAL_WIRE.getAmount(6)).build());

        // UMV
        output.accept(recipe(Tier.UMV, Machines.TIER_PLANTS.get(Tier.UMV),
                "SpaceTime Fine Strand Drawing", "Material forming")
                .input(Items.SPACETIME_WIRE.getAmount(8))
                .output(Items.SPACETIME_FINE_WIRE.getAmount(34)).build());
        output.accept(recipe(Tier.UMV, Machines.TIER_PLANTS.get(Tier.UMV),
                "SpaceTime Shield Foil Rolling", "Material forming")
                .input(Items.SPACETIME_PLATE.getAmount(6))
                .output(Items.SPACETIME_FOIL.getAmount(24)).build());
        output.accept(recipe(Tier.UMV, Machines.TIER_WORKSHOPS.get(Tier.UMV),
                "SpaceTime Heavy Rotor Machining", "Precision parts")
                .input(Items.SPACETIME_PLATE.getAmount(6)).input(Items.SPACETIME_ROD.getAmount(3))
                .output(Items.SPACETIME_ROTOR.getAmount(7)).build());
        output.accept(recipe(Tier.UMV, Machines.TIER_WORKSHOPS.get(Tier.UMV),
                "SpaceTime Gear Blank Machining", "Precision parts")
                .input(Items.SPACETIME_INGOT.getAmount(8))
                .output(Items.SPACETIME_GEAR.getAmount(5)).output(Items.SPACETIME_BOLT.getAmount(4)).build());

        // UXV
        output.accept(recipe(Tier.UXV, Machines.TIER_PLANTS.get(Tier.UXV),
                "Stellar Sheet Pressing", "Material forming")
                .input(Items.MHD_STAR_MATTER_INGOT.getAmount(8))
                .output(Items.MHD_STAR_MATTER_PLATE.getAmount(8)).build());
        output.accept(recipe(Tier.UXV, Machines.TIER_PLANTS.get(Tier.UXV),
                "MagMatter Plate Lamination", "Material forming")
                .input(Items.MAGMATTER_INGOT.getAmount(8))
                .output(Items.MAGMATTER_PLATE.getAmount(8)).build());
        output.accept(recipe(Tier.UXV, Machines.TIER_WORKSHOPS.get(Tier.UXV),
                "Cosmic Rotor Stock Recovery", "Material recovery")
                .input(Items.COSMIC_NEUTRONIUM_ROTOR.getAmount(6))
                .output(Items.COSMIC_NEUTRONIUM_PLATE.getAmount(3)).output(Items.COSMIC_NEUTRONIUM_ROD.getAmount(2)).build());
        output.accept(recipe(Tier.UXV, Machines.TIER_WORKSHOPS.get(Tier.UXV),
                "Stellar Laminate Offcut Separation", "Material recovery")
                .input(Items.MHD_STAR_MATTER_PLATE.getAmount(4)).input(Items.MAGMATTER_PLATE.getAmount(4))
                .output(Items.MHD_STAR_MATTER_DUST.getAmount(3)).output(Items.MAGMATTER_DUST.getAmount(3)).build());

        // OpV
        output.accept(recipe(Tier.OpV, Machines.TIER_PLANTS.get(Tier.OpV),
                "Temporal Casing Sheet Cutting", "Material forming")
                .input(Items.TRANSCENDENT_METAL_INGOT.getAmount(10))
                .output(Items.TRANSCENDENT_METAL_PLATE.getAmount(9)).output(Items.TRANSCENDENT_METAL_FOIL.getAmount(4)).build());
        output.accept(recipe(Tier.OpV, Machines.TIER_PLANTS.get(Tier.OpV),
                "Retired Reinforcement Plate Recovery", "Material recovery")
                .input(Items.OPV_CASING.getAmount(4))
                .output(Items.TRANSCENDENT_METAL_PLATE.getAmount(3)).build());
        output.accept(recipe(Tier.OpV, Machines.TIER_WORKSHOPS.get(Tier.OpV),
                "Eternity Alloy Precision Gear Milling", "Precision parts")
                .input(Items.ETERNITY_ALLOY_PLATE.getAmount(10))
                .output(Items.ETERNITY_ALLOY_GEAR.getAmount(6)).build());
        output.accept(recipe(Tier.OpV, Machines.TIER_WORKSHOPS.get(Tier.OpV),
                "Eternity Alloy Rotor Blank Milling", "Precision parts")
                .input(Items.ETERNITY_ALLOY_PLATE.getAmount(8)).input(Items.ETERNITY_ALLOY_ROD.getAmount(4))
                .output(Items.ETERNITY_ALLOY_ROTOR.getAmount(8)).build());

        // MAX
        output.accept(recipe(Tier.MAX, Machines.TIER_PLANTS.get(Tier.MAX),
                "Maximum Alloy Fabrication Stock Rolling", "Material forming")
                .input(Items.MAXIMUM_ALLOY_INGOT.getAmount(12))
                .output(Items.MAXIMUM_ALLOY_PLATE.getAmount(9)).output(Items.MAXIMUM_ALLOY_ROD.getAmount(6)).build());
        output.accept(recipe(Tier.MAX, Machines.TIER_PLANTS.get(Tier.MAX),
                "Maximum Casing Alloy Reclamation", "Material recovery")
                .input(Items.MAX_CASING.getAmount(4))
                .output(Items.MAXIMUM_ALLOY_PLATE.getAmount(3)).build());
        output.accept(recipe(Tier.MAX, Machines.TIER_WORKSHOPS.get(Tier.MAX),
                "Maximum Alloy Precision Fastener Forging", "Precision parts")
                .input(Items.MAXIMUM_ALLOY_ROD.getAmount(10))
                .output(Items.MAXIMUM_ALLOY_BOLT.getAmount(14)).output(Items.MAXIMUM_ALLOY_SCREW.getAmount(8)).build());
        output.accept(recipe(Tier.MAX, Machines.TIER_WORKSHOPS.get(Tier.MAX),
                "Maximum Alloy High-density Cable Forming", "Material forming")
                .input(Items.MAXIMUM_ALLOY_WIRE.getAmount(12)).input(Items.PolyethyleneSheet.getAmount(3))
                .output(Items.MAXIMUM_ALLOY_CABLE.getAmount(12)).build());
    }

    private static Recipe.Builder recipe(Tier tier, Machine machine, String id, String category) {
        return Recipe.builder(id).category(category).machine(machine).tier(tier)
                .energy(Recipe.euPerTick(tier))
                .duration(120 + 10 * tier.ordinal()).parallel(machine.getMaxParallel());
    }
}
