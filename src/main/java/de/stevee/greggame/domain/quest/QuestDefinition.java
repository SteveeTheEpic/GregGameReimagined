package de.stevee.greggame.domain.quest;

import de.stevee.greggame.domain.progression.Progression;

import java.util.List;
import java.util.Objects;

/** Immutable quest content; prerequisite metadata is sourced from the Progression quest graph. */
public record QuestDefinition(
        String id,
        String name,
        String description,
        String chapterId,
        String chapterName,
        boolean main,
        boolean mandatory,
        PrerequisiteMode prerequisiteMode,
        List<String> prerequisites,
        GoalMode goalMode,
        List<QuestGoal> goals,
        List<String> rewards) {

    public QuestDefinition {
        Objects.requireNonNull(id);
        Objects.requireNonNull(name);
        Objects.requireNonNull(description);
        Objects.requireNonNull(chapterId);
        Objects.requireNonNull(chapterName);
        Objects.requireNonNull(prerequisiteMode);
        Objects.requireNonNull(goalMode);
        prerequisites = List.copyOf(prerequisites);
        goals = List.copyOf(goals);
        rewards = List.copyOf(rewards);
        if (id.isBlank() || name.isBlank() || goals.isEmpty() || rewards.isEmpty()) {
            throw new IllegalArgumentException("A quest needs an ID, name, goal, and reward");
        }
    }

    public boolean prerequisitesMet(java.util.Set<String> completed) {
        return Progression.prerequisitesMet(this, completed);
    }

    public enum PrerequisiteMode { ALL, ANY }
    public enum GoalMode { ALL, ANY }
}
