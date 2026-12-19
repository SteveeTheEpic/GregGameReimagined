package de.stevee.greggame.domain.machine;

import de.stevee.greggame.domain.crafting.RecipeRegistry;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.domain.state.GameStateLock;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProductionStatisticsTest {
    @Test
    void countsCompletedBatchesMeasuredTransfersAndStarvedRepeats() {
        ContentBootstrap.initialize();
        synchronized (GameStateLock.LOCK) {
            var quests = QuestService.getInstance().snapshot();
            var links = ItemLogistics.snapshot();
            int furnaceCount = Machines.FURNACE.getCount();
            int wood = Items.Wood.getQuantity();
            int charcoalCount = Items.Charcoal.getQuantity();
            try {
                QuestService.getInstance().restore(QuestService.getInstance().completedCampaignSnapshot());
                ItemLogistics.clear();
                ProductionStatistics.reset();
                Machines.FURNACE.setCount(furnaceCount + 2);
                Machine furnace = Machines.FURNACE.getOwnedInstances().get(furnaceCount);
                Machine duplicate = Machines.FURNACE.getOwnedInstances().get(furnaceCount + 1);
                var recipe = RecipeRegistry.get("Charcoal");
                PassiveProcessing.configure(furnace, recipe);
                PassiveProcessing.configure(duplicate, recipe);
                furnace.setItemLogisticsEnabled(true);
                duplicate.setItemLogisticsEnabled(true);
                Items.Wood.restoreQuantity(0);
                ItemLogistics.configure(ItemLogistics.INVENTORY, furnace.id(), Items.Wood, 1);

                assertEquals(1, ItemLogistics.copyRoutes(furnace, duplicate));
                assertEquals(0, ItemLogistics.copyRoutes(furnace, duplicate));
                PassiveProcessing.configure(duplicate, null);
                for (int i = 0; i < 10; i++) tickProduction();
                assertTrue(report(furnace).stalled() > 0);
                assertTrue(report(furnace).produced().isEmpty());

                Items.Wood.restoreQuantity(1);
                for (int i = 0; i < 1_000 && report(furnace).produced().isEmpty(); i++) tickProduction();
                var report = report(furnace);
                assertEquals(1L, report.produced().get(Items.Charcoal));
                assertEquals(1L, report.consumed().get(Items.Wood));
                assertEquals(1, furnace.getItemOutputBuffer().quantity(Items.Charcoal));
                assertEquals(charcoalCount, Items.Charcoal.getQuantity());
                assertTrue(report.running() > 0);
                assertTrue(report.surplusPerSecond().get(Items.Charcoal) > 0);
                assertTrue(ProductionStatistics.transferRate(ItemLogistics.linksFor(furnace).getFirst()) > 0);

                long ticks = ProductionStatistics.snapshot().ticks();
                ProductionStatistics.measureSeparately(() -> {
                    assertEquals(0, ProductionStatistics.snapshot().ticks());
                    tickProduction();
                    assertEquals(1, ProductionStatistics.snapshot().ticks());
                    return null;
                });
                assertEquals(ticks, ProductionStatistics.snapshot().ticks());
            } finally {
                PassiveProcessing.cancelRunningBatches();
                Machines.FURNACE.setCount(furnaceCount);
                Items.Wood.restoreQuantity(wood);
                ItemLogistics.restore(links);
                QuestService.getInstance().restore(quests);
                ProductionStatistics.reset();
            }
        }
    }

    private static void tickProduction() {
        ProductionStatistics.beginTick();
        ProcessManager.getInstance().tick(1);
        PassiveProcessing.tick();
        ProductionStatistics.endTick();
    }

    private static ProductionStatistics.MachineReport report(Machine machine) {
        return ProductionStatistics.snapshot().machines().stream()
                .filter(row -> row.id().equals(machine.id())).findFirst().orElseThrow();
    }
}
