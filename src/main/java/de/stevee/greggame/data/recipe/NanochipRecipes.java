package de.stevee.greggame.data.recipe;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.fluid.Fluid;
import de.stevee.greggame.domain.machine.MachineCatalog;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.machine.NanochipModule;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.progression.Progression.Tier;

import java.util.function.Consumer;

final class NanochipRecipes {
    private NanochipRecipes() {}

    static void generate(Consumer<Recipe> output) {
        output.accept(base("Nanochip Mesh Interface Casing", Tier.UHV)
                .unlock(Progression.tierKey(Tier.UEV, "parts"))
                .input(Items.UEV_CASING.getAmount(4)).input(Items.NAQUADAH_ALLOY_PLATE.getAmount(8))
                .input(Items.NEUTRONIUM_PLATE.getAmount(4)).output(Items.NANOCHIP_MESH_CASING.getAmount(8)).build());
        output.accept(base(Machines.NANOCHIP_ASSEMBLY_COMPLEX.id(), Tier.UHV)
                .unlock(Progression.tierKey(Tier.UEV, "machines"))
                .input(Items.NANOCHIP_MESH_CASING.getAmount(16)).input(Items.UEV_CIRCUIT.getAmount(8))
                .input(Items.INFINITY_PLATE.getAmount(16)).output(Machines.NANOCHIP_ASSEMBLY_COMPLEX.getAmount(1)).build());
        for (NanochipModule module : NanochipModule.values()) {
            var recipe = base(module.title(), Tier.UEV)
                    .unlock(Progression.tierKey(Tier.UEV, "factory"))
                    .input(Items.NANOCHIP_MESH_CASING.getAmount(module == NanochipModule.MATRIX ? 12 : 4))
                    .input(Items.UEV_CIRCUIT.getAmount(module == NanochipModule.MATRIX ? 8 : 2))
                    .input(Items.INFINITY_PLATE.getAmount(4))
                    .output(Items.NANOCHIP_MODULES.get(module).getAmount(1));
            if (module == NanochipModule.TRACE) recipe.input(Items.SILVER_NANITES.getAmount(4));
            if (module == NanochipModule.PART) recipe.input(Items.IRON_COPPER_FABRICATOR_NANITES.getAmount(4));
            output.accept(recipe.build());
        }
        var purifier = MachineCatalog.counterpart(Machines.DISTILLATION_COLUMN);
        Fluid[] grades = {Fluids.WATER, Fluids.PURIFIED_WATER_3, Fluids.PURIFIED_WATER_4,
                Fluids.PURIFIED_WATER_5, Fluids.PURIFIED_WATER_6, Fluids.PURIFIED_WATER_7, Fluids.PURIFIED_WATER_8};
        for (int index = 1; index < grades.length; index++) {
            Tier tier = Tier.values()[Tier.UEV.ordinal() + (index - 1) / 2];
            output.accept(Recipe.builder("Water Purification Grade " + (index + 2)).category("Optical process water")
                    .machine(purifier).tier(tier).energy(Recipe.euPerTick(tier)).duration(100)
                    .unlock(Progression.tierKey(tier, "factory")).parallel(1)
                    .fluidInput(grades[index - 1], 4_000)
                    .fluidOutput(grades[index], 1_000).build());
        }
    }

    private static Recipe.Builder base(String id, Tier tier) {
        return Recipe.builder(id).category("Nanochip Assembly Complex")
                .machine(Progression.getInstance().stationFor(tier)).tier(tier)
                .energy(Recipe.euPerTick(tier)).duration(240).parallel(1);
    }
}
