package de.stevee.greggame.application.service;

import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.domain.quest.QuestTestState;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VoltageTierPreviewsTest {
    @Test
    void previewWaitsForFactoryCompletionAndOnlyAppearsOnce() {
        ContentBootstrap.initialize();
        var quests = QuestService.getInstance();
        var original = quests.snapshot();
        try {
            var previews = new VoltageTierPreviews();
            quests.restore(QuestTestState.through("main.ulv-industry"));
            previews.observe(false);
            assertNull(previews.poll(), "Past tiers should not pop up when a world opens");

            quests.restore(QuestTestState.through("main.lv-infrastructure"));
            previews.observe(false);
            assertNull(previews.poll(), "Bringing the grid online is not the final factory milestone");

            quests.restore(QuestTestState.through("main.lv-factory"));
            previews.observe(false);
            var preview = previews.poll();
            assertNotNull(preview);
            assertEquals("main.mv-components", preview.questId());
            assertTrue(preview.message().contains("Aluminium Casing"));
            assertTrue(preview.message().contains("Industrial Assembler"));
            previews.observe(false);
            assertNull(previews.poll());
        } finally {
            quests.restore(original);
        }
    }

    @Test
    void joiningBaselinesTheHostAndMaxCompletionPointsToTheStargateRoute() {
        ContentBootstrap.initialize();
        var quests = QuestService.getInstance();
        var original = quests.snapshot();
        try {
            var previews = new VoltageTierPreviews();
            quests.restore(QuestTestState.through("main.ulv-industry"));
            previews.observe(false);
            quests.restore(QuestTestState.through("main.max-infrastructure"));
            previews.observe(true);
            assertNull(previews.poll(), "Joining a host must not replay the host's past milestones");

            quests.restore(QuestTestState.through("main.max-factory"));
            previews.observe(true);
            var preview = previews.poll();
            assertNotNull(preview);
            assertEquals("side.max-extraction", preview.questId());
            assertTrue(preview.title().contains("Stargate Project"));
            assertNull(previews.poll());

            previews.reset();
            previews.observe(false);
            assertNull(previews.poll(), "Returning to a local world establishes a new baseline");
        } finally {
            quests.restore(original);
        }
    }
}
