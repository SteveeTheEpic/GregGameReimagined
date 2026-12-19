package de.stevee.greggame.presentation.terminal.panel;

import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.ItemRegistry;
import de.stevee.greggame.domain.machine.ItemLogistics;
import de.stevee.greggame.domain.machine.ProductionStatistics;
import de.stevee.greggame.domain.process.GameProcess;
import de.stevee.greggame.infrastructure.persistence.SaveService;
import de.stevee.greggame.presentation.terminal.render.DefaultPanel;

import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class ProductionPanel extends DefaultPanel {
    private long refreshedAt;

    public ProductionPanel() { super("Production statistics"); }

    public void refresh(boolean force) {
        long now = System.nanoTime();
        if (!force && now - refreshedAt < TimeUnit.SECONDS.toNanos(1)) return;
        refreshedAt = now;
        int selected = getList().getSelectedIndex();
        clearItems();
        var offline = SaveService.getInstance().lastOfflineProgress();
        if (offline.applied()) {
            offline.message().lines().forEach(this::row);
            row("");
        }
        var report = ProductionStatistics.snapshot();
        if (report.machines().isEmpty()) {
            row("Run a recipe or enable a repeating production line to begin measuring.");
        } else {
            row("Rates averaged over %.1f seconds of this factory session".formatted(report.seconds()));
            for (var machine : report.machines()) {
                row("");
                row("%s · %.1f EU/s · %.1fs running · %.1fs stalled".formatted(machine.name(),
                        machine.energy() / report.seconds(), seconds(machine.running()), seconds(machine.stalled())));
                if (!machine.mainBlocker().isEmpty()) row("  Main bottleneck · " + machine.mainBlocker());
                rates("Produced", machine.produced(), report.seconds());
                rates("Consumed", machine.consumed(), report.seconds());
                machine.depletionSeconds().forEach((item, time) ->
                        row("  %s input · ~%.1fs to empty at measured net draw".formatted(item.displayName(), time)));
                machine.surplusPerSecond().forEach((item, rate) ->
                        row("  %s output · +%.2f/s accumulating".formatted(item.displayName(), rate)));
            }
        }
        var links = ItemLogistics.overview();
        if (!links.isEmpty()) row("Item transport");
        for (var link : links) {
            Item item = ItemRegistry.get(link.itemId());
            row("  %s · %s → %s · %.2f/s moved / %,d/s capacity".formatted(
                    item == null ? link.itemId() : item.displayName(),
                    ItemLogistics.endpointName(link.sourceId()), ItemLogistics.endpointName(link.destinationId()),
                    ProductionStatistics.transferRate(link), link.rate() * GameProcess.TICKS_PER_SECOND));
            row("    " + link.status());
        }
        if (selected >= 0) getList().setSelectedIndex(Math.min(selected, getList().getItemCount() - 1));
    }

    private void rates(String label, Map<Item, Long> counts, double seconds) {
        counts.entrySet().stream().sorted(Map.Entry.comparingByKey(java.util.Comparator.comparing(Item::displayName)))
                .forEach(entry -> row("  %s %s · %,d total · %.2f/s".formatted(label, entry.getKey().displayName(),
                        entry.getValue(), entry.getValue() / seconds)));
    }

    private void row(String text) { addItem(text, () -> { }); }

    private static double seconds(long ticks) { return ticks / (double) GameProcess.TICKS_PER_SECOND; }
}
