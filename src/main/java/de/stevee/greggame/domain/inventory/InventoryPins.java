package de.stevee.greggame.domain.inventory;

import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.state.GameStateLock;
import de.stevee.greggame.domain.quest.QuestService;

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
        return toggle(item, true);
    }

    public static boolean toggle(Item item, boolean creditQuest) {
        synchronized (GameStateLock.LOCK) {
            if (item == null || Items.find(item.name) != item) return false;
            if (PINNED_ITEM_IDS.remove(item.name)) return false;
            PINNED_ITEM_IDS.add(item.name);
            if (creditQuest) QuestService.getInstance().recordItemPinned(item.name);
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

}
