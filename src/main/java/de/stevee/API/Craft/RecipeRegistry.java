package de.stevee.API.Craft;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import de.stevee.API.Items.ItemRegistry;
import de.stevee.API.Machine.MachineRegistry;
import de.stevee.API.Fluid.FluidRegistry;
import de.stevee.API.Registry.ContentBootstrap;

public final class RecipeRegistry {
    private static final LinkedHashMap<String, Recipe> RECIPES = new LinkedHashMap<>();

    private RecipeRegistry() { }

    public static synchronized Recipe register(Recipe recipe) {
        if (recipe == null) throw new IllegalArgumentException("Recipe definition is required");
        if (RECIPES.containsKey(recipe.id())) {
            throw new IllegalArgumentException("Duplicate recipe ID: " + recipe.id());
        }
        recipe.freeze();
        RECIPES.put(recipe.id(), recipe);
        return recipe;
    }

    static synchronized void registerProgrammatic(Recipe recipe) {
        if (RECIPES.putIfAbsent(recipe.id(), recipe) != null) {
            throw new IllegalArgumentException("Duplicate recipe ID: " + recipe.id());
        }
    }

    public static Recipe get(String id) {
        ensureInitialized();
        synchronized (RecipeRegistry.class) {
            return RECIPES.get(id);
        }
    }

    public static Collection<Recipe> all() {
        ensureInitialized();
        synchronized (RecipeRegistry.class) {
            return Collections.unmodifiableList(new ArrayList<>(RECIPES.values()));
        }
    }

    public static Map<String, Recipe> byId() {
        ensureInitialized();
        synchronized (RecipeRegistry.class) {
            return Collections.unmodifiableMap(new LinkedHashMap<>(RECIPES));
        }
    }

    public static synchronized boolean unregister(String id) {
        Recipe recipe = RECIPES.get(id);
        if (recipe == null) return false;
        if (recipe.isImmutable()) {
            throw new IllegalStateException("Registered content recipes cannot be removed: " + id);
        }
        return RECIPES.remove(id, recipe);
    }

    public static List<String> validate() {
        ensureInitialized();
        Collection<Recipe> recipes = all();
        return recipes.stream().flatMap(recipe -> {
            java.util.ArrayList<String> errors = new java.util.ArrayList<>();
            recipe.itemInputs().keySet().stream().filter(item -> ItemRegistry.get(item.id()) != item)
                    .forEach(item -> errors.add(recipe.id() + ": unregistered input " + item.id()));
            recipe.itemOutputs().keySet().stream().filter(item -> ItemRegistry.get(item.id()) != item)
                    .forEach(item -> errors.add(recipe.id() + ": unregistered output " + item.id()));
            recipe.fluidInputs().keySet().stream().filter(fluid -> FluidRegistry.get(fluid.id()) != fluid)
                    .forEach(fluid -> errors.add(recipe.id() + ": unregistered fluid input " + fluid.id()));
            recipe.fluidOutputs().keySet().stream().filter(fluid -> FluidRegistry.get(fluid.id()) != fluid)
                    .forEach(fluid -> errors.add(recipe.id() + ": unregistered fluid output " + fluid.id()));
            if (MachineRegistry.get(recipe.machine().id()) != recipe.machine()) {
                errors.add(recipe.id() + ": unregistered machine " + recipe.machine().id());
            }
            return errors.stream();
        }).toList();
    }

    private static void ensureInitialized() {
        if (!ContentBootstrap.isInitialized() && !ContentBootstrap.isInitializing()) {
            ContentBootstrap.initialize();
        }
    }
}
