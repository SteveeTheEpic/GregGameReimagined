package de.stevee.API.Craft.Modifier;

public class SpeedModifier implements Modifier {
    private final double multiplier;

    public SpeedModifier() { this(0.8); }
    public SpeedModifier(double multiplier) { this.multiplier = Math.max(0.05, multiplier); }
    public double getMultiplier() { return multiplier; }

    @Override
    public void modify(ModifierStats stats) { stats.multiplySpeed(multiplier); }
}
