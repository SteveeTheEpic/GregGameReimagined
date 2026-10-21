package de.stevee.API.Craft.Modifier;

public class InputModifier implements Modifier {
    private final double multiplier;

    public InputModifier() { this(0.8); }
    public InputModifier(double multiplier) { this.multiplier = Math.max(0.0, multiplier); }
    public double getMultiplier() { return multiplier; }

    @Override
    public void modify(ModifierStats stats) { stats.multiplyInput(multiplier); }
}
