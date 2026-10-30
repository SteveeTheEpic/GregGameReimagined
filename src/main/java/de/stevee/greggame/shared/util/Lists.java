package de.stevee.greggame.shared.util;

import de.stevee.greggame.domain.crafting.autocrafting.AutoCraftingService;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.infrastructure.network.MultiplayerService;
import de.stevee.greggame.presentation.terminal.component.ScrollingLabel;
import de.stevee.greggame.domain.state.GameStateLock;

import java.lang.ref.WeakReference;
import java.util.concurrent.CopyOnWriteArrayList;

public class Lists {
    private static final CopyOnWriteArrayList<WeakReference<ScrollingLabel>> scrollingLabels = new CopyOnWriteArrayList<>();

    public static void registerScrollingLabel(ScrollingLabel label) {
        scrollingLabels.add(new WeakReference<>(label));
    }

    public static void updateProgress() {
        MultiplayerService multiplayer = MultiplayerService.getInstance();
        if (!multiplayer.isClient() && multiplayer.getMode() != MultiplayerService.Mode.CONNECTING) {
            synchronized (GameStateLock.LOCK) {
                Energy.tick();
                ProcessManager.getInstance().tick(1);
                AutoCraftingService.getInstance().tick();
            }
            multiplayer.publishIfHost();
        }
        scrollingLabels.removeIf(reference -> {
            ScrollingLabel label = reference.get();
            if (label == null) return true;
            label.tick();
            return false;
        });
    }
}
