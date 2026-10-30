package de.stevee.greggame.domain.crafting.modifier;

public record InputModifier(double multiplier) implements Modifier {

    public InputModifier(double multiplier) {
        this.multiplier = Math.max(0.0, multiplier);
    }

    @Override
    public void modify(ModifierStats stats) {
        stats.multiplyInput(multiplier);
    }
}
