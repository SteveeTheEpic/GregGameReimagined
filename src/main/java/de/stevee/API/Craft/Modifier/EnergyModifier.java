package de.stevee.API.Craft.Modifier;

public class EnergyModifier implements Modifier {
    private final double multiplier;
    private final long constant;

    public EnergyModifier() { this(0.8, 0); }
    public EnergyModifier(double multiplier, long constant) {
        this.multiplier = Math.max(0.0, multiplier);
        this.constant = constant;
    }
    public double getMultiplier() { return multiplier; }
    public long getConstant() { return constant; }

    @Override
    public void modify(ModifierStats stats) {
        stats.multiplyEnergy(multiplier).addEnergyConstant(constant);
    }
}
