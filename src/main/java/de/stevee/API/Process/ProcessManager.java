package de.stevee.API.Process;

import de.stevee.API.Energy.Energy;
import de.stevee.API.State.GameStateLock;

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
                process.tick(elapsedTicks);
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

    public int cancelAll() {
        synchronized (GameStateLock.LOCK) {
            int cancelled = 0;
            for (GameProcess process : active) {
                if (cancel(process)) cancelled++;
            }
            return cancelled;
        }
    }
}
