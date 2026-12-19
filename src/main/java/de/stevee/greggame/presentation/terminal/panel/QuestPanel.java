package de.stevee.greggame.presentation.terminal.panel;

import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.TerminalTextUtils;
import com.googlecode.lanterna.gui2.*;
import de.stevee.greggame.application.service.PlayerActions;
import de.stevee.greggame.domain.quest.Achievements;
import de.stevee.greggame.domain.quest.QuestCategory;
import de.stevee.greggame.domain.quest.QuestDefinition;
import de.stevee.greggame.domain.quest.QuestGoal;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.domain.quest.QuestService.RewardStatus;
import de.stevee.greggame.domain.quest.StoryArchive;
import de.stevee.greggame.presentation.terminal.component.HoverActionListBox;
import lombok.Getter;

import java.util.ArrayList;
import java.util.List;
import java.util.EnumMap;

public final class QuestPanel {
    @Getter
    private final Panel root = new Panel(new BorderLayout());
    private final HoverActionListBox quests = new HoverActionListBox();
    private final TextBox details = new TextBox(new TerminalSize(40, 12), "", TextBox.Style.MULTI_LINE);
    private final Button claim = new Button("Claim chapter", this::claimReward);
    private final Button mode = new Button("Achievements", this::toggleMode);
    private final Button archive = new Button("Story Archive", this::toggleArchive);
    private List<Entry> entries = List.of();
    private View view = View.QUESTS;
    private String achievementCount = "";
    private String selectedId;
    private String selectedRecord;
    private QuestCategory selectedCategory;
    private long lastRefreshNanos;

    public QuestPanel() {
        details.setReadOnly(true);
        details.setVerticalFocusSwitching(false);
        details.setHorizontalFocusSwitching(false);
        quests.addListener(this::select);
        root.addComponent(quests.withBorder(Borders.singleLine("Questbook")),
                BorderLayout.Location.LEFT);
        root.addComponent(details.withBorder(Borders.singleLine("Quest details | Tab switches focus")),
                BorderLayout.Location.CENTER);
        var actions = new Panel(new LinearLayout(Direction.HORIZONTAL));
        actions.addComponent(claim);
        actions.addComponent(mode);
        actions.addComponent(archive);
        root.addComponent(actions, BorderLayout.Location.BOTTOM);
        refresh();
    }

    public HoverActionListBox getList() { return quests; }
    public void focusDefault() { quests.takeFocus(); }

    public void focusQuest(String questId) {
        view = View.QUESTS;
        QuestDefinition quest = QuestService.getInstance().getDefinition(questId);
        selectedCategory = quest == null ? null : QuestCategory.of(quest);
        selectedId = questId;
        refreshNow();
        for (int index = 0; index < entries.size(); index++) {
            if (entries.get(index).quest() == null || !entries.get(index).quest().id().equals(questId)) continue;
            quests.setSelectedIndex(index);
            select(index);
            break;
        }
        quests.takeFocus();
    }

    public void toggleFocus() {
        if (quests.isFocused()) details.takeFocus();
        else if (details.isFocused()) {
            if (claim.isEnabled()) claim.takeFocus();
            else mode.takeFocus();
        } else if (claim.isFocused()) mode.takeFocus();
        else if (mode.isFocused()) archive.takeFocus();
        else quests.takeFocus();
    }

    private void toggleMode() {
        showView(view == View.ACHIEVEMENTS ? View.QUESTS : View.ACHIEVEMENTS);
    }

    private void toggleArchive() {
        showView(view == View.ARCHIVE ? View.QUESTS : View.ARCHIVE);
    }

    private void showView(View next) {
        view = next;
        refreshNow();
        quests.takeFocus();
    }

    public void refresh() {
        long now = System.nanoTime();
        if (now - lastRefreshNanos < 250_000_000L) return;
        refreshNow();
    }

    public void refreshNow() {
        lastRefreshNanos = System.nanoTime();
        QuestService service = QuestService.getInstance();
        var next = new ArrayList<Entry>();
        String modeLabel = view == View.ACHIEVEMENTS ? "Quests" : "Achievements";
        if (!modeLabel.equals(mode.getLabel())) mode.setLabel(modeLabel);
        var records = StoryArchive.available();
        String archiveLabel = view == View.ARCHIVE ? "Quests" : "Story Archive (" + records.size() + ")";
        if (!archiveLabel.equals(archive.getLabel())) archive.setLabel(archiveLabel);
        if (view == View.ARCHIVE) {
            for (var record : records) next.add(new Entry(null, null, record.title(), record));
        } else if (view == View.ACHIEVEMENTS) {
            var achievements = Achievements.visible();
            long earned = 0;
            for (var achievement : achievements) {
                boolean complete = achievement.earned();
                if (complete) earned++;
                next.add(new Entry(achievement.milestone(), null, (complete ? "[x] " : "[ ] ") + achievement.name()));
            }
            achievementCount = "Achievements earned  " + earned + "/" + achievements.size();
        } else {
            addQuestEntries(service, next);
        }
        if (!entries.equals(next)) {
            entries = List.copyOf(next);
            quests.clearItems();
            for (int index = 0; index < entries.size(); index++) {
                Entry entry = entries.get(index);
                QuestDefinition quest = entry.quest();
                quests.addItem(entry.label(), () -> {
                    if (entry.record() != null) {
                        showRecord(entry.record());
                        details.takeFocus();
                    } else if (quest == null) {
                        selectedCategory = entry.category();
                        selectedId = null;
                        refreshNow();
                    } else {
                        selectedId = quest.id();
                        showDetails(quest);
                    }
                });
                if (quest != null && quest.id().equals(selectedId)
                        || entry.record() != null && entry.record().id().equals(selectedRecord)) {
                    quests.setSelectedIndex(index);
                }
            }
        }
        int selected = quests.getSelectedIndex();
        if (selected < 0 && quests.getItemCount() > 0) {
            quests.setSelectedIndex(0);
            selected = 0;
        }
        select(selected);
        root.invalidate();
    }

