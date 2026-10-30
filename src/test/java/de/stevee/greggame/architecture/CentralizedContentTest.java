package de.stevee.greggame.architecture;

import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.quest.QuestDefinition;
import de.stevee.greggame.domain.quest.Quests;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import de.stevee.greggame.domain.crafting.autocrafting.AutoCraftingService;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.infrastructure.persistence.SaveService;
import de.stevee.greggame.application.service.Service;
import de.stevee.greggame.application.service.TutorialService;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class CentralizedContentTest {
    @Test
    void serviceImplementationsShareTheAbstractServicesContract() {
        assertTrue(Modifier.isAbstract(Service.class.getModifiers()));
        for (Class<?> type : Set.of(AutoCraftingService.class, QuestService.class,
                SaveService.class, TutorialService.class)) {
            assertTrue(Service.class.isAssignableFrom(type), type.getSimpleName());
        }
    }

    @Test
    void everyQuestDefinitionHasOneNamedCatalogReference() {
        Set<QuestDefinition> namedDefinitions = Arrays.stream(Quests.class.getDeclaredFields())
                .filter(field -> Modifier.isPublic(field.getModifiers()))
                .filter(field -> Modifier.isStatic(field.getModifiers()))
                .filter(field -> field.getType() == QuestDefinition.class)
                .map(field -> {
                    try {
                        return (QuestDefinition) field.get(null);
                    } catch (IllegalAccessException exception) {
                        throw new AssertionError(exception);
                    }
                })
                .collect(Collectors.toSet());

        assertEquals(Quests.ALL.size(), namedDefinitions.size(),
                "Each catalog quest should be exposed through one named static field");
        assertTrue(Quests.ALL.values().stream().allMatch(namedDefinitions::contains));
        assertSame(Quests.MAIN_STARTER_WOOD, Quests.require("main.starter-wood"));
        assertSame(Items.Motor, Items.ALL.get(Items.Motor.id()));
        assertNotNull(Items.ALL.get(Items.Motor.id()));
    }

    @Test
    void progressionOwnsTierRulesAndQuestServiceUsesTheCatalogInstances() {
        ContentBootstrap.initialize();

        assertSame(Progression.Tier.LV, Progression.getInstance().tier("lv"));
        assertEquals("tier.lv.factory",
                Progression.tierKey(Progression.Tier.LV, "factory"));
        assertEquals(Progression.tierKey(Progression.Tier.LV, "factory"),
                Progression.getInstance().stationFor(Progression.Tier.LV).getOperationUnlockKey());
        assertTrue(Quests.validate().isEmpty());
        assertEquals(List.of("main.ulv-industry"),
                Progression.questRule("main.lv-components").prerequisites());
        assertEquals(QuestDefinition.PrerequisiteMode.ANY,
                Progression.questRule("main.zpm-infrastructure").mode());
        assertEquals(List.of("main.zpm-fuel", "side.naquadah-fuel"),
                Progression.questRule("main.zpm-infrastructure").prerequisites());
        assertSame(Quests.MAIN_STARTER_WOOD,
                QuestService.getInstance().getDefinition("main.starter-wood"));
    }
}
