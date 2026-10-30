package de.stevee.greggame.presentation.terminal.panel;

import com.googlecode.lanterna.TerminalSize;
import de.stevee.greggame.domain.inventory.InventoryPins;
import de.stevee.greggame.domain.item.Item;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class InventoryPinsTest {
    @Test
    void pinsUseTheSameStackInADedicatedPanelAndNeverReorderNormalInventory() {
        List<String> originalPins = InventoryPins.snapshot();
        Item frequentlyUsed = new Item("Pinned test " + UUID.randomUUID()).setShowing(true);
        frequentlyUsed.addQuantity(2);
        try {
            InventoryPins.restore(List.of());
            InventoryPanel panel = new InventoryPanel();
            panel.refresh();
            panel.focusResults();
            int originalIndex = findItemIndex(panel, frequentlyUsed);
            int originalCount = panel.getResults().getItemCount();
            int originalQuantity = frequentlyUsed.getQuantity();

            assertTrue(panel.toggleSelectedPin());
            assertEquals(originalCount, panel.getResults().getItemCount(),
                    "Pinning does not insert or move an inventory row");
            assertEquals(originalIndex, findItemIndex(panel, frequentlyUsed));
            assertEquals(originalQuantity, frequentlyUsed.getQuantity());
            assertEquals(1, panel.getPinnedResults().getItemCount());
            assertTrue(panel.getPinnedResults().getSelectedItem().toString().contains(": 2"));

            frequentlyUsed.subQuantity(1);
            panel.refresh();
            assertTrue(panel.getPinnedResults().getSelectedItem().toString().contains(": 1"),
                    "The pinned row reflects the actual inventory quantity");
            assertEquals(1, frequentlyUsed.getQuantity());

            panel.focusPinnedResults();
            assertSame(frequentlyUsed, panel.getSelectedItem());
            panel.getPinnedResults().getSelectedItem().run();
            assertTrue(panel.isNormalResultsFocused());
            assertSame(frequentlyUsed, panel.getSelectedItem(),
                    "Enter on a pin focuses and selects the matching real inventory entry");
            panel.focusPinnedResults();
            assertFalse(panel.toggleSelectedPin());
            assertFalse(InventoryPins.isPinned(frequentlyUsed.name));
            assertEquals(0, panel.getPinnedResults().getItemCount());
            assertEquals(1, frequentlyUsed.getQuantity());
        } finally {
            frequentlyUsed.restoreQuantity(0);
            InventoryPins.restore(originalPins);
        }
    }

    @Test
    void tabFocusCyclesSearchInventoryAndPinnedListsAndLayoutSupportsBothSizes() {
        InventoryPanel panel = new InventoryPanel();
        panel.focusSearch();
        panel.toggleFocus();
        assertTrue(panel.isNormalResultsFocused());
        panel.toggleFocus();
        assertTrue(panel.isPinnedResultsFocused());
        panel.toggleFocus();
        assertTrue(panel.isSearchFocused());

        assertDoesNotThrow(() -> panel.getRoot().setSize(new TerminalSize(120, 40)));
        assertDoesNotThrow(() -> panel.getRoot().setSize(new TerminalSize(70, 24)));
    }

    private static int findItemIndex(InventoryPanel panel, Item item) {
        for (int index = 0; index < panel.getResults().getItemCount(); index++) {
            panel.getResults().setSelectedIndex(index);
            if (panel.getSelectedItem() == item) return index;
        }
        return -1;
    }
}
