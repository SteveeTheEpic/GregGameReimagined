package de.stevee.API.Machine.Module;

import de.stevee.API.Craft.Modifier.EnergyModifier;
import de.stevee.API.Craft.Modifier.InputModifier;
import de.stevee.API.Craft.Modifier.SpeedModifier;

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
