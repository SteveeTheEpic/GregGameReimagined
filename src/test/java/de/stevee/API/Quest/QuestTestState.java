package de.stevee.API.Quest;

import de.stevee.API.services.QuestService;
import java.util.HashSet;
import java.util.Set;

public final class QuestTestState {
    private QuestTestState() { }

    public static QuestService.ProgressSnapshot through(String questId) {
        QuestService service = QuestService.getInstance();
        Set<String> completed = new HashSet<>();
        addPrerequisites(service, questId, completed);
        completed.add(questId);
        return new QuestService.ProgressSnapshot(completed, java.util.Map.of(), Set.of());
    }

    public static QuestService.ProgressSnapshot withMatrixUnlocked() {
        QuestService.ProgressSnapshot prerequisites = through("main.mv-infrastructure");
        Set<String> completed = new HashSet<>(prerequisites.completed());
        completed.add("side.pattern-matrix");
        return new QuestService.ProgressSnapshot(completed, java.util.Map.of(), Set.of());
    }

    private static void addPrerequisites(QuestService service, String questId, Set<String> completed) {
        QuestDefinition quest = service.getDefinition(questId);
        if (quest == null) throw new IllegalArgumentException("Unknown test quest: " + questId);
        for (String prerequisite : quest.prerequisites()) {
            addPrerequisites(service, prerequisite, completed);
        }
        completed.add(questId);
    }
}
