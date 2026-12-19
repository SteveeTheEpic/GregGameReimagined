package de.stevee.greggame.android;

import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import de.stevee.greggame.android.GameDashboard.Tone;
import de.stevee.greggame.domain.crafting.autocrafting.AutomationVisibility;
import de.stevee.greggame.domain.quest.QuestDefinition;
import de.stevee.greggame.domain.quest.QuestGoal;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.domain.quest.StoryArchive;
import de.stevee.greggame.domain.quest.QuestService.RewardStatus;
import de.stevee.greggame.domain.quest.QuestService.Status;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Consumer;

import static de.stevee.greggame.android.GameDashboard.percent;
import static de.stevee.greggame.android.GameDashboard.showText;

final class QuestSheet extends SlideUpSheet {
    private final QuestService service = QuestService.getInstance();
    private final QuestDefinition quest;
    private final TextView status;
    private final Button claimButton;
    private final Button storyButton;
    private final List<Objective> objectives = new ArrayList<>();
    private final List<Prerequisite> prerequisites = new ArrayList<>();

    QuestSheet(GameDashboard dashboard, QuestDefinition quest, Function<QuestGoal, GoalAction> actionFor,
               Runnable claimReward, Consumer<StoryArchive.Record> openStory) {
        super(dashboard);
        this.quest = quest;

        var scroll = new ScrollView(getContext());
        var sheet = panel(scroll, quest.name());
        sheet.addView(header("Quest details"));

        var body = dashboard.column();
        body.setPadding(dashboard.dp(20), dashboard.dp(10), dashboard.dp(20), dashboard.dp(24));
        scroll.addView(body);
        sheet.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        add(body, dashboard.text(quest.chapterName() + " · " + questType(quest),
                13, theme.accent(), "sans-serif-medium"), 0);
        var title = dashboard.text(quest.name(), 26, theme.text(), "sans-serif-medium");
        title.setAccessibilityHeading(true);
        add(body, title, 4);
        status = dashboard.text("", 13, theme.text(), "sans-serif-medium");
        add(body, status, 5);
        add(body, dashboard.text(quest.description(), 15, theme.text(), "sans-serif"), 12);

        storyButton = new Button(getContext());
        storyButton.setAllCaps(false);
        storyButton.setTextColor(theme.accent());
        storyButton.setBackgroundTintList(null);
        storyButton.setBackground(dashboard.ripple(theme.raised(), theme.border(), 10));
        storyButton.setOnClickListener(view -> {
            var record = StoryArchive.claimedReward(quest.id());
            if (record != null) {
                dismiss();
                openStory.accept(record);
            }
        });
        add(body, storyButton, 12);

        section(body, "Objectives");
        add(body, dashboard.text(quest.goalMode() == QuestDefinition.GoalMode.ANY
                ? "Complete any objective" : "Complete all objectives", 13, theme.muted(), "sans-serif"), 3);
        for (QuestGoal goal : quest.goals()) {
            var card = dashboard.column();
            card.setBackground(dashboard.shape(theme.raised(), theme.border(), 12));
            card.setPadding(dashboard.dp(12), dashboard.dp(10), dashboard.dp(12), dashboard.dp(10));
            add(card, dashboard.text(goal.description(), 15, theme.text(), "sans-serif-medium"), 0);
            var count = dashboard.text("", 13, theme.muted(), "sans-serif");
            add(card, count, 4);
            var progress = dashboard.bar(theme.accent());
            progress.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            var barParams = new LinearLayout.LayoutParams(-1, dashboard.dp(6));
            barParams.topMargin = dashboard.dp(6);
            card.addView(progress, barParams);
            GoalAction action = actionFor.apply(goal);
            if (action != null) {
                var button = new Button(getContext());
                button.setText(action.label());
                button.setAllCaps(false);
                button.setTextColor(theme.accent());
                button.setBackgroundTintList(null);
                button.setBackground(dashboard.selectionRipple(8));
                button.setOnClickListener(view -> {
                    dismiss();
                    action.run().run();
                });
                var actionParams = new LinearLayout.LayoutParams(-2, dashboard.dp(48));
                actionParams.gravity = Gravity.END;
                card.addView(button, actionParams);
            }
            add(body, card, 8);
            objectives.add(new Objective(count, progress, goal.required()));
        }

        section(body, "Story reward");
        add(body, dashboard.text("Claim the chapter to add both parts to your Story Archive.",
                15, theme.text(), "sans-serif"), 6);
        section(body, "Unlocks on completion");
        quest.rewards().forEach(reward ->
                add(body, dashboard.text(QuestService.rewardName(reward), 15, theme.text(), "sans-serif"), 6));

        for (String id : quest.prerequisites()) {
            QuestDefinition prerequisite = service.getDefinition(id);
            if (prerequisite == null || !AutomationVisibility.showsQuest(prerequisite)) continue;
            if (prerequisites.isEmpty()) {
                section(body, "Prerequisites");
                add(body, dashboard.text(quest.prerequisiteMode() == QuestDefinition.PrerequisiteMode.ANY
                        ? "Complete any of these quests" : "Complete all of these quests",
                        13, theme.muted(), "sans-serif"), 3);
            }
            var requirement = dashboard.text("", 15, theme.text(), "sans-serif");
            add(body, requirement, 6);
            prerequisites.add(new Prerequisite(prerequisite, requirement));
        }

        claimButton = new Button(getContext());
        claimButton.setAllCaps(false);
        claimButton.setBackgroundTintList(null);
        claimButton.setOnClickListener(view -> claimReward.run());
        var claimLayout = new LinearLayout.LayoutParams(-1, dashboard.dp(48));
        claimLayout.setMargins(dashboard.dp(20), dashboard.dp(6), dashboard.dp(20), dashboard.dp(12));
        sheet.addView(claimButton, claimLayout);

        installPanel(sheet);
        refresh();
    }

