package de.stevee.greggame.domain.machine.module;

import de.stevee.greggame.domain.crafting.modifier.EnergyModifier;
import de.stevee.greggame.domain.crafting.modifier.InputModifier;
import de.stevee.greggame.domain.crafting.modifier.SpeedModifier;

public class Modules {
    public static Module Test = new Module("Test", new SpeedModifier());
    public static Module speed() {
        return new Module("Speed Module", new SpeedModifier(0.8));
    }
    public static Module energy() {
        return new Module("Energy Module", new EnergyModifier(0.8, 0));
    }
    public static Module input() {
        return new Module("Input Module", new InputModifier(0.8));
    }
}
