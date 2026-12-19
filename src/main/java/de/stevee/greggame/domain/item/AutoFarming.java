package de.stevee.greggame.domain.item;

import de.stevee.greggame.domain.process.GameProcess;
import de.stevee.greggame.domain.process.ProcessState;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.state.GameStateLock;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class AutoFarming {
    private static final Map<Item, Integer> JOBS = new LinkedHashMap<>();
    private static long harvestRevision;

    private AutoFarming() {}

    public static Map<Item, Integer> snapshot() {
        synchronized (GameStateLock.LOCK) {
            return new LinkedHashMap<>(JOBS);
        }
    }

    public static void setActive(Item item, boolean active) {
        synchronized (GameStateLock.LOCK) {
            if (item == null || !item.farmable) throw new IllegalArgumentException("Choose a farmable resource.");
            if (!active) {
                JOBS.remove(item);
            } else if (!JOBS.containsKey(item)) {
                if (!item.hasFarmingTool()) {
                    throw new IllegalStateException("Required Omni Tool tier: " + item.farmingRequirement());
                }
                JOBS.put(item, 0);
            }
        }
    }

    public static List<Job> jobs() {
        synchronized (GameStateLock.LOCK) {
            if (JOBS.isEmpty()) return List.of();
            var tool = Items.highestOmnitoolTier();
            return JOBS.entrySet().stream().map(entry -> new Job(
                    entry.getKey(), entry.getValue(), blockedReason(entry.getKey(), tool),
                    batchSize(entry.getKey(), tool))).toList();
        }
    }

    public static long harvestRevision() {
        synchronized (GameStateLock.LOCK) {
            return harvestRevision;
        }
    }

    public static void restore(Map<Item, Integer> jobs) {
        synchronized (GameStateLock.LOCK) {
            JOBS.clear();
            JOBS.putAll(jobs);
            harvestRevision++;
        }
    }

    public static void tick() {
        synchronized (GameStateLock.LOCK) {
            if (JOBS.isEmpty()) return;
            var tool = Items.highestOmnitoolTier();
            for (var entry : JOBS.entrySet()) {
                Item item = entry.getKey();
                if (blockedReason(item, tool) != null) continue;
                int elapsed = entry.getValue() + 1;
                if (elapsed == GameProcess.TICKS_PER_SECOND) {
                    entry.setValue(0);
                    item.recordHarvest(Math.min(batchSize(item, tool), item.getAvailableOutputCapacity()));
                    harvestRevision++;
                } else {
                    entry.setValue(elapsed);
                }
            }
        }
    }

    private static int batchSize(Item item, Progression.Tier tool) {
        int difference = tool == null ? 0 : tool.ordinal() - item.requiredTier;
        return 1 << Math.clamp(difference / 3, 0, 5);
    }

    private static String blockedReason(Item item, Progression.Tier tool) {
        if (tool == null || tool.ordinal() < item.requiredTier) return "Required Omni Tool tier: " + item.farmingRequirement();
        if (item.getAvailableOutputCapacity() == 0) return "Inventory full";
        return null;
    }

    public record Job(Item item, int elapsedTicks, String blockedReason, int batchSize) {
        public ProcessState state() { return blockedReason == null ? ProcessState.RUNNING : ProcessState.STALLED; }
        public String detail() { return blockedReason == null ? "Collecting " + batchSize + " per second" : blockedReason; }
        public int progressPercent() { return 100 * elapsedTicks / GameProcess.TICKS_PER_SECOND; }
    }
}
