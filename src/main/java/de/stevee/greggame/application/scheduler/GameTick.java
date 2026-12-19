package de.stevee.greggame.application.scheduler;

import de.stevee.greggame.domain.crafting.autocrafting.AutoCraftingService;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.item.AutoFarming;
import de.stevee.greggame.domain.machine.PassiveProcessing;
import de.stevee.greggame.domain.machine.ProductionStatistics;
import de.stevee.greggame.domain.machine.NanochipComplex;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.state.GameStateLock;
import de.stevee.greggame.infrastructure.network.MultiplayerService;

public final class GameTick {
    public static final long INTERVAL_MILLIS = 50;

    private GameTick() { }

    public static void tick() {
        MultiplayerService multiplayer = MultiplayerService.getInstance();
        synchronized (GameStateLock.LOCK) {
            if (multiplayer.isClient() || multiplayer.getMode() == MultiplayerService.Mode.CONNECTING) return;
            simulate();
        }
        multiplayer.publishIfHost();
    }

    static void simulate() {
        ProductionStatistics.beginTick();
        Energy.tick();
        ProcessManager.getInstance().tick(1);
        AutoFarming.tick();
        AutoCraftingService.getInstance().tick();
        PassiveProcessing.tick();
        NanochipComplex.tickAll();
        ProductionStatistics.endTick();
    }
}
