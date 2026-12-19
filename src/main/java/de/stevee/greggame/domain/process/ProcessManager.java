package de.stevee.greggame.domain.process;

import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.machine.PassiveProcessing;
import de.stevee.greggame.domain.machine.ProductionStatistics;
import de.stevee.greggame.domain.state.GameStateLock;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

public final class ProcessManager {
    private static final ProcessManager INSTANCE = new ProcessManager();
    private final CopyOnWriteArrayList<GameProcess> active = new CopyOnWriteArrayList<>();
    private final ArrayDeque<GameProcess> history = new ArrayDeque<>();
    private static final int HISTORY_LIMIT = 100;

    private ProcessManager() {}
    public static ProcessManager getInstance() { return INSTANCE; }

    public void add(GameProcess process) {
        synchronized (GameStateLock.LOCK) { active.add(Objects.requireNonNull(process)); }
    }

    public void tick(long elapsedTicks) {
        synchronized (GameStateLock.LOCK) {
            Energy.beginProcessTick();
            for (GameProcess process : active) {
                long energyBefore = process.getEnergyConsumed();
                long elapsedBefore = process.getElapsedTicks();
                process.tick(elapsedTicks);
                ProductionStatistics.recordProcess(process, process.getEnergyConsumed() - energyBefore,
                        process.getElapsedTicks() > elapsedBefore, PassiveProcessing.isAutomatic(process));
                if (process.isTerminal() && active.remove(process)) {
                    synchronized (history) {
                        history.addFirst(process);
                        while (history.size() > HISTORY_LIMIT) history.removeLast();
                    }
                }
            }
        }
    }

    public List<GameProcess> getAll() {
        ArrayList<GameProcess> result = new ArrayList<>(active);
        synchronized (history) { result.addAll(history); }
        return List.copyOf(result);
    }

    public List<GameProcess> getActive() {
        synchronized (GameStateLock.LOCK) { return List.copyOf(active); }
    }

    public void clearHistory() {
        synchronized (history) { history.clear(); }
    }

    public boolean cancel(GameProcess process) {
        synchronized (GameStateLock.LOCK) {
            if (!active.contains(process) || !process.cancel()) return false;
            active.remove(process);
            synchronized (history) {
                history.addFirst(process);
                while (history.size() > HISTORY_LIMIT) history.removeLast();
            }
            return true;
        }
    }

    public void cancelAll() {
        synchronized (GameStateLock.LOCK) {
            for (GameProcess process : active) {
                cancel(process);
            }
        }
    }
}
