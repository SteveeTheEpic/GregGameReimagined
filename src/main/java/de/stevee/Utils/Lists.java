package de.stevee.Utils;

import de.stevee.API.services.AutoCraftingService;
import de.stevee.API.Energy.Energy;
import de.stevee.API.Process.ProcessManager;
import de.stevee.API.Network.MultiplayerService;
import de.stevee.API.Render.UI.Component.ScrollingLabel;
import de.stevee.API.State.GameStateLock;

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
