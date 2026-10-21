package de.stevee.API.Items;

import de.stevee.API.Progression.Progression.Tier;
import de.stevee.API.Progression.Progression;
import de.stevee.API.State.GameStateLock;

import java.util.Objects;

public class Tool extends Item {
    private final Progression.Tier progressionTier;

    public Tool(String name, int tier) {
        this(name, tierForOrdinal(tier));
    }

    public Tool(String name, Progression.Tier tier) {
        this(name, tier, 1);
    }

    public Tool(String name, Progression.Tier tier, int initialQuantity) {
        super(name);
        if (initialQuantity < 0) throw new IllegalArgumentException("Initial tool quantity cannot be negative");
        progressionTier = Objects.requireNonNull(tier);
        this.quantity = initialQuantity;
    }

    public Progression.Tier getProgressionTier() {
        synchronized (GameStateLock.LOCK) { return progressionTier; }
    }

    public int getTier() {
        synchronized (GameStateLock.LOCK) { return progressionTier.ordinal(); }
    }

    private static Progression.Tier tierForOrdinal(int tier) {
        if (tier < 0 || tier >= Progression.Tier.values().length) {
            throw new IllegalArgumentException("Tool tier is out of range: " + tier);
        }
        return Progression.Tier.values()[tier];
    }
}
