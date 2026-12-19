package de.stevee.greggame.presentation.terminal.window;


import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.domain.quest.QuestTestState;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PanelAvailabilityTest {
    @Test
    void autoCraftingVisibilityRequiresHvAndTheActualTitaniumPatternMatrixItem() {
        ContentBootstrap.initialize();
        int originalQuantity = Items.TitaniumPatternMatrix.getQuantity();
        var originalQuestState = QuestService.getInstance().snapshot();
        var storage = Machines.ENERGY_STORAGE.entrySet().stream()
                .collect(java.util.stream.Collectors.toMap(java.util.Map.Entry::getKey,
                        entry -> entry.getValue().getCount()));
        var generator = Machines.GENERATORS.get(Progression.Tier.HV);
        int originalGenerator = generator.getCount();
        long originalEnergy = Energy.getStored();
        try {
            Machines.ENERGY_STORAGE.values().forEach(machine -> machine.setCount(0));
            QuestService.getInstance().restore(QuestTestState.withMatrixUnlocked());
            Items.TitaniumPatternMatrix.restoreQuantity(1);
            assertFalse(PanelAvailability.isAvailable(Section.AUTOCRAFT));

            generator.setCount(1);
            Machines.ENERGY_STORAGE.get(Progression.Tier.HV).setCount(1);
            assertTrue(PanelAvailability.isAvailable(Section.AUTOCRAFT));
            Items.TitaniumPatternMatrix.restoreQuantity(0);
            assertFalse(PanelAvailability.isAvailable(Section.AUTOCRAFT));
        } finally {
            generator.setCount(originalGenerator);
            storage.forEach((tier, count) -> Machines.ENERGY_STORAGE.get(tier).setCount(count));
            Energy.setStored(originalEnergy);
            Items.TitaniumPatternMatrix.restoreQuantity(originalQuantity);
            QuestService.getInstance().restore(originalQuestState);
        }
    }

    @Test
    void coreNavigationRemainsAvailableWithoutAdvancedProgression() {
        ContentBootstrap.initialize();
        for (Section section : new Section[] {
                Section.FARM, Section.QUESTBOOK, Section.CRAFT, Section.INVENTORY,
                Section.PROCESS, Section.SAVES, Section.QUIT
        }) {
            assertTrue(PanelAvailability.isAvailable(section), section.title());
        }
        assertEquals(PanelAvailability.Status.AVAILABLE, PanelAvailability.status(Section.PROCESS));
    }

    @Test
    void energyPanelDistinguishesUndiscoveredFromTemporarilyEmptyNetworks() {
        ContentBootstrap.initialize();
        long originalEnergy = Energy.getStored();
        var generators = Machines.GENERATORS.entrySet().stream()
                .collect(java.util.stream.Collectors.toMap(java.util.Map.Entry::getKey,
                        entry -> entry.getValue().getCount()));
        var storage = Machines.ENERGY_STORAGE.entrySet().stream()
                .collect(java.util.stream.Collectors.toMap(java.util.Map.Entry::getKey,
                        entry -> entry.getValue().getCount()));
        var originalQuestState = QuestService.getInstance().snapshot();
        try {
            QuestService.getInstance().restore(QuestTestState.through("main.first-generator"));
            Machines.GENERATORS.values().forEach(machine -> machine.setCount(0));
            Machines.ENERGY_STORAGE.values().forEach(machine -> machine.setCount(0));
            Energy.setStored(1);
            assertEquals(PanelAvailability.Status.HIDDEN, PanelAvailability.status(Section.ENERGY));
            Energy.setStored(0);

            Machines.GENERATORS.get(Progression.Tier.ULV).setCount(1);
            assertEquals(PanelAvailability.Status.TEMPORARILY_UNAVAILABLE,
                    PanelAvailability.status(Section.ENERGY));

            Energy.setStored(1);
            assertEquals(PanelAvailability.Status.AVAILABLE, PanelAvailability.status(Section.ENERGY));
        } finally {
            generators.forEach((tier, count) -> Machines.GENERATORS.get(tier).setCount(count));
            storage.forEach((tier, count) -> Machines.ENERGY_STORAGE.get(tier).setCount(count));
            Energy.setStored(originalEnergy);
            QuestService.getInstance().restore(originalQuestState);
        }
    }
}
