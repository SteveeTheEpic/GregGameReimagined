package de.stevee.greggame.infrastructure.content;

import de.stevee.greggame.data.recipe.BuiltInRecipes;
import de.stevee.greggame.domain.crafting.RecipeCatalog;
import de.stevee.greggame.domain.crafting.RecipeRegistry;
import de.stevee.greggame.domain.fluid.FluidRegistry;
import de.stevee.greggame.domain.item.ItemRegistry;
import de.stevee.greggame.domain.machine.MachineRegistry;
import de.stevee.greggame.domain.material.Materials;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.domain.state.GameStateLock;

import java.util.List;

public final class ContentBootstrap {
    private static volatile boolean initialized;
    private static boolean initializing;
    private static RuntimeException initializationFailure;

    private ContentBootstrap() { }

    public static void initialize() {
        if (initialized) return;
        synchronized (GameStateLock.LOCK) {
            if (initialized || initializing) return;
            if (initializationFailure != null) {
                throw new IllegalStateException("Content initialization failed", initializationFailure);
            }
            initializing = true;
            try {
                validate("material registry", Materials.materialRegistry.validateStaticReferences());
                validate("item registry", ItemRegistry.validateStaticReferences());
                validate("fluid registry", FluidRegistry.validateStaticReferences());
                validate("machine registry", MachineRegistry.validateStaticReferences());
                Progression.configureMachineUnlocks();

                RecipeRegistry.registerAll(BuiltInRecipes.generate());
                RecipeCatalog.freezeCatalog();
                validate("recipe catalog", RecipeCatalog.validate());
                QuestService.getInstance().initialize();
                initialized = true;
            } catch (RuntimeException failure) {
                initializationFailure = failure;
                throw failure;
            } finally {
                initializing = false;
            }
        }
    }

    private static void validate(String name, List<String> errors) {
        if (!errors.isEmpty()) {
            throw new IllegalStateException("Invalid " + name + ": " + String.join("; ", errors));
        }
    }
}
