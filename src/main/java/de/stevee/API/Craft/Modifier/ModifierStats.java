package de.stevee.API.Craft.Modifier;

/** Effective stats of one machine after all installed modules have been combined. */
public final class ModifierStats {
    private double speedMultiplier = 1.0;
    private double energyMultiplier = 1.0;
    private double inputMultiplier = 1.0;
    private long energyConstant = 0;

    public double getSpeedMultiplier() { return speedMultiplier; }
    public double getEnergyMultiplier() { return energyMultiplier; }
    public double getInputMultiplier() { return inputMultiplier; }
    public long getEnergyConstant() { return energyConstant; }

    public ModifierStats multiplySpeed(double value) { speedMultiplier *= value; return this; }
    public ModifierStats multiplyEnergy(double value) { energyMultiplier *= value; return this; }
    public ModifierStats multiplyInput(double value) { inputMultiplier *= value; return this; }
    public ModifierStats addEnergyConstant(long value) { energyConstant += value; return this; }
}
