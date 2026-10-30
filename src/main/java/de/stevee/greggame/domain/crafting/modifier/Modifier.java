package de.stevee.greggame.domain.crafting.modifier;

/** A machine modifier. Modifiers are applied to a machine's calculated stats,
 * never directly to a recipe, so the same recipe can safely run on different machines. */
public interface Modifier {
    void modify(ModifierStats stats);

    default String getName() {
        return getClass().getSimpleName();
    }
}
