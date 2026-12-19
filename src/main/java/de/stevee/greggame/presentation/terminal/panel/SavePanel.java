package de.stevee.greggame.presentation.terminal.panel;

import de.stevee.greggame.infrastructure.persistence.SaveService;
import de.stevee.greggame.infrastructure.persistence.SaveSlot;
import de.stevee.greggame.presentation.terminal.render.DefaultPanel;
import de.stevee.greggame.presentation.terminal.ui.UI;

import java.io.IOException;
import java.time.ZoneId;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

public final class SavePanel extends DefaultPanel {
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());
    private final SaveService saves = SaveService.getInstance();
    private String selectedSlot;
    private String lastStatus;

    public SavePanel() {
        super("Save Slots");
        refresh();
    }

    public void refresh() {
        clearItems();
        refreshStatus();
        try {
            for (SaveSlot slot : saves.listSlots()) {
                String date = slot.savedAt() == null ? "unknown date" : DATE_FORMAT.format(slot.savedAt());
                String status = slot.isDamaged() ? " [RECOVERY/DAMAGED]" : "";
                addItem("%s — %s — v%d%s".formatted(slot.name(), date, slot.version(), status), () -> {
                    selectedSlot = slot.id();
                    UI ui = UI.getINSTANCE();
                    if (ui != null) ui.logInfo("Selected save slot: " + slot.id()
                            + (slot.isDamaged() ? " (" + slot.issue() + ")" : ""));
                });
            }

        } catch (IOException exception) {
            log("Could not list save slots: " + exception.getMessage());
        }
        addItem("Create new save slot", this::createSlot);
        addItem("Open developer sandbox", this::openDeveloperSandbox);
        addItem("Save current progress to selected slot", this::saveSelected);
        addItem("Load selected slot", this::loadSelected);
        addItem("Delete selected slot", this::deleteSelected);
    }

    private void openDeveloperSandbox() {
        try {
            var result = saves.openDeveloperSave();
            selectedSlot = result.slotId();
            UI ui = UI.getINSTANCE();
            if (ui != null) {
                ui.resetVoltagePreviews();
                ui.refreshAll();
            }
            log("Opened " + result.slotId());
            if (result.offline().applied()) log(result.offline().message().replace('\n', ' '));
            refresh();
        } catch (IOException | IllegalStateException exception) {
            log("Could not open developer save: " + exception.getMessage());
        }
    }

    public void refreshStatus() {
        Instant lastSaved = saves.getLastSavedAt();
        String current = Objects.toString(saves.getCurrentSlot(), "not selected");
        String savedAt = lastSaved == null ? "not saved" : DATE_FORMAT.format(lastSaved);
        String status = "Save Slots — Autosave: %s — Last save: %s".formatted(current, savedAt);
        if (!status.equals(lastStatus)) {
            lastStatus = status;
            setTitle(status);
        }
    }

    private void createSlot() {
        String initialName = "Save-" + DATE_FORMAT.format(java.time.Instant.now()).replaceAll("[^A-Za-z0-9_-]", "-");
        TextInputWindow dialog = new TextInputWindow(UI.gui, UI.gui.getScreen().getTerminalSize(),
                "Create save slot", "Choose a unique save name", initialName, this::createSlot);
        UI.gui.addWindow(dialog);
        UI.gui.moveToTop(dialog);
    }

    private void createSlot(String name) {
        if (name.isBlank()) return;
        try {
            saves.create(name);
            selectedSlot = name;
            log("Created save slot: " + selectedSlot);
            refresh();
        } catch (IOException | RuntimeException exception) {
            log("Could not create save: " + exception.getMessage());
        }
    }

    private void saveSelected() {
        if (requireSelection()) return;
        try {
            saves.save(selectedSlot);
            log("Saved progress to " + selectedSlot);
            refresh();
        } catch (IOException | RuntimeException exception) {
            log("Save failed: " + exception.getMessage());
        }
    }

    private void loadSelected() {
        if (requireSelection()) return;
        String slotToLoad = selectedSlot;
        confirm("Load save", "Replace current unsaved progress with '%s'?".formatted(slotToLoad),
                accepted -> { if (accepted) loadSlot(slotToLoad); });
    }

    private void loadSlot(String slotToLoad) {
        try {
            SaveService.LoadResult result = saves.load(slotToLoad);
            UI ui = UI.getINSTANCE();
            if (ui != null) {
                ui.resetVoltagePreviews();
                ui.refreshAll();
            }
            log(result.recoveredFromBackup()
                    ? "Loaded " + slotToLoad + " from an earlier committed generation; damaged files were preserved"
                    : "Loaded save slot: " + slotToLoad);
            if (result.offline().applied()) log(result.offline().message().replace('\n', ' '));
        } catch (IOException | RuntimeException exception) {
            log("Load failed: " + exception.getMessage());
        }
    }

    private void deleteSelected() {
        if (requireSelection()) return;
        String slotToDelete = selectedSlot;
        confirm("Delete save", "Permanently delete '%s' and all of its recovery generations?".formatted(slotToDelete),
                accepted -> { if (accepted) deleteSlot(slotToDelete); });
    }

    private void deleteSlot(String slotToDelete) {
        try {
            saves.delete(slotToDelete);
            log("Deleted save slot: " + slotToDelete);
            selectedSlot = null;
            refresh();
        } catch (IOException exception) {
            log("Delete failed: " + exception.getMessage());
        }
    }

    private boolean requireSelection() {
        if (selectedSlot != null) return false;
        log("Select a save slot first");
        return true;
    }

    private void confirm(String title, String message, java.util.function.Consumer<Boolean> decision) {
        ConfirmationWindow dialog = new ConfirmationWindow(UI.gui, UI.gui.getScreen().getTerminalSize(),
                title, message, decision);
        UI.gui.addWindow(dialog);
        UI.gui.moveToTop(dialog);
    }

    private void log(String message) {
        UI ui = UI.getINSTANCE();
        if (ui != null) ui.logInfo(message);
    }
}
