package de.stevee.API.Inventory;

import de.stevee.API.Items.Item;
import de.stevee.API.Items.Items;
import de.stevee.API.State.GameStateLock;
import de.stevee.API.services.QuestService;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** Persistent ordering of item identities; pins never hold or copy inventory quantities. */
public final class InventoryPins {
    private static final LinkedHashSet<String> PINNED_ITEM_IDS = new LinkedHashSet<>();

    private InventoryPins() { }

    public static List<String> snapshot() {
        synchronized (GameStateLock.LOCK) { return List.copyOf(PINNED_ITEM_IDS); }
    }

    public static boolean isPinned(String itemId) {
        synchronized (GameStateLock.LOCK) { return PINNED_ITEM_IDS.contains(itemId); }
    }

    public static boolean toggle(Item item) {
        synchronized (GameStateLock.LOCK) {
            if (item == null || Items.find(item.name) != item) return false;
            if (PINNED_ITEM_IDS.remove(item.name)) return false;
            PINNED_ITEM_IDS.add(item.name);
            QuestService.getInstance().recordItemPinned(item.name);
            return true;
        }
    }

    public static void restore(List<String> itemIds) {
        synchronized (GameStateLock.LOCK) {
            PINNED_ITEM_IDS.clear();
            for (String itemId : itemIds) {
                if (itemId != null && !itemId.isBlank() && Items.find(itemId) != null) {
                    PINNED_ITEM_IDS.add(itemId);
                }
            }
        }
    }

    public static int getPinnedOrder(String itemId) {
        synchronized (GameStateLock.LOCK) {
            int index = 0;
            for (String pinnedId : PINNED_ITEM_IDS) {
                if (pinnedId.equals(itemId)) return index;
                index++;
            }
            return Integer.MAX_VALUE;
        }
    }
}
