package de.stevee.greggame.domain.quest;

import java.util.Objects;

public record QuestGoal(Type type, String target, long required, String description) {
    public QuestGoal {
        Objects.requireNonNull(type);
        target = Objects.requireNonNullElse(target, "");
        description = Objects.requireNonNull(description);
        if (required < 1) throw new IllegalArgumentException("Quest goal quantity must be positive");
    }

    public enum Type {
        ITEM_PRODUCED,
        RECIPE_COMPLETED,
        MACHINE_CONSTRUCTED,
        MACHINE_OPERATED,
        GENERATOR_PRODUCED,
        MULTIBLOCK_FORMED,
        POWERED_RECIPE_COMPLETED,
        PATTERN_CONFIGURED,
        AUTOCRAFT_REQUEST_COMPLETED,
        ITEM_PINNED
    }
}
