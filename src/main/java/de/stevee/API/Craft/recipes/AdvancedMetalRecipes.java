package de.stevee.API.Craft.recipes;

import de.stevee.API.Craft.Recipe;
import de.stevee.API.Craft.RecipeCatalog;
import de.stevee.API.Craft.RecipeRegistry;
import de.stevee.API.Craft.RealismTier;
import de.stevee.API.Fluid.Fluid;
import de.stevee.API.Fluid.Fluids;
import de.stevee.API.Items.Item;
import de.stevee.API.Items.Items;
import de.stevee.API.Machine.Machine;
import de.stevee.API.Machine.HeatingCoil;
import de.stevee.API.Machine.Machines;
import de.stevee.API.Progression.Progression;
import de.stevee.API.Progression.Progression.Tier;

import java.util.List;

/** Compact platinum-group recovery and fluorine-based Naquadah production routes. */
public final class AdvancedMetalRecipes {
    private AdvancedMetalRecipes() { }

    public static void register() {
        registerPlatinumGroup();
        registerNaquadah();
    }

    private static void registerPlatinumGroup() {
        add("Platinum Ore Crushing", "Platinum-group processing", large(Machines.MACERATOR),
                Tier.IV, 64, 1_200, List.of(stack(Items.PlatinumBearingOre, 2)), List.of(),
                List.of(stack(Items.CrushedPlatinumBearingOre, 2)), List.of(), null);
        add("Platinum-group Leaching", "Platinum-group processing", large(Machines.CHEMICAL_REACTOR),
                Tier.IV, 96, 1_400, List.of(stack(Items.CrushedPlatinumBearingOre, 2)),
                List.of(fluid(Fluids.SULFURIC_ACID, 1_000)),
                List.of(stack(Items.PlatinumGroupConcentrate, 1)),
                List.of(fluid(Fluids.WASTE_FLUID, 250)), "chemistry.platinum");
        add("Platinum-group Separation", "Platinum-group processing", large(Machines.CENTRIFUGE),
                Tier.IV, 96, 1_600, List.of(stack(Items.PlatinumGroupConcentrate, 1)), List.of(),
                List.of(stack(Items.PLATINUM_DUST, 2), stack(Items.PALLADIUM_DUST, 1),
                        stack(Items.RHODIUM_DUST, 1), stack(Items.RUTHENIUM_DUST, 1),
                        stack(Items.OSMIUM_DUST, 1), stack(Items.IRIDIUM_DUST, 1)),
                List.of(), "chemistry.platinum.separation");

        for (Item[] metal : List.of(
                new Item[]{Items.PLATINUM_DUST, Items.PLATINUM_INGOT},
                new Item[]{Items.PALLADIUM_DUST, Items.PALLADIUM_INGOT},
                new Item[]{Items.RHODIUM_DUST, Items.RHODIUM_INGOT},
                new Item[]{Items.RUTHENIUM_DUST, Items.RUTHENIUM_INGOT})) {
            add(metal[0].name + " Smelting", "Platinum-group processing",
                    Machines.ELECTRIC_BLAST_FURNACE, Tier.IV, 64, 900,
                    List.of(stack(metal[0], 1)), List.of(), List.of(stack(metal[1], 1)),
                    List.of(), null, HeatingCoil.requiredTemperature(Tier.IV));
        }

        add("Platinum-group Catalyst Production", "Advanced catalysts",
                large(Machines.CHEMICAL_REACTOR), Tier.IV, 96, 1_200,
                List.of(stack(Items.PLATINUM_INGOT, 1), stack(Items.PALLADIUM_INGOT, 1),
                        stack(Items.RHODIUM_INGOT, 1), stack(Items.RURIDIT_PLATE, 1)),
                List.of(fluid(Fluids.OXYGEN, 1_000)),
                List.of(stack(Items.PlatinumGroupCatalyst, 2)), List.of(), "chemistry.platinum.catalysts");
    }

