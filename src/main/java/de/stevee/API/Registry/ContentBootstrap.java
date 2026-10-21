package de.stevee.API.Registry;

import de.stevee.API.Craft.RecipeCatalog;
import de.stevee.API.Craft.recipes.BasicRecipes;
import de.stevee.API.Craft.recipes.MaterialRecipes;
import de.stevee.API.Craft.recipes.ProgressionRecipes;
import de.stevee.API.Craft.recipes.IndustrialRecipes;
import de.stevee.API.Craft.recipes.AdvancedMetalRecipes;
import de.stevee.API.Craft.recipes.HeatingCoilRecipes;
import de.stevee.API.Machine.MachineRegistry;
import de.stevee.API.Machine.Machines;
import de.stevee.API.Fluid.FluidRegistry;
import de.stevee.API.Fluid.Fluids;
import de.stevee.API.Items.ItemRegistry;
import de.stevee.API.Material.Materials;
import de.stevee.API.Progression.Progression;
import de.stevee.API.services.QuestService;
public final class ContentBootstrap {
    private static boolean initializing;
    private static boolean initialized;

    private ContentBootstrap() { }

    public static synchronized boolean isInitializing() { return initializing; }
    public static synchronized boolean isInitialized() { return initialized; }

    public static synchronized void initialize() {
        if (initialized || initializing) return;
        initializing = true;
        try {
            var materialErrors = Materials.materialRegistry.validateStaticReferences();
            if (!materialErrors.isEmpty()) {
                throw new IllegalStateException("Invalid material registry: " + String.join("; ", materialErrors));
            }
            var itemErrors = ItemRegistry.validateStaticReferences();
            if (!itemErrors.isEmpty()) {
                throw new IllegalStateException("Invalid item registry: " + String.join("; ", itemErrors));
            }
            var fluidErrors = FluidRegistry.validateStaticReferences();
            if (!fluidErrors.isEmpty()) {
                throw new IllegalStateException("Invalid fluid registry: " + String.join("; ", fluidErrors));
            }
            var machineErrors = MachineRegistry.validateStaticReferences();
            if (!machineErrors.isEmpty()) {
                throw new IllegalStateException("Invalid machine registry: " + String.join("; ", machineErrors));
            }
            Progression.configureMachineUnlocks();
            BasicRecipes.register();
            MaterialRecipes.register();
            ProgressionRecipes.register();
            IndustrialRecipes.register();
            AdvancedMetalRecipes.register();
            HeatingCoilRecipes.register();
            RecipeCatalog.freezeCatalog();

            var errors = RecipeCatalog.validate();
            if (!errors.isEmpty()) {
                throw new IllegalStateException("Invalid recipe catalog: " + String.join("; ", errors));
            }
            QuestService.getInstance().initialize();
            initialized = true;
        } finally {
            initializing = false;
        }
    }
}
