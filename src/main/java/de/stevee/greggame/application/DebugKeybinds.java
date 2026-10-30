package de.stevee.greggame.application;

import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.crafting.modifier.Modifier;
import de.stevee.greggame.domain.crafting.modifier.SpeedModifier;
import de.stevee.greggame.domain.crafting.modifier.EnergyModifier;
import de.stevee.greggame.domain.crafting.modifier.InputModifier;
import de.stevee.greggame.domain.machine.module.Module;
import de.stevee.greggame.presentation.terminal.ui.UI;

/** Central place for temporary development/debug bindings. */
public final class DebugKeybinds {
    public static final boolean ENABLED = Boolean.getBoolean("greggame.debug");
    public static final char ADD_ENERGY = '1';
    public static final char FILL_ENERGY = '2';
    public static final char CLEAR_ENERGY = '3';
    public static final char ADD_SPEED_MODULE = '4';
    public static final char ADD_ENERGY_MODULE = '5';
    public static final char ADD_INPUT_MODULE = '6';
    public static final char REFRESH_UI = '7';
    public static final char CLEAR_MODULES = '8';

    private DebugKeybinds() {}

    public static void register(Controller controller) {
        if (!ENABLED) return;
        controller.bindDebug(ADD_ENERGY, () -> { Energy.add(1_000); refresh("DEBUG: +1,000 EU"); });
        controller.bindDebug(FILL_ENERGY, () -> { Energy.setStored(Energy.getCapacity()); refresh("DEBUG: Energy filled"); });
        controller.bindDebug(CLEAR_ENERGY, () -> { Energy.setStored(0); refresh("DEBUG: Energy cleared"); });
        controller.bindDebug(ADD_SPEED_MODULE, () -> addModule(new SpeedModifier(0.8), "Speed"));
        controller.bindDebug(ADD_ENERGY_MODULE, () -> addModule(new EnergyModifier(0.8, 0), "Energy"));
        controller.bindDebug(ADD_INPUT_MODULE, () -> addModule(new InputModifier(0.8), "Input"));
        controller.bindDebug(REFRESH_UI, () -> { UI.getINSTANCE().refreshAll(); UI.getINSTANCE().logInfo("DEBUG: UI refreshed"); });
        controller.bindDebug(CLEAR_MODULES, () -> {
            Machine machine = Machines.TEST_MACHINE.getOwnedInstances().stream().findFirst().orElse(null);
            if (machine == null) {
                refresh("DEBUG: Build a Test machine before changing its modifiers");
                return;
            }
            machine.clearModules();
            refresh("DEBUG: Test machine instance modifiers cleared");
        });
    }

    private static void addModule(Modifier modifier, String name) {
        Machine machine = Machines.TEST_MACHINE.getOwnedInstances().stream().findFirst().orElse(null);
        if (machine == null) {
            refresh("DEBUG: Build a Test machine before changing its modifiers");
            return;
        }
        if (machine.getModules().size() >= machine.getMaxModules()) {
            UI.getINSTANCE().logInfo("DEBUG: Test machine has no module slot");
            return;
        }
        machine.addModule(new Module("Debug " + name, modifier));
        refresh("DEBUG: Added " + name + " modifier to " + machine.displayName());
    }

    private static void refresh(String message) {
        UI.getINSTANCE().refreshAll();
        UI.getINSTANCE().logInfo(message);
    }
}
