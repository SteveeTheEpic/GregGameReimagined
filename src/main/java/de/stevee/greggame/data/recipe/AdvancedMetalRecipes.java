package de.stevee.greggame.data.recipe;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RealismTier;
import de.stevee.greggame.domain.fluid.Fluid;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.ItemStack;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.HeatingCoil;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.progression.Progression.Tier;

import java.util.List;

/** Compact platinum-group recovery and fluorine-based Naquadah production routes. */
import java.util.function.Consumer;

final class AdvancedMetalRecipes {
    private final Consumer<Recipe> output;

    AdvancedMetalRecipes(Consumer<Recipe> output) {
        this.output = output;
    }

    void generate() {
        registerPlatinumGroup();
        registerNaquadah();
    }

    private void registerPlatinumGroup() {
        add("Platinum Ore Crushing", "Platinum-group processing", large(Machines.MACERATOR),
                Tier.IV, 64, 1_200, List.of(Items.PlatinumBearingOre.getAmount(2)), List.of(),
                List.of(Items.CrushedPlatinumBearingOre.getAmount(2)), List.of(), null);
        add("Platinum-group Leaching", "Platinum-group processing", large(Machines.CHEMICAL_REACTOR),
                Tier.IV, 96, 1_400, List.of(Items.CrushedPlatinumBearingOre.getAmount(2)),
                List.of(fluid(Fluids.SULFURIC_ACID, 1_000)),
                List.of(Items.PlatinumGroupConcentrate.getAmount(1)),
                List.of(fluid(Fluids.WASTE_FLUID, 250)), "chemistry.platinum");
        add("Platinum-group Separation", "Platinum-group processing", large(Machines.CENTRIFUGE),
                Tier.IV, 96, 1_600, List.of(Items.PlatinumGroupConcentrate.getAmount(1)), List.of(),
                List.of(Items.PLATINUM_DUST.getAmount(2), Items.PALLADIUM_DUST.getAmount(1),
                        Items.RHODIUM_DUST.getAmount(1), Items.RUTHENIUM_DUST.getAmount(1),
                        Items.OSMIUM_DUST.getAmount(1), Items.IRIDIUM_DUST.getAmount(1)),
                List.of(), "chemistry.platinum.separation");

        for (Item[] metal : List.of(
                new Item[]{Items.PLATINUM_DUST, Items.PLATINUM_INGOT},
                new Item[]{Items.PALLADIUM_DUST, Items.PALLADIUM_INGOT},
                new Item[]{Items.RHODIUM_DUST, Items.RHODIUM_INGOT},
                new Item[]{Items.RUTHENIUM_DUST, Items.RUTHENIUM_INGOT})) {
            add(metal[0].name + " Smelting", "Platinum-group processing",
                    Machines.ELECTRIC_BLAST_FURNACE, Tier.IV, 64, 900,
                    List.of(metal[0].getAmount(1)), List.of(), List.of(metal[1].getAmount(1)),
                    List.of(), null, HeatingCoil.requiredTemperature(Tier.IV));
        }

        add("Platinum-group Catalyst Production", "Advanced catalysts",
                large(Machines.CHEMICAL_REACTOR), Tier.IV, 96, 1_200,
                List.of(Items.PLATINUM_INGOT.getAmount(1), Items.PALLADIUM_INGOT.getAmount(1),
                        Items.RHODIUM_INGOT.getAmount(1), Items.RURIDIT_PLATE.getAmount(1)),
                List.of(fluid(Fluids.OXYGEN, 1_000)),
                List.of(Items.PlatinumGroupCatalyst.getAmount(2)), List.of(), "chemistry.platinum.catalysts");
    }

