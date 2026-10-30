package de.stevee.greggame.domain.crafting.modifier;

public record EnergyModifier(double multiplier, long constant) implements Modifier {

    public EnergyModifier(double multiplier, long constant) {
        this.multiplier = Math.max(0.0, multiplier);
        this.constant = constant;
    }

    @Override
    public void modify(ModifierStats stats) {
        stats.multiplyEnergy(multiplier).addEnergyConstant(constant);
    }
}
