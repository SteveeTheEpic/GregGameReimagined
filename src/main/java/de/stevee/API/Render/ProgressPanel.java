package de.stevee.API.Render;

import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.*;
import de.stevee.API.Process.GameProcess;
import de.stevee.API.Network.MultiplayerService;
import de.stevee.API.Render.UI.Component.ProgressList;
import de.stevee.API.Render.UI.Component.HoverActionListBox;

import java.util.List;
import java.util.ArrayList;
import java.util.function.Consumer;

public class ProgressPanel {
    private final Panel root;
    private final ProgressList list;
    private final TextBox details;
    private final HoverActionListBox actions;
    private final Label status = new Label("");
    private Consumer<ProgressList.ProcessRow> selectionListener = ignored -> { };

    public ProgressPanel(String title) {
        root = new Panel(new BorderLayout());
        Panel header = new Panel(new LinearLayout(Direction.VERTICAL));
        Label titleLabel = new Label(title);
        titleLabel.setForegroundColor(com.googlecode.lanterna.TextColor.ANSI.CYAN_BRIGHT);
        header.addComponent(titleLabel);
        header.addComponent(status);
        list = new ProgressList();
        root.addComponent(header.withBorder(Borders.singleLine()), BorderLayout.Location.TOP);
        details = new TextBox(new TerminalSize(30, 5), "", TextBox.Style.MULTI_LINE);
        details.setReadOnly(true);
        details.setVerticalFocusSwitching(false);
        details.setHorizontalFocusSwitching(false);
        actions = new HoverActionListBox();
        Panel detailPanel = new Panel(new BorderLayout());
        detailPanel.addComponent(details, BorderLayout.Location.CENTER);
        detailPanel.addComponent(actions.withBorder(Borders.singleLine("Actions")), BorderLayout.Location.BOTTOM);
        root.addComponent(list.withBorder(Borders.singleLine("Activity")), BorderLayout.Location.CENTER);
        root.addComponent(detailPanel.withBorder(Borders.singleLine("Selected process")), BorderLayout.Location.BOTTOM);
        list.setSelectionListener(row -> {
            showDetails(row);
            selectionListener.accept(row);
        });
        showDetails(null);
    }

    public Panel getRoot() { return root; }
    public void focusDefault() { list.takeFocus(); }
    public ProgressList getList() { return list; }
    public HoverActionListBox getActions() { return actions; }
    public String getDetailsText() { return details.getText(); }
    public void setSelectionListener(Consumer<ProgressList.ProcessRow> listener) {
        selectionListener = listener == null ? ignored -> { } : listener;
    }
    public void setProcesses(List<GameProcess> processes) { list.setProcesses(processes); }
    public void setRemoteProcesses(List<MultiplayerService.RemoteProcess> processes) {
        list.setRows(processes.stream().map(process -> ProgressList.ProcessRow.remote(
                process.id(), process.machineId(), process.recipeName(), process.state(),
                process.elapsedTicks(), process.durationTicks(), process.parallel(),
                process.diagnostic())).toList());
    }
    public void setStatusMessage(String message) {
        String value = message == null ? "" : message;
        if (!status.getText().equals(value)) {
            status.setText(value);
            root.invalidate();
        }
    }

    private void showDetails(ProgressList.ProcessRow row) {
        GameProcess process = row == null ? null : row.localProcess();
        if (process == null) {
            details.setText(row == null ? "No process selected."
                    : "%s | %s x%d\nState: %s — %s\nProgress: %d%% (%d / %d ticks)\nRemaining: %d ticks (%s)"
                    .formatted(row.machineName(), row.recipeName(), row.parallel(),
                            row.state(), row.diagnostic(),
                            row.progressPercent(), row.elapsedTicks(), row.durationTicks(), row.remainingTicks(),
                            formatTicks(row.remainingTicks())));
            return;
        }
        String inputs = process.getInputs().entrySet().stream()
                .map(entry -> "%s x%d".formatted(entry.getKey().name, entry.getValue()))
                .reduce((a, b) -> a + ", " + b).orElse("");
        String outputs = process.getOutputs().entrySet().stream()
                .map(entry -> "%s x%d".formatted(entry.getKey().name, entry.getValue()))
                .reduce((a, b) -> a + ", " + b).orElse("");
        String fluidInputs = process.getFluidInputs().entrySet().stream()
                .map(entry -> "%s %d mB".formatted(entry.getKey().displayName(), entry.getValue()))
                .reduce((a, b) -> a + ", " + b).orElse("");
        String fluidOutputs = process.getFluidOutputs().entrySet().stream()
                .map(entry -> "%s %d mB".formatted(entry.getKey().displayName(), entry.getValue()))
                .reduce((a, b) -> a + ", " + b).orElse("");
        List<String> lines = new ArrayList<>();
        lines.add("%s | %s".formatted(process.getMachine().getName(), process.getRecipeName()));
        lines.add("State: %s — %s".formatted(process.getState(), process.getDiagnostic()));
        lines.add("Progress: %d%% (%d / %d ticks)".formatted(process.getProgressPercent(),
                process.getElapsedTicks(), process.getDurationTicks()));
        lines.add("Remaining: %d ticks (%s)".formatted(process.getRemainingTicks(),
                formatTicks(process.getRemainingTicks())));
        if (process.getEnergy() > 0) {
            lines.add("Power: %d EU | %d parallel".formatted(process.getEnergy(), process.getParallel()));
        } else {
            lines.add("Parallel: %d".formatted(process.getParallel()));
        }
        if (!inputs.isBlank()) lines.add("Input: " + inputs);
        if (!outputs.isBlank()) lines.add("Output: " + outputs);
        if (!fluidInputs.isBlank()) lines.add("Fluid input: " + fluidInputs);
        if (!fluidOutputs.isBlank()) lines.add("Fluid output: " + fluidOutputs);
        details.setText(String.join("\n", lines));
    }

    private static String formatTicks(long ticks) {
        return "%.1f s".formatted(ticks / (double) GameProcess.TICKS_PER_SECOND);
    }
}