    private void registerNaquadah() {
        add("Fluorite Fluorination", "Industrial chemistry", Machines.ELECTROLYZER,
                Tier.LV, 16, 1_200, List.of(Items.Fluorite.getAmount(1)),
                List.of(fluid(Fluids.WATER, 1_000)), List.of(),
                List.of(fluid(Fluids.FLUORINE, 1_000), fluid(Fluids.OXYGEN, 500)),
                "chemistry.feedstocks");
        add("Naquadah Ore Concentration", "Naquadah processing", large(Machines.MACERATOR),
                Tier.LUV, 128, 1_500, List.of(Items.NAQUADAH_ORE.getAmount(2)), List.of(),
                List.of(Items.NAQUADAH_CONCENTRATE.getAmount(1)), List.of(), "chemistry.naquadah.raw");
        add("Naquadah Fluorination", "Naquadah processing", large(Machines.CHEMICAL_REACTOR),
                Tier.LUV, 192, 1_800, List.of(Items.NAQUADAH_CONCENTRATE.getAmount(1)),
                List.of(fluid(Fluids.FLUORINE, 2_000)),
                List.of(Items.NAQUADAH_DUST.getAmount(1)),
                List.of(fluid(Fluids.WASTE_FLUID, 500)), "chemistry.naquadah.concentrate");
        add("Naquadah Dust Smelting", "Naquadah processing", Machines.ELECTRIC_BLAST_FURNACE,
                Tier.LUV, 128, 1_000, List.of(Items.NAQUADAH_DUST.getAmount(1)), List.of(),
                List.of(Items.NAQUADAH_INGOT.getAmount(1)), List.of(), null,
                HeatingCoil.requiredTemperature(Tier.LUV));
        add("Naquadah Enrichment", "Naquadah processing", large(Machines.CHEMICAL_REACTOR),
                Tier.LUV, 192, 1_800,
                List.of(Items.NAQUADAH_INGOT.getAmount(1), Items.PlatinumGroupCatalyst.getAmount(1)),
                List.of(fluid(Fluids.FLUORINE, 1_000), fluid(Fluids.HYDROGEN, 1_000)),
                List.of(Items.ENRICHED_NAQUADAH_DUST.getAmount(1)),
                List.of(fluid(Fluids.WASTE_FLUID, 500)), "chemistry.naquadah.recovery");
        add("Enriched Naquadah Dust Smelting", "Naquadah processing",
                Machines.ELECTRIC_BLAST_FURNACE, Tier.ZPM, 192, 1_000,
                List.of(Items.ENRICHED_NAQUADAH_DUST.getAmount(1)), List.of(),
                List.of(Items.ENRICHED_NAQUADAH_INGOT.getAmount(1)), List.of(), null,
                HeatingCoil.requiredTemperature(Tier.ZPM));
        add("Naquadria Synthesis", "Naquadah processing", large(Machines.CHEMICAL_REACTOR),
                Tier.UV, 512, 2_200,
                List.of(Items.ENRICHED_NAQUADAH_DUST.getAmount(1), Items.PLATINUM_DUST.getAmount(1)),
                List.of(fluid(Fluids.FLUORINE, 2_000)),
                List.of(Items.NAQUADRIA_DUST.getAmount(1)),
                List.of(fluid(Fluids.WASTE_FLUID, 500)), "chemistry.naquadah.enriched");
        add("Naquadria Dust Smelting", "Naquadah processing",
                Machines.ELECTRIC_BLAST_FURNACE, Tier.UHV, 1_024, 2_000,
                List.of(Items.NAQUADRIA_DUST.getAmount(1)), List.of(),
                List.of(Items.NAQUADRIA_INGOT.getAmount(1)), List.of(), null,
                HeatingCoil.requiredTemperature(Tier.UEV));
        add("Naquadah Fuel Synthesis", "Advanced fuel processing",
                large(Machines.CHEMICAL_REACTOR), Tier.LUV, 192, 1_800,
                List.of(Items.ENRICHED_NAQUADAH_DUST.getAmount(1),
                        Items.PlatinumGroupCatalyst.getAmount(1)),
                List.of(fluid(Fluids.NITRIC_ACID, 1_000)), List.of(),
                List.of(fluid(Fluids.NAQUADAH_FUEL, 1_000), fluid(Fluids.WASTE_FLUID, 500)),
                "chemistry.platinum.industry");
    }

    private void add(String id, String category, Machine machine, Tier tier, long energyPerTick,
                            int durationTicks, List<ItemStack> inputs, List<FluidAmount> fluidInputs,
                            List<ItemStack> outputs, List<FluidAmount> fluidOutputs, String unlockKey) {
        add(id, category, machine, tier, energyPerTick, durationTicks, inputs, fluidInputs,
                outputs, fluidOutputs, unlockKey, 0);
    }

    private void add(String id, String category, Machine machine, Tier tier, long energyPerTick,
                            int durationTicks, List<ItemStack> inputs, List<FluidAmount> fluidInputs,
                            List<ItemStack> outputs, List<FluidAmount> fluidOutputs, String unlockKey,
                            int coilTemperature) {
        durationTicks = Recipe.durationTicks(durationTicks);
        Recipe.Builder builder = Recipe.builder(id).category(category)
                .realismTier(RealismTier.forProcess(category, id, tier))
                .machine(machine).tier(tier)
                .energy(Recipe.euPerTick(tier)).duration(durationTicks).parallel(1);
        inputs.forEach(input -> builder.input(input.item().getAmount(input.quantity())));
        fluidInputs.forEach(input -> builder.fluidInput(input.fluid(), input.quantity()));
        outputs.forEach(output -> builder.output(output.item().getAmount(output.quantity())));
        fluidOutputs.forEach(output -> builder.fluidOutput(output.fluid(), output.quantity()));
        if (unlockKey != null) builder.unlock(unlockKey);
        if (coilTemperature > 0) builder.coilTemperature(coilTemperature);
        output.accept(builder.build());
    }

    private static Machine large(Machine singleBlock) {
        return Machines.LARGE_PRODUCTION_MACHINES.stream()
                .filter(machine -> machine.getFamily().equals(singleBlock.getFamily()))
                .findFirst().orElseThrow(() ->
                        new IllegalStateException("No multiblock for " + singleBlock.getName()));
    }


    private static FluidAmount fluid(Fluid fluid, long quantity) {
        return new FluidAmount(fluid, quantity);
    }

    private record FluidAmount(Fluid fluid, long quantity) { }
}
