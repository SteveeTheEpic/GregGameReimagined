package de.stevee.greggame.presentation.terminal.panel;

import de.stevee.greggame.domain.quest.QuestCategory;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class QuestPanelTest {
    @Test
    void categoryBrowserStillLetsDeepLinksSelectAQuest() {
        ContentBootstrap.initialize();
        var panel = new QuestPanel();
        var quests = panel.getList();
        assertTrue(quests.getItemAt(0).toString().startsWith("Essentials"));
        quests.getItemAt(0).run();
        assertEquals("← All quest groups", quests.getItemAt(0).toString());
        quests.getItemAt(0).run();
        assertTrue(quests.getItemAt(0).toString().startsWith("Essentials"));
        panel.focusQuest("main.starter-wood");
        assertTrue(quests.getItemAt(quests.getSelectedIndex()).toString().contains("A Place to Begin"));
    }

    @Test
    void supplyContractsAndExtractionAreSeparateFromChemistryAndPower() {
        ContentBootstrap.initialize();
        var service = QuestService.getInstance();
        assertEquals(QuestCategory.CONTRACTS, QuestCategory.of(service.getDefinition("side.ev-supply")));
        assertEquals("Industrial Contracts", QuestCategory.CONTRACTS.title());
        assertEquals(QuestCategory.EXTRACTION, QuestCategory.of(service.getDefinition("side.max-extraction")));
        assertEquals(QuestCategory.MATERIALS, QuestCategory.of(service.getDefinition("side.fluorine-supply")));
        assertEquals(QuestCategory.POWER, QuestCategory.of(service.getDefinition("main.lv-fuel")));
    }
}
