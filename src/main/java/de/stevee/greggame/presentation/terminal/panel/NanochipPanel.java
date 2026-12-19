package de.stevee.greggame.presentation.terminal.panel;

import com.googlecode.lanterna.gui2.BorderLayout;
import com.googlecode.lanterna.gui2.Borders;
import com.googlecode.lanterna.gui2.Panel;
import de.stevee.greggame.application.service.GameMessages;
import de.stevee.greggame.application.service.NanochipControls;
import de.stevee.greggame.application.service.NanochipControls.Choice;
import de.stevee.greggame.application.service.PlayerActions;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.NanochipComplex;
import de.stevee.greggame.domain.machine.NanochipComplex.Command;
import de.stevee.greggame.domain.machine.NanochipModule;
import de.stevee.greggame.domain.progression.Progression.Tier;
import de.stevee.greggame.presentation.terminal.component.AccentLabel;
import de.stevee.greggame.presentation.terminal.component.HoverActionListBox;
import de.stevee.greggame.presentation.terminal.ui.UI;

import java.util.List;

final class NanochipPanel extends Panel {
    private Machine machine;
    private final AccentLabel status = new AccentLabel("");
    private final HoverActionListBox actions = new HoverActionListBox();
    private List<NanochipComplex.ModuleView> lastSlots = List.of();
    private boolean atConsole;
    private boolean lastRunning;

    NanochipPanel(Machine machine) {
        super(new BorderLayout());
        this.machine = machine;
        addComponent(status.withBorder(Borders.singleLine("Nanochip controller")), BorderLayout.Location.TOP);
        addComponent(actions.withBorder(Borders.singleLine("Nanochip controls")), BorderLayout.Location.CENTER);
        console();
    }

    void focusDefault() { actions.takeFocus(); }
    void rebind(Machine machine) { this.machine = machine; refresh(); }

    void refresh() {
        var complex = machine.nanochip();
        List<String> overview = complex.overview();
        String summary = overview.get(0) + "   |   " + overview.get(1) + "\n"
                + overview.get(2) + "   |   " + overview.get(3);
        if (!summary.equals(status.getText())) status.setText(summary);
        if (!atConsole) return;
        var slots = complex.slots();
        boolean running = complex.running();
        if (slots.equals(lastSlots) && running == lastRunning) return;
        int selected = Math.max(0, actions.getSelectedIndex());
        lastSlots = slots;
        lastRunning = running;
        actions.clearItems();
        actions.addItem(running ? "Pause all modules" : "Start configured modules",
                () -> apply(new Choice("", Command.TOGGLE_ALL, "", running ? 0 : 1)));
        actions.addItem("Select circuit program", () -> choices(NanochipControls.programs()));
        actions.addItem("Set matrix power share", this::editPower);
        actions.addItem("Inspect vacuum channels", this::showPackets);
        for (var slot : slots) {
            String label = slot.type() == null ? "Empty slot" : slot.type().title();
            actions.addItem((slot.number() + 1) + "  " + label, () -> openSlot(slot.number()));
        }
        actions.setSelectedIndex(selected);
    }

    private void console() {
        atConsole = true;
        lastSlots = List.of();
        refresh();
    }

    private void submenu() {
        atConsole = false;
        actions.clearItems();
        actions.addItem("Back to controller", this::console);
    }

    private void choices(List<Choice> choices) {
        submenu();
        for (Choice choice : choices) actions.addItem(choice.label(), () -> apply(choice));
        actions.setSelectedIndex(0);
    }

    private void openSlot(int index) {
        var slot = machine.nanochip().slots().get(index);
        if (slot.type() == null) {
            choices(NanochipControls.installation(index));
            return;
        }
        submenu();
        actions.addItem(slot.type().title() + " · " + slot.routing(), () -> {});
        actions.addItem(slot.status(), () -> {});
        actions.addItem(slot.enabled() ? "Pause module" : "Enable module", () ->
                apply(new Choice("", Command.TOGGLE_SLOT, Boolean.toString(!slot.enabled()), index)));
        actions.addItem("Input · " + NanochipComplex.COLORS.get(slot.input()),
                () -> choices(NanochipControls.channels(index, Command.INPUT)));
        actions.addItem((slot.type() == NanochipModule.SPLITTER ? "Set route · " + slot.filter() + " → " : "Output · ")
                        + NanochipComplex.COLORS.get(slot.output()),
                () -> choices(NanochipControls.channels(index, Command.OUTPUT)));
        if (slot.type() == NanochipModule.SPLITTER) {
            actions.addItem("Filter · " + slot.filter(), () -> choices(NanochipControls.filters(index)));
            actions.addItem("Remove " + slot.filter() + " route", () ->
                    apply(new Choice("", Command.REMOVE_RULE, "", index)));
        }
        if (slot.matrixTier() != null && slot.matrixTier() != Tier.MAX) {
            Tier next = Tier.values()[slot.matrixTier().ordinal() + 1];
            actions.addItem("Upgrade matrix casings to " + next.getVoltage() + " · 8 casings", () ->
                    apply(new Choice("", Command.UPGRADE_MATRIX, "", index)));
        }
        actions.addItem("Remove module", () -> apply(new Choice("", Command.REMOVE, "", index)));
        actions.setSelectedIndex(0);
    }

    private void showPackets() {
        submenu();
        var lines = machine.nanochip().vacuumLines();
        if (lines.isEmpty()) actions.addItem("No buffered packets", () -> {});
        else for (String line : lines) actions.addItem(line, () -> {});
    }

    private void editPower() {
        if (UI.gui == null) return;
        var dialog = new TextInputWindow(UI.gui, UI.gui.getScreen().getTerminalSize(), "Matrix power share",
                "Enter a percentage from 1 to 99", Integer.toString(machine.nanochip().matrixShare()), input -> {
            try {
                apply(new Choice("", Command.POWER, "", Integer.parseInt(input.trim())));
            } catch (NumberFormatException error) {
                GameMessages.publish("Enter a percentage from 1 to 99.");
            }
        });
        UI.gui.addWindow(dialog);
    }

    private void apply(Choice choice) {
        try {
            PlayerActions.configureNanochip(machine, choice.command(), choice.argument(), choice.value());
            console();
        } catch (IllegalArgumentException | IllegalStateException error) {
            GameMessages.publish(error.getMessage());
        }
    }
}
