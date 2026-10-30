package de.stevee.greggame.domain.item;

import java.util.Objects;

/** Immutable item quantity, distinct from the registered item definition. */
public record ItemStack(Item item, int quantity) {
    public ItemStack {
        Objects.requireNonNull(item, "item");
        if (quantity < 1) throw new IllegalArgumentException("Item stack quantity must be positive");
    }

    public boolean canMerge(ItemStack other) {
        return other != null && item == other.item;
    }

    public ItemStack merge(ItemStack other) {
        if (!canMerge(other)) throw new IllegalArgumentException("Cannot merge different item definitions");
        return new ItemStack(item, Math.addExact(quantity, other.quantity));
    }

    public Split split(int amount) {
        if (amount < 1 || amount >= quantity) {
            throw new IllegalArgumentException("Split amount must leave at least one item in each stack");
        }
        return new Split(new ItemStack(item, quantity - amount), new ItemStack(item, amount));
    }

    public record Split(ItemStack remaining, ItemStack extracted) { }
}
