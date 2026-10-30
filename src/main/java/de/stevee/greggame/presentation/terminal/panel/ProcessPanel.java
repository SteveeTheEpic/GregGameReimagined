package de.stevee.greggame.presentation.terminal.panel;

import de.stevee.greggame.domain.crafting.autocrafting.AutoCraftingService;
import de.stevee.greggame.domain.crafting.autocrafting.CraftingPattern;
import de.stevee.greggame.presentation.terminal.render.ProgressPanel;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.process.GameProcess;
import de.stevee.greggame.domain.process.ProcessState;
import de.stevee.greggame.presentation.terminal.ui.UI;
import de.stevee.greggame.infrastructure.network.MultiplayerService;
import de.stevee.greggame.presentation.terminal.component.ProgressList.ProcessRow;

import java.util.HashMap;
import java.util.Map;

public class ProcessPanel extends ProgressPanel {
    private final Map<String, ProcessState> observedStates = new HashMap<>();
    private final Map<String, String> observedRemoteProcesses = new HashMap<>();
    private String lastSnapshot = "";
    private long lastRefreshNanos;

    public ProcessPanel(String title) {
        super(title);
        setSelectionListener(this::updateSelectedActions);
        updateSelectedActions(null);
    }

    public void update() {
        long now = System.nanoTime();
        if (now - lastRefreshNanos < 50_000_000L) return;
        lastRefreshNanos = now;
        MultiplayerService multiplayer = MultiplayerService.getInstance();
        if (multiplayer.isClient()) {
            var remote = multiplayer.getRemoteProcesses();
            setRemoteProcesses(remote);
            UI ui = UI.getINSTANCE();
            Map<String, String> currentRemoteProcesses = new HashMap<>();
            for (var process : remote) {
                String description = "%s x%d on %s".formatted(
                        process.recipeName(), process.parallel(), process.machineId());
                if (process.isPendingConfirmation()) continue;
                currentRemoteProcesses.put(process.id(), description);
                ProcessState previous = observedStates.put(process.id(), process.state());
                if (ui != null && previous == null) {
                    ui.logInfo("Host process active: " + description + " (" + process.state() + ")");
                } else if (ui != null && previous != process.state()) {
                    ui.logInfo("Host process %s: %s — %s".formatted(
                            description, process.state(), process.diagnostic()));
                }
            }
            observedRemoteProcesses.forEach((id, description) -> {
                if (!currentRemoteProcesses.containsKey(id) && ui != null) {
                    ui.logInfo("Host process is no longer active: " + description);
                    observedStates.remove(id);
                }
            });
            observedRemoteProcesses.clear();
            observedRemoteProcesses.putAll(currentRemoteProcesses);
            if (remote.isEmpty()) {
                setStatusMessage("Host activity: no active processes");
            } else {
                String summary = remote.stream().limit(3)
                        .map(process -> "%s x%d — %s (%d%%)".formatted(process.recipeName(),
                                process.parallel(), process.state(),
                                (int) (100d * process.elapsedTicks() / process.durationTicks())))
                        .reduce((left, right) -> left + " | " + right).orElse("");
                setStatusMessage("Processes: " + summary
                        + (remote.size() > 3 ? " | +" + (remote.size() - 3) + " more" : ""));
            }
            return;
        }
        if (!observedRemoteProcesses.isEmpty()) {
            observedRemoteProcesses.clear();
            observedStates.clear();
        }
        var processes = ProcessManager.getInstance().getAll();
        updateAutoCraftingStatus();
        for (GameProcess process : processes) {
            ProcessState state = process.getState();
            ProcessState previous = observedStates.put(process.getId(), state);
            if (previous != null && previous != state) {
                UI ui = UI.getINSTANCE();
                if (ui != null) {
                    ui.logInfo("%s: %s — %s".formatted(
                            process.getRecipeName(), state, process.getDiagnostic()));
                    if (state == ProcessState.COMPLETED || state == ProcessState.FAILED
                            || state == ProcessState.CANCELLED) ui.refreshAll();
                }
            }
        }
        observedStates.keySet().retainAll(processes.stream().map(GameProcess::getId).collect(java.util.stream.Collectors.toSet()));
        String snapshot = processes.stream()
                .map(process -> "%s:%s:%d:%s".formatted(
                        process.getId(), process.getState(), process.getElapsedTicks(), process.getDiagnostic()))
                .reduce((left, right) -> left + "|" + right).orElse("");
        if (!snapshot.equals(lastSnapshot)) {
            lastSnapshot = snapshot;
            setProcesses(processes);
        }
    }

    private void updateSelectedActions(ProcessRow selectedRow) {
        getActions().clearItems();
        if (selectedRow == null) {
            getActions().addItem("Select a process", () -> { });
            return;
        }
        GameProcess localProcess = selectedRow.localProcess();
        if (localProcess != null) {
            if (localProcess.isTerminal()) {
                getActions().addItem("No actions available", () -> { });
            } else {
                getActions().addItem("Cancel %s".formatted(selectedRow.recipeName()), () -> {
                    if (ProcessManager.getInstance().cancel(localProcess)) update();
                });
            }
            return;
        }
        MultiplayerService multiplayer = MultiplayerService.getInstance();
        if (!multiplayer.isClient()) {
            getActions().addItem("No actions available", () -> { });
            return;
        }
        MultiplayerService.RemoteProcess remote = multiplayer.getRemoteProcesses().stream()
                .filter(process -> process.id().equals(selectedRow.getId()))
                .findFirst().orElse(null);
        if (remote == null || remote.isPendingConfirmation()) {
            getActions().addItem("Awaiting host confirmation", () -> { });
        } else if (remote.state() == ProcessState.RUNNING || remote.state() == ProcessState.WAITING
                || remote.state() == ProcessState.STALLED) {
            getActions().addItem("Cancel %s".formatted(remote.recipeName()),
                    () -> multiplayer.requestCancelProcess(remote.id()));
        } else {
            getActions().addItem("No actions available", () -> { });
        }
    }

    private void updateAutoCraftingStatus() {
        var requests = AutoCraftingService.getInstance().getRequests();
        var request = requests.stream().filter(candidate ->
                        candidate.getStatus() == AutoCraftingService.RequestStatus.RUNNING
                                || candidate.getStatus() == AutoCraftingService.RequestStatus.WAITING
                                || candidate.getStatus() == AutoCraftingService.RequestStatus.STALLED)
                .findFirst().orElse(null);
        if (request == null) {
            setStatusMessage("Auto Crafting: no active requests");
            return;
        }
        String patternName = AutoCraftingService.getInstance().getPatterns().stream()
                .filter(pattern -> pattern.getId().equals(request.getPatternId()))
                .map(CraftingPattern::getCustomName).findFirst().orElse("missing pattern");
        setStatusMessage("Auto Crafting: %s -> %s %d/%d | %s | %s".formatted(
                patternName, request.getTargetItemId(), request.getCompletedQuantity(),
                request.getRequestedQuantity(), request.getCurrentStep(), request.getMessage()));
    }
}
