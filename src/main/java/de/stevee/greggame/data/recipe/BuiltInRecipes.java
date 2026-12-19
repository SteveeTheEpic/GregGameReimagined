package de.stevee.greggame.data.recipe;

import de.stevee.greggame.domain.crafting.Recipe;

import java.util.ArrayList;
import java.util.List;

public final class BuiltInRecipes {
    private BuiltInRecipes() { }

    public static List<Recipe> generate() {
        List<Recipe> recipes = new ArrayList<>();
        new BasicRecipes(recipes::add).generate();
        new MaterialRecipes(recipes::add).generate();
        new ProgressionRecipes(recipes::add).generate();
        new IndustrialRecipes(recipes::add).generate();
        TierPlantRecipes.generate(recipes::add);
        TierWorkshopRecipes.generate(recipes::add);
        IndustrialBatchRecipes.generate(recipes::add);
        ResourceProductionRecipes.generate(recipes::add);
        NanochipRecipes.generate(recipes::add);
        new AdvancedMetalRecipes(recipes::add).generate();
        HeatingCoilRecipes.generate(recipes::add);
        StargateRecipes.generate(recipes::add);
        EndgameRecipeCosts.apply(recipes);
        // Compression batches contain the exact stock they represent.
        FoundryRecipes.generate(recipes::add);
        NaniteRecipes.generate(recipes::add);
        StargateRecipes.generateCompression(recipes::add);
        DevelopedMachineRecipes.generate(recipes::add);
        return List.copyOf(recipes);
    }
}
