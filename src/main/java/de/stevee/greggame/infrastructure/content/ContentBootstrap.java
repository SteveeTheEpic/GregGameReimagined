package de.stevee.greggame.infrastructure.content;

import de.stevee.greggame.domain.crafting.RecipeCatalog;
import de.stevee.greggame.domain.crafting.recipe.BasicRecipes;
import de.stevee.greggame.domain.crafting.recipe.MaterialRecipes;
import de.stevee.greggame.domain.crafting.recipe.ProgressionRecipes;
import de.stevee.greggame.domain.crafting.recipe.IndustrialRecipes;
import de.stevee.greggame.domain.crafting.recipe.AdvancedMetalRecipes;
import de.stevee.greggame.domain.crafting.recipe.HeatingCoilRecipes;
import de.stevee.greggame.domain.machine.MachineRegistry;
import de.stevee.greggame.domain.fluid.FluidRegistry;
import de.stevee.greggame.domain.item.ItemRegistry;
import de.stevee.greggame.domain.material.Materials;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.quest.QuestService;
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