    private void addQuestEntries(QuestService service, List<Entry> entries) {
        var categories = new EnumMap<QuestCategory, List<QuestDefinition>>(QuestCategory.class);
        for (QuestDefinition quest : service.getVisibleQuests()) {
            categories.computeIfAbsent(QuestCategory.of(quest), ignored -> new ArrayList<>()).add(quest);
        }
        if (selectedCategory != null && !categories.containsKey(selectedCategory)) selectedCategory = null;
        if (selectedCategory == null) {
            categories.forEach((category, inCategory) -> {
                long ready = inCategory.stream()
                        .filter(quest -> service.getRewardStatus(quest.id()) == RewardStatus.AVAILABLE).count();
                entries.add(new Entry(null, category, "%s (%d)%s".formatted(category.title(), inCategory.size(),
                        ready == 0 ? "" : " · " + ready + " ready")));
            });
            return;
        }
        entries.add(new Entry(null, null, "← All quest groups"));
        for (QuestDefinition quest : categories.get(selectedCategory)) {
            String marker = switch (service.getStatus(quest.id())) {
                case AVAILABLE, HIDDEN -> "[ ] ";
                case IN_PROGRESS -> "[~] ";
                case COMPLETED -> service.getRewardStatus(quest.id()) == RewardStatus.AVAILABLE ? "[!] " : "[x] ";
            };
            entries.add(new Entry(quest, selectedCategory,
                    marker + (quest.main() ? "MAIN" : "SIDE") + " | " + quest.name()));
        }
    }

    private void select(int index) {
        if (index < 0 || index >= entries.size()) {
            selectedId = null;
            claim.setEnabled(false);
            details.setText(view == View.ARCHIVE ? "Claim the chapter from A Place to Begin to open the Story Archive."
                    : "No quests are available yet.");
            return;
        }
        Entry entry = entries.get(index);
        if (entry.record() != null) {
            showRecord(entry.record());
            return;
        }
        QuestDefinition quest = entry.quest();
        if (quest == null) {
            selectedId = null;
            claim.setEnabled(false);
            details.setText(entry.category() == null ? selectedCategory.title() + "\nOpen a quest for its objectives and rewards."
                    : entry.label() + "\nOpen this group to browse its quests.");
            return;
        }
        selectedId = quest.id();
        showDetails(quest);
    }

    private void showRecord(StoryArchive.Record record) {
        selectedId = null;
        selectedRecord = record.id();
        claim.setEnabled(false);
        var text = new StringBuilder(record.title()).append('\n').append(record.source());
        for (var subchapter : record.subchapters()) {
            text.append("\n\n").append(subchapter.title()).append("\n\n").append(subchapter.text().strip());
        }
        String wrapped = String.join("\n", TerminalTextUtils.getWordWrappedText(38, text.toString().split("\n", -1)));
        if (!wrapped.equals(details.getText())) {
            details.setText(wrapped);
            details.setCaretPosition(0, 0);
        }
    }

    private void showDetails(QuestDefinition quest) {
        QuestService service = QuestService.getInstance();
        var rewardStatus = service.getRewardStatus(quest.id());
        claim.setEnabled(rewardStatus == RewardStatus.AVAILABLE);
        StringBuilder text = new StringBuilder();
        if (view == View.ACHIEVEMENTS) text.append(achievementCount).append("\n\n");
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
        var record = StoryArchive.claimedReward(quest.id());
        text.append("\nStory reward\n").append(switch (rewardStatus) {
            case LOCKED -> "Complete the quest to claim its story chapter.";
            case AVAILABLE -> "Story chapter ready to claim.";
            case CLAIMED -> record.title() + " · " + record.subchapters().size() + " subchapters in Story Archive";
        }).append('\n');
        text.append("\nUnlocks on completion:\n");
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

    private void claimReward() {
        if (selectedId == null) return;
        PlayerActions.claimQuestReward(selectedId);
        refreshNow();
        if (!claim.isEnabled()) quests.takeFocus();
    }

    private enum View { QUESTS, ACHIEVEMENTS, ARCHIVE }

    private record Entry(QuestDefinition quest, QuestCategory category, String label, StoryArchive.Record record) {
        private Entry(QuestDefinition quest, QuestCategory category, String label) {
            this(quest, category, label, null);
        }
    }
}
