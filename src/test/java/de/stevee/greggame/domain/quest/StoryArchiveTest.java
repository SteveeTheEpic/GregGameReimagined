package de.stevee.greggame.domain.quest;

import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class StoryArchiveTest {
    @Test
    void recordsFollowCurrentWorldProgressIncludingExistingSaves() {
        ContentBootstrap.initialize();
        var quests = QuestService.getInstance();
        var before = quests.snapshot();
        try {
            quests.restore(new QuestService.ProgressSnapshot(Set.of(), java.util.Map.of(), Set.of(), Set.of()));
            assertTrue(availableIds().isEmpty());
            assertNull(StoryArchive.claimedReward("main.workshop"));

            var earlyGame = QuestTestState.through("main.first-generator");
            quests.restore(earlyGame);
            assertTrue(availableIds().isEmpty(), "Completion alone does not grant archive chapters");
            restoreClaims(earlyGame, Set.of("main.starter-wood", "main.workshop", "main.first-generator"));
            assertEquals(Set.of("last-shift", "cold-workshop", "first-current"), availableIds());
            assertFalse(availableIds().contains("eye"));
            assertEquals("first-current", StoryArchive.claimedReward("main.first-generator").id());

            var endgame = QuestTestState.through("side.stargate-activation");
            restoreClaims(endgame, Set.of("side.stargate-assembly"));
            assertTrue(availableIds().contains("aperture"));
            assertFalse(availableIds().contains("return"));
            restoreClaims(endgame, Set.of("side.stargate-assembly", "side.stargate-activation"));
            assertTrue(availableIds().contains("return"));

            quests.restore(new QuestService.ProgressSnapshot(Set.of(), java.util.Map.of(), Set.of(), Set.of()));
            assertTrue(availableIds().isEmpty());
        } finally {
            quests.restore(before);
        }
    }

    @Test
    void claimingTheStarterRewardGrantsBothPartsOfTheFirstChapterOnce() {
        ContentBootstrap.initialize();
        var quests = QuestService.getInstance();
        var before = quests.snapshot();
        String questId = "main.starter-wood";
        try {
            quests.restore(QuestTestState.through(questId));
            assertTrue(quests.claimReward(questId));
            assertFalse(quests.claimReward(questId));
            assertEquals(Set.of("last-shift"), availableIds());
            var parts = StoryArchive.claimedReward(questId).subchapters();
            assertEquals(2, parts.size());
            assertTrue(parts.getFirst().text().startsWith(
                    "In the late 21st century, Earth’s industrial civilization collapsed—not in fire, but in silence."));
        } finally {
            quests.restore(before);
        }
    }

    @Test
    void everyRecordCanBeRevealedByCampaignQuests() {
        ContentBootstrap.initialize();
        var questIds = QuestService.getInstance().getDefinitions().stream()
                .map(QuestDefinition::id).collect(Collectors.toSet());
        var archive = StoryArchive.available(questIds);
        assertEquals(questIds.size(), archive.size());
        assertEquals(questIds, archive.stream().map(StoryArchive.Record::milestone).collect(Collectors.toSet()));
        assertEquals(archive.size(), archive.stream().map(StoryArchive.Record::id).distinct().count());
        assertTrue(archive.stream().allMatch(record -> record.subchapters().size() == 2
                && record.subchapters().stream().noneMatch(part -> part.title().isBlank() || part.text().isBlank())));
        assertEquals("last-shift", archive.getFirst().id());
        assertEquals("return", archive.get(12).id());
    }

    private static Set<String> availableIds() {
        return StoryArchive.available().stream().map(StoryArchive.Record::id).collect(Collectors.toSet());
    }

    private static void restoreClaims(QuestService.ProgressSnapshot progress, Set<String> claimed) {
        QuestService.getInstance().restore(new QuestService.ProgressSnapshot(
                progress.completed(), progress.progress(), progress.unlocked(), claimed));
    }
}