    private static void registerNaquadah() {
        add("Fluorite Fluorination", "Industrial chemistry", Machines.ELECTROLYZER,
                Tier.LV, 16, 1_200, List.of(stack(Items.Fluorite, 1)),
                List.of(fluid(Fluids.WATER, 1_000)), List.of(),
                List.of(fluid(Fluids.FLUORINE, 1_000), fluid(Fluids.OXYGEN, 500)),
                "chemistry.feedstocks");
        add("Naquadah Ore Concentration", "Naquadah processing", large(Machines.MACERATOR),
                Tier.LUV, 128, 1_500, List.of(stack(Items.NAQUADAH_ORE, 2)), List.of(),
                List.of(stack(Items.NAQUADAH_CONCENTRATE, 1)), List.of(), "chemistry.naquadah.raw");
        add("Naquadah Fluorination", "Naquadah processing", large(Machines.CHEMICAL_REACTOR),
                Tier.LUV, 192, 1_800, List.of(stack(Items.NAQUADAH_CONCENTRATE, 1)),
                List.of(fluid(Fluids.FLUORINE, 2_000)),
                List.of(stack(Items.NAQUADAH_DUST, 1)),
                List.of(fluid(Fluids.WASTE_FLUID, 500)), "chemistry.naquadah.concentrate");
        add("Naquadah Dust Smelting", "Naquadah processing", Machines.ELECTRIC_BLAST_FURNACE,
                Tier.LUV, 128, 1_000, List.of(stack(Items.NAQUADAH_DUST, 1)), List.of(),
                List.of(stack(Items.NAQUADAH_INGOT, 1)), List.of(), null,
                HeatingCoil.requiredTemperature(Tier.LUV));
        add("Naquadah Enrichment", "Naquadah processing", large(Machines.CHEMICAL_REACTOR),
                Tier.LUV, 192, 1_800,
                List.of(stack(Items.NAQUADAH_INGOT, 1), stack(Items.PlatinumGroupCatalyst, 1)),
                List.of(fluid(Fluids.FLUORINE, 1_000), fluid(Fluids.HYDROGEN, 1_000)),
                List.of(stack(Items.ENRICHED_NAQUADAH_DUST, 1)),
                List.of(fluid(Fluids.WASTE_FLUID, 500)), "chemistry.naquadah.recovery");
        add("Enriched Naquadah Dust Smelting", "Naquadah processing",
                Machines.ELECTRIC_BLAST_FURNACE, Tier.ZPM, 192, 1_000,
                List.of(stack(Items.ENRICHED_NAQUADAH_DUST, 1)), List.of(),
                List.of(stack(Items.ENRICHED_NAQUADAH_INGOT, 1)), List.of(), null,
                HeatingCoil.requiredTemperature(Tier.ZPM));
        add("Naquadria Synthesis", "Naquadah processing", large(Machines.CHEMICAL_REACTOR),
                Tier.UV, 512, 2_200,
                List.of(stack(Items.ENRICHED_NAQUADAH_DUST, 1), stack(Items.PLATINUM_DUST, 1)),
                List.of(fluid(Fluids.FLUORINE, 2_000)),
                List.of(stack(Items.NAQUADRIA_DUST, 1)),
                List.of(fluid(Fluids.WASTE_FLUID, 500)), "chemistry.naquadah.enriched");
        add("Naquadria Dust Smelting", "Naquadah processing",
                Machines.ELECTRIC_BLAST_FURNACE, Tier.UHV, 1_024, 2_000,
                List.of(stack(Items.NAQUADRIA_DUST, 1)), List.of(),
                List.of(stack(Items.NAQUADRIA_INGOT, 1)), List.of(), null,
                HeatingCoil.requiredTemperature(Tier.UEV));
        add("Naquadah Fuel Synthesis", "Advanced fuel processing",
                large(Machines.CHEMICAL_REACTOR), Tier.LUV, 192, 1_800,
                List.of(stack(Items.ENRICHED_NAQUADAH_INGOT, 1),
                        stack(Items.PlatinumGroupCatalyst, 1)),
                List.of(fluid(Fluids.NITRIC_ACID, 1_000)), List.of(),
                List.of(fluid(Fluids.NAQUADAH_FUEL, 1_000), fluid(Fluids.WASTE_FLUID, 500)),
                "chemistry.platinum.industry");
    }

    private static void add(String id, String category, Machine machine, Tier tier, long energyPerTick,
                            int durationTicks, List<Recipe.Stack> inputs, List<FluidAmount> fluidInputs,
                            List<Recipe.Stack> outputs, List<FluidAmount> fluidOutputs, String unlockKey) {
        add(id, category, machine, tier, energyPerTick, durationTicks, inputs, fluidInputs,
                outputs, fluidOutputs, unlockKey, 0);
    }

    private static void add(String id, String category, Machine machine, Tier tier, long energyPerTick,
                            int durationTicks, List<Recipe.Stack> inputs, List<FluidAmount> fluidInputs,
                            List<Recipe.Stack> outputs, List<FluidAmount> fluidOutputs, String unlockKey,
                            int coilTemperature) {
        durationTicks = Recipe.durationTicks(durationTicks);
        Recipe.Builder builder = Recipe.builder(id).category(category)
                .realismTier(RealismTier.forProcess(category, id, tier))
                .machine(machine).tier(tier).energy(energyPerTick).duration(durationTicks).parallel(1);
        inputs.forEach(input -> builder.input(input.item(), input.quantity()));
        fluidInputs.forEach(input -> builder.fluidInput(input.fluid(), input.quantity()));
        outputs.forEach(output -> builder.output(output.item(), output.quantity()));
        fluidOutputs.forEach(output -> builder.fluidOutput(output.fluid(), output.quantity()));
        if (unlockKey != null) builder.unlock(unlockKey);
        if (coilTemperature > 0) builder.coilTemperature(coilTemperature);
        RecipeRegistry.register(builder.build());
        RecipeCatalog.record(category);
    }

    private static Machine large(Machine singleBlock) {
        return Machines.LARGE_PRODUCTION_MACHINES.stream()
                .filter(machine -> machine.getFamily().equals(singleBlock.getFamily()))
                .findFirst().orElseThrow(() ->
                        new IllegalStateException("No multiblock for " + singleBlock.getName()));
    }

    private static Recipe.Stack stack(Item item, int quantity) {
        return Recipe.stack(item, quantity);
    }

    private static FluidAmount fluid(Fluid fluid, long quantity) {
        return new FluidAmount(fluid, quantity);
    }

    private record FluidAmount(Fluid fluid, long quantity) { }
}
