package de.stevee.greggame.presentation.terminal.panel;

import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.*;
import de.stevee.greggame.domain.quest.QuestDefinition;
import de.stevee.greggame.domain.quest.QuestGoal;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.presentation.terminal.component.HoverActionListBox;
import lombok.Getter;

import java.util.List;

public final class QuestPanel {
    @Getter
    private final Panel root = new Panel(new BorderLayout());
    private final HoverActionListBox quests = new HoverActionListBox();
    private final TextBox details = new TextBox(new TerminalSize(40, 12), "", TextBox.Style.MULTI_LINE);
    private List<QuestDefinition> visible = List.of();
    private String selectedId;
    private long lastRefreshNanos;

    public QuestPanel() {
        details.setReadOnly(true);
        details.setVerticalFocusSwitching(false);
        details.setHorizontalFocusSwitching(false);
        quests.addListener(this::select);
        root.addComponent(quests.withBorder(Borders.singleLine("Available quests")),
                BorderLayout.Location.LEFT);
        root.addComponent(details.withBorder(Borders.singleLine("Quest details | Tab switches focus")),
                BorderLayout.Location.CENTER);
        refresh();
    }

    public HoverActionListBox getList() { return quests; }
    public void focusDefault() { quests.takeFocus(); }

    public void toggleFocus() {
        if (quests.isFocused()) details.takeFocus();
        else quests.takeFocus();
    }

    public void refresh() {
        long now = System.nanoTime();
        if (now - lastRefreshNanos < 250_000_000L) return;
        refreshNow();
    }

    public void refreshNow() {
        lastRefreshNanos = System.nanoTime();
        QuestService service = QuestService.getInstance();
        List<QuestDefinition> next = service.getVisibleQuests();
        String previousId = selectedId;
        visible = next;
        quests.clearItems();
        for (int index = 0; index < visible.size(); index++) {
            QuestDefinition quest = visible.get(index);
            String marker = switch (service.getStatus(quest.id())) {
                case AVAILABLE -> "[ ] ";
                case IN_PROGRESS -> "[~] ";
                case COMPLETED -> "[x] ";
                case HIDDEN -> "";
            };
            String type = quest.main() ? "MAIN" : "SIDE";
            quests.addItem(marker + type + " | " + quest.name(), () -> {
                selectedId = quest.id();
                showDetails(quest);
            });
            if (quest.id().equals(previousId)) quests.setSelectedIndex(index);
        }
        int selected = quests.getSelectedIndex();
        if (selected < 0 && quests.getItemCount() > 0) {
            quests.setSelectedIndex(0);
            selected = 0;
        }
        select(selected);
        root.invalidate();
    }

    private void select(int index) {
        if (index < 0 || index >= visible.size()) {
            selectedId = null;
            details.setText("No quests are available yet.");
            return;
        }
        QuestDefinition quest = visible.get(index);
        selectedId = quest.id();
        showDetails(quest);
    }

    private void showDetails(QuestDefinition quest) {
        QuestService service = QuestService.getInstance();
        StringBuilder text = new StringBuilder();
        text.append(quest.name()).append(" — ")
                .append(service.getStatus(quest.id())).append("\n")
                .append(quest.chapterName()).append(quest.main() ? " | Main progression" : " | Optional side quest")
                .append("\n\n").append(quest.description()).append("\n\nGoals:\n");
        for (int index = 0; index < quest.goals().size(); index++) {
            QuestGoal goal = quest.goals().get(index);
            long progress = service.getProgress(quest.id(), index);
            text.append(service.isObjectiveComplete(quest.id(), index) ? "[x] " : "[ ] ")
                    .append(goal.description())
                    .append("  (").append(progress).append('/').append(goal.required()).append(")\n");
        }
        text.append("\nReward:\n");
        for (String reward : quest.rewards()) {
            text.append("* ").append(QuestService.rewardName(reward)).append('\n');
        }
        if (!quest.prerequisites().isEmpty()) {
            text.append("\nPrerequisites (")
                    .append(quest.prerequisiteMode() == QuestDefinition.PrerequisiteMode.ALL ? "all" : "any")
                    .append("):\n");
            for (String id : quest.prerequisites()) {
                QuestDefinition prerequisite = service.getDefinition(id);
                text.append("* ").append(prerequisite == null ? id : prerequisite.name()).append('\n');
            }
        }
        details.setText(text.toString());
    }
}
