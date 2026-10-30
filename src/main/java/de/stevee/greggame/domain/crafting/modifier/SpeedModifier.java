package de.stevee.greggame.domain.crafting.modifier;

public record SpeedModifier(double multiplier) implements Modifier {
    public SpeedModifier() {
        this(0.8);
    }

    public SpeedModifier(double multiplier) {
        this.multiplier = Math.max(0.05, multiplier);
    }

    @Override
    public void modify(ModifierStats stats) {
        stats.multiplySpeed(multiplier);
    }
}
