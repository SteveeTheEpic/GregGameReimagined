package de.stevee.greggame.application.service;

import de.stevee.greggame.application.service.TutorialService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TutorialServiceTest {
    private final TutorialService tutorial = TutorialService.getInstance();

    @AfterEach
    void restoreFreshTutorial() {
        tutorial.restoreSequence(0, false);
    }

    @Test
    void advancesLinearlyAndOnlyFinishesAfterTheFinalStep() {
        tutorial.restoreSequence(0, false);
        assertTrue(tutorial.isActive());
        tutorial.previous();
        assertEquals(0, tutorial.getCurrentStep());

        int stepCount = tutorial.getSteps().size();
        for (int i = 0; i < stepCount - 1; i++) tutorial.advance();
        assertTrue(tutorial.isActive());
        assertEquals(stepCount - 1, tutorial.getCurrentStep());
        tutorial.advance();
        assertTrue(tutorial.isCompleted());
        assertFalse(tutorial.isActive());
    }

    @Test
    void partiallyCompletedTutorialRestoresAtTheSavedStep() {
        tutorial.restoreSequence(4, false);
        assertTrue(tutorial.isActive());
        assertEquals(4, tutorial.getCurrentStep());
        tutorial.advance();
        assertEquals(5, tutorial.getCurrentStep());

        tutorial.restoreSequence(tutorial.getCurrentStep(), tutorial.isCompleted());
        assertEquals(5, tutorial.getCurrentStep());
        assertTrue(tutorial.isActive());
    }

    @Test
    void skippingTutorialDismissesItAndPersistsAsCompleted() {
        tutorial.restoreSequence(0, false);
        tutorial.skip();
        assertTrue(tutorial.isCompleted());
        assertFalse(tutorial.isActive());
        assertEquals(tutorial.getSteps().size(), tutorial.getCurrentStep());
    }
}
