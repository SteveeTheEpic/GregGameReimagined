package de.stevee.greggame.application.service;

import java.util.List;

public final class TutorialService extends Service {
    private static final TutorialService INSTANCE = new TutorialService();
    private static final List<Step> STEPS = List.of(
            new Step("Welcome", "GregGameReimagined is about gathering materials, crafting components, and building machines."),
            new Step("Navigation", "Use Up/Down to select a panel entry and Enter to open it. Tab moves between focused areas; Escape returns to navigation. Shift+Up/Down skips five entries."),
            new Step("Inventory", "Use Up/Down to browse inventory and Tab to switch between search, inventory, and pinned items. Press P to pin or unpin the selected item."),
            new Step("Crafting", "Use Up/Down to select a recipe and Tab to focus its details, multiplier, and Recipe action. Enter crafts the selected recipe. Ctrl multiplies by 25 and Alt by 8."),
            new Step("Availability", "Green means the selected recipe can start now. Uncolored recipes are unavailable; the information panel explains why."),
            new Step("Machines and processes", "Recipes reserve resources and run through their required machines. Process shows progress, stalled work, and results."),
            new Step("Progression", "Basic hand and primitive crafting lead to the first generator without stored power. Energy management appears when you build it; later machines still enforce their voltage and EU costs."),
            new Step("Saving", "Save Slots manages named saves. The game auto saves and restores the latest valid save when it starts."),
            new Step("Ready", "That is the essential tour. Auto Crafting becomes available after you craft a Titanium Pattern Matrix.")
    );

    private int currentStep;
    private boolean completed;

    private TutorialService() { }

    public static TutorialService getInstance() { return INSTANCE; }
    public List<Step> getSteps() { return STEPS; }
    public synchronized boolean isActive() { return !completed && currentStep < STEPS.size(); }
    public synchronized boolean isCompleted() { return completed; }
    public synchronized int getCurrentStep() { return currentStep; }
    public synchronized Step getStep() {
        if (!isActive()) return null;
        return STEPS.get(currentStep);
    }

    public synchronized void advance() {
        if (!isActive()) return;
        currentStep++;
        if (currentStep >= STEPS.size()) {
            currentStep = STEPS.size();
            completed = true;
        }
    }

    public synchronized void previous() {
        if (isActive()) currentStep = Math.max(0, currentStep - 1);
    }

    public synchronized void skip() {
        currentStep = STEPS.size();
        completed = true;
    }

    public synchronized void restoreSequence(int step, boolean isCompleted) {
        if (step < 0 || step > STEPS.size()) throw new IllegalArgumentException("Invalid tutorial step");
        currentStep = step;
        completed = isCompleted || step == STEPS.size();
        if (completed) currentStep = STEPS.size();
    }

    public record Step(String title, String instruction) { }
}