    String questId() {
        return quest.id();
    }

    void refresh() {
        Status currentStatus = service.getStatus(quest.id());
        showText(status, statusLabel(currentStatus));
        status.setTextColor(statusTone(currentStatus).color(theme));
        var record = StoryArchive.claimedReward(quest.id());
        storyButton.setVisibility(record == null ? View.GONE : View.VISIBLE);
        if (record != null) showText(storyButton, "Read · " + record.title());
        RewardStatus rewardStatus = service.getRewardStatus(quest.id());
        boolean canClaim = rewardStatus == RewardStatus.AVAILABLE;
        claimButton.setVisibility(rewardStatus == RewardStatus.LOCKED ? View.GONE : View.VISIBLE);
        if (claimButton.isEnabled() != canClaim || claimButton.getText().length() == 0) {
            claimButton.setEnabled(canClaim);
            claimButton.setText(canClaim ? "Claim chapter" : "Chapter claimed");
            claimButton.setTextColor(canClaim ? theme.background() : theme.muted());
            claimButton.setBackground(dashboard.ripple(canClaim ? theme.accent() : theme.raised(),
                    canClaim ? theme.accent() : theme.border(), 10));
        }
        for (int index = 0; index < objectives.size(); index++) {
            Objective objective = objectives.get(index);
            long count = service.getProgress(quest.id(), index);
            boolean complete = count >= objective.required();
            String quantity = String.format("%,d / %,d", count, objective.required());
            showText(objective.count(), complete ? "Complete · " + quantity : quantity);
            int color = complete ? theme.ready() : theme.accent();
            objective.count().setTextColor(color);
            if (objective.progress().getProgressTintList().getDefaultColor() != color) {
                objective.progress().setProgressTintList(ColorStateList.valueOf(color));
            }
            objective.progress().setProgress(percent(count, objective.required()) * 10);
        }
        for (Prerequisite prerequisite : prerequisites) {
            boolean complete = service.getStatus(prerequisite.quest().id()) == Status.COMPLETED;
            showText(prerequisite.view(), prerequisite.quest().name() + (complete ? " · Complete" : " · Incomplete"));
            prerequisite.view().setTextColor(complete ? theme.ready() : theme.muted());
        }
    }

    static String questType(QuestDefinition quest) {
        return quest.main() ? "Main quest" : "Side quest";
    }

    static String statusLabel(Status status) {
        return switch (status) {
            case AVAILABLE -> "Available";
            case IN_PROGRESS -> "In progress";
            case COMPLETED -> "Complete";
            case HIDDEN -> "Locked";
        };
    }

    static Tone statusTone(Status status) {
        return switch (status) {
            case AVAILABLE -> Tone.NORMAL;
            case IN_PROGRESS -> Tone.WAITING;
            case COMPLETED -> Tone.READY;
            case HIDDEN -> Tone.BLOCKED;
        };
    }

    private void section(LinearLayout body, String label) {
        var heading = dashboard.text(label, 17, theme.text(), "sans-serif-medium");
        heading.setAccessibilityHeading(true);
        add(body, heading, 18);
    }

    private void add(LinearLayout parent, View child, int topMargin) {
        var params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dashboard.dp(topMargin);
        parent.addView(child, params);
    }

    private record Objective(TextView count, ProgressBar progress, long required) {}
    private record Prerequisite(QuestDefinition quest, TextView view) {}
    record GoalAction(String label, Runnable run) {}
}
