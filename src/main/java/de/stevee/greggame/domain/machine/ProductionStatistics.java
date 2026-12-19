package de.stevee.greggame.domain.machine;

import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.process.GameProcess;
import de.stevee.greggame.domain.process.ProcessState;
import de.stevee.greggame.domain.state.GameStateLock;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Session measurements from committed recipes and actual logistics transfers. */
public final class ProductionStatistics {
    private static Session session = new Session();

    private ProductionStatistics() { }

    public static void reset() {
        synchronized (GameStateLock.LOCK) { session = new Session(); }
    }

    public static <T> T measureSeparately(Supplier<T> operation) {
        synchronized (GameStateLock.LOCK) {
            Session previous = session;
            session = new Session();
            try {
                return operation.get();
            } finally {
                session = previous;
            }
        }
    }

    // Recording methods run on the simulation thread under GameStateLock.
    public static void beginTick() {
        session.ticks++;
    }

    public static void recordProcess(GameProcess process, long energy, boolean advanced, boolean buffered) {
        if (!process.getMachine().isInstance()) return;
        Totals totals = session.totals(process.getMachine());
        totals.lastProcessTick = session.ticks;
        totals.energy += energy;
        if (advanced) totals.running++;
        else if (process.getState() == ProcessState.STALLED) totals.stall(process.getDiagnostic());
        if (process.getState() != ProcessState.COMPLETED) return;
        addItems(totals.produced, process.getOutputs());
        addItems(totals.consumed, process.getInputs());
        if (buffered) {
            addItems(totals.bufferProduced, process.getOutputs());
            addItems(totals.bufferConsumed, process.getInputs());
        }
    }

    static void reportRepeatAttempt(Machine machine, String reason) {
        session.totals(machine).repeatBlocker = reason;
    }

    public static void endTick() {
        for (Machine machine : MachineRegistry.allInstances()) {
            if (machine.getRepeatRecipeId().isEmpty()) continue;
            Totals totals = session.totals(machine);
            if (totals.lastProcessTick != session.ticks && !totals.repeatBlocker.isEmpty()) {
                totals.stall(totals.repeatBlocker);
            }
        }
    }

    static void recordTransfer(String source, String destination, Item item, int amount) {
        session.links.merge(new LinkKey(source, destination, item.id()), (long) amount, Long::sum);
        Machine from = MachineRegistry.instanceById(source);
        Machine to = MachineRegistry.instanceById(destination);
        if (from != null) session.totals(from).sent.merge(item, (long) amount, Long::sum);
        if (to != null) session.totals(to).received.merge(item, (long) amount, Long::sum);
    }

    public static double transferRate(ItemLogistics.LinkSnapshot link) {
        synchronized (GameStateLock.LOCK) {
            long moved = session.links.getOrDefault(new LinkKey(link.sourceId(), link.destinationId(), link.itemId()), 0L);
            return moved / seconds(session.ticks);
        }
    }

    public static Report snapshot() {
        synchronized (GameStateLock.LOCK) {
            List<MachineReport> machines = new ArrayList<>();
            for (Machine machine : MachineRegistry.allInstances()) {
                Totals totals = session.machines.get(machine);
                if (totals == null) continue;
                Map<Item, Double> depletion = new LinkedHashMap<>();
                totals.bufferConsumed.forEach((item, count) -> {
                    long net = count - totals.received.getOrDefault(item, 0L);
                    if (net > 0) depletion.put(item, machine.getItemInputBuffer().quantity(item) / (net / seconds(session.ticks)));
                });
                Map<Item, Double> surplus = new LinkedHashMap<>();
                totals.bufferProduced.forEach((item, count) -> {
                    long net = count - totals.sent.getOrDefault(item, 0L);
                    if (net > 0 && machine.getItemOutputBuffer().quantity(item) > 0) {
                        surplus.put(item, net / seconds(session.ticks));
                    }
                });
                var worst = totals.blockers.entrySet().stream().max(Map.Entry.comparingByValue());
                machines.add(new MachineReport(machine.id(), machine.displayName(), totals.running, totals.stalled,
                        totals.energy, Map.copyOf(totals.produced), Map.copyOf(totals.consumed),
                        worst.map(Map.Entry::getKey).orElse(""), worst.map(Map.Entry::getValue).orElse(0L),
                        Map.copyOf(depletion), Map.copyOf(surplus)));
            }
            return new Report(session.ticks, List.copyOf(machines));
        }
    }

    private static void addItems(Map<Item, Long> totals, Map<Item, Integer> items) {
        items.forEach((item, amount) -> totals.merge(item, amount.longValue(), Long::sum));
    }

    private static double seconds(long ticks) {
        return Math.max(1, ticks) / (double) GameProcess.TICKS_PER_SECOND;
    }

    private static final class Session {
        long ticks;
        final Map<Machine, Totals> machines = new LinkedHashMap<>();
        final Map<LinkKey, Long> links = new LinkedHashMap<>();

        Totals totals(Machine machine) { return machines.computeIfAbsent(machine, ignored -> new Totals()); }
    }

    private static final class Totals {
        long lastProcessTick = -1;
        long running;
        long stalled;
        long energy;
        String repeatBlocker = "";
        final Map<String, Long> blockers = new LinkedHashMap<>();
        final Map<Item, Long> produced = new LinkedHashMap<>();
        final Map<Item, Long> consumed = new LinkedHashMap<>();
        final Map<Item, Long> bufferProduced = new LinkedHashMap<>();
        final Map<Item, Long> bufferConsumed = new LinkedHashMap<>();
        final Map<Item, Long> received = new LinkedHashMap<>();
        final Map<Item, Long> sent = new LinkedHashMap<>();

        void stall(String reason) {
            stalled++;
            blockers.merge(reason, 1L, Long::sum);
        }
    }

    private record LinkKey(String source, String destination, String item) { }

    public record Report(long ticks, List<MachineReport> machines) {
        public double seconds() { return ProductionStatistics.seconds(ticks); }
    }

    public record MachineReport(String id, String name, long running, long stalled, long energy,
                                Map<Item, Long> produced, Map<Item, Long> consumed,
                                String mainBlocker, long blockerTicks, Map<Item, Double> depletionSeconds,
                                Map<Item, Double> surplusPerSecond) { }
}
