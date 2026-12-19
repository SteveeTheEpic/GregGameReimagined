package de.stevee.greggame.application.scheduler;

import de.stevee.greggame.application.service.GameMessages;
import de.stevee.greggame.domain.crafting.autocrafting.AutoCraftingService;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.item.AutoFarming;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.MachineRegistry;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.machine.ItemLogistics;
import de.stevee.greggame.domain.machine.ProductionStatistics;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.state.GameStateLock;
import de.stevee.greggame.infrastructure.network.MultiplayerService;

import java.math.BigInteger;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class OfflineProgress {
    private static final Duration MIN_AWAY = Duration.ofSeconds(5);
    private static final Duration MAX_AWAY = Duration.ofMinutes(30);
    private static final long REPLAY_BUDGET_NANOS = TimeUnit.MILLISECONDS.toNanos(1_500);
    public static final Result NONE = new Result(0, "");

    private OfflineProgress() { }

    public static Result replay(Instant since, Instant now, Runnable settle) {
        Duration away = Duration.between(since, now);
        if (away.compareTo(MIN_AWAY) < 0) return NONE;
        synchronized (GameStateLock.LOCK) {
            if (MultiplayerService.getInstance().getMode() != MultiplayerService.Mode.LOCAL
                    || !hasWork()) return NONE;
            Duration covered = away.compareTo(MAX_AWAY) > 0 ? MAX_AWAY : away;
            long requestedTicks = covered.toMillis() / GameTick.INTERVAL_MILLIS;
            return GameMessages.withoutNotifications(() ->
                    ProductionStatistics.measureSeparately(() -> simulate(requestedTicks, settle)));
        }
    }

    private static boolean hasWork() {
        return !ItemLogistics.snapshot().isEmpty() || !AutoFarming.snapshot().isEmpty()
                || !ProcessManager.getInstance().getActive().isEmpty()
                || AutoCraftingService.getInstance().hasPendingWork()
                || MachineRegistry.allInstances().stream().anyMatch(machine -> machine.isAvailable()
                        && (machine.isGenerator() || !machine.getRepeatRecipeId().isEmpty()
                        || !machine.getSteamSourceId().isEmpty()
                        || machine.getDefinition() == Machines.NANOCHIP_ASSEMBLY_COMPLEX
                        && machine.nanochip().running()));
    }

    private static Result simulate(long requestedTicks, Runnable settle) {
        Map<Item, Integer> before = new LinkedHashMap<>();
        for (Item item : Items.Items_List) before.put(item, item.getQuantity());
        BigInteger startingEnergy = Energy.getStoredExact();
        long start = System.nanoTime();
        long ticks = 0;
        do {
            GameTick.simulate();
            ticks++;
        } while (ticks < requestedTicks && System.nanoTime() - start < REPLAY_BUDGET_NANOS);
        settle.run();
        String gains = before.entrySet().stream()
                .map(entry -> new Gain(entry.getKey(), entry.getKey().getQuantity() - entry.getValue()))
                .filter(gain -> gain.quantity() > 0)
                .sorted(Comparator.comparingInt(Gain::quantity).reversed())
                .limit(3)
                .map(gain -> "+%,d %s".formatted(gain.quantity(), gain.item().displayName()))
                .collect(java.util.stream.Collectors.joining(", "));
        BigInteger addedEnergy = Energy.getStoredExact().subtract(startingEnergy);
        if (addedEnergy.signum() > 0) {
            gains = gains.isEmpty() ? "+%,d EU".formatted(addedEnergy)
                    : gains + ", +%,d EU".formatted(addedEnergy);
        }
        var report = ProductionStatistics.snapshot();
        Map<Item, Long> produced = new LinkedHashMap<>();
        report.machines().forEach(machine ->
                machine.produced().forEach((item, amount) -> produced.merge(item, amount, Long::sum)));
        String production = produced.entrySet().stream()
                .sorted(Map.Entry.<Item, Long>comparingByValue().reversed().thenComparing(entry -> entry.getKey().id()))
                .limit(3)
                .map(entry -> "%,d %s".formatted(entry.getValue(), entry.getKey().displayName()))
                .collect(java.util.stream.Collectors.joining(", "));
        if (!production.isEmpty()) gains = append(gains, "Machine output · " + production);
        long stalledTicks = report.machines().stream().mapToLong(ProductionStatistics.MachineReport::stalled).sum();
        if (stalledTicks > 0) {
            gains = append(gains, "%.1f machine-seconds stalled".formatted(
                    stalledTicks * GameTick.INTERVAL_MILLIS / 1_000.0));
            var worst = report.machines().stream()
                    .max(Comparator.comparingLong(ProductionStatistics.MachineReport::blockerTicks)).orElseThrow();
            gains = append(gains, worst.name() + " · " + worst.mainBlocker());
        }
        return new Result(ticks * GameTick.INTERVAL_MILLIS, gains);
    }

    private static String append(String existing, String line) {
        return existing.isEmpty() ? line : existing + "\n" + line;
    }

    private record Gain(Item item, int quantity) { }

    public record Result(long simulatedMillis, String gains) {
        public boolean applied() { return simulatedMillis > 0; }

        public String message() {
            long seconds = simulatedMillis / 1_000;
            String duration = seconds < 1 ? "under 1s"
                    : seconds < 60 ? seconds + "s" : "%dm %02ds".formatted(seconds / 60, seconds % 60);
            return "Offline progress · " + duration + (gains.isEmpty() ? "" : "\n" + gains);
        }
    }
}
