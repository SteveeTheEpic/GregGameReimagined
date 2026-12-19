package de.stevee.greggame.presentation.terminal.panel;

import de.stevee.greggame.application.service.PlayerActions;
import de.stevee.greggame.domain.crafting.autocrafting.AutomationVisibility;

import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.*;
import de.stevee.greggame.domain.crafting.autocrafting.CraftingPattern;
import de.stevee.greggame.domain.inventory.InventoryPins;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.item.Tool;
import de.stevee.greggame.domain.material.Material;
import de.stevee.greggame.domain.material.Materials;
import de.stevee.greggame.presentation.terminal.render.SearchPanel;
import de.stevee.greggame.presentation.terminal.component.HoverActionListBox;
import lombok.Getter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class InventoryPanel extends SearchPanel<String> {
    private final Map<String, Item> displayedItems = new HashMap<>();
    private final List<Item> displayedPins = new ArrayList<>();
    @Getter
    private final HoverActionListBox pinnedResults = new HoverActionListBox();
    private final Label selectionDetails = new Label("Select an item to inspect it.");
    private final Component pinnedResultsSection;
    private FocusTarget focusTarget = FocusTarget.NONE;

    public InventoryPanel() {
        super("Inventory", List.of());
        ResponsiveLists lists = new ResponsiveLists();
        lists.addComponent(getResults().withBorder(Borders.singleLine("Inventory")), BorderLayout.Location.LEFT);
        pinnedResultsSection = pinnedResults.withBorder(Borders.singleLine("Pinned items"));
        lists.addComponent(pinnedResultsSection, BorderLayout.Location.RIGHT);

        Panel content = new Panel(new BorderLayout());
        content.addComponent(lists, BorderLayout.Location.CENTER);
        content.addComponent(selectionDetails, BorderLayout.Location.BOTTOM);
        replaceResultsArea(content);

        getRoot().addComponent(new Label("Tab: search / inventory / pins | P: pin or unpin | Enter: inspect"),
                BorderLayout.Location.BOTTOM);
        pinnedResults.addListener(index -> updateSelectionDetails());
        getResults().addListener(index -> updateSelectionDetails());
        refresh();
    }

    public void refresh() {
        Item selectedNormal = displayedItems.get(getSelectedLabel());
        Item selectedPin = getSelectedPinnedItem();

        displayedItems.clear();
        List<Item> items = Items.Items_List.stream()
                .filter(AutomationVisibility::showsItem)
                .filter(Item::updateAndShouldShow)
                .sorted(Comparator.comparingInt(Item::getQuantity).reversed()
                        .thenComparing(item -> item.name, String.CASE_INSENSITIVE_ORDER))
                .toList();
        List<String> entries = items.stream().map(item -> {
            String label = itemLabel(item);
            displayedItems.put(label, item);
            return label;
        }).toList();
        setItems(entries);
        if (selectedNormal != null) {
            displayedItems.entrySet().stream().filter(entry -> entry.getValue() == selectedNormal)
                    .map(Map.Entry::getKey).findFirst().ifPresent(this::selectLabel);
        }

        displayedPins.clear();
        for (String itemId : InventoryPins.snapshot()) {
            Item item = Items.find(itemId);
            if (item != null && AutomationVisibility.showsItem(item)) displayedPins.add(item);
        }
        pinnedResults.clearItems();
        for (Item item : displayedPins) {
            pinnedResults.addItem(itemLabel(item), () -> focusNormalItem(item));
        }
        if (selectedPin != null) {
            int selectedIndex = displayedPins.indexOf(selectedPin);
            if (selectedIndex >= 0) pinnedResults.setSelectedIndex(selectedIndex);
        }
        updateSelectionDetails();
    }

    public Item getSelectedItem() {
        return isPinnedResultsFocused() ? getSelectedPinnedItem() : displayedItems.get(getSelectedLabel());
    }

    public Item getSelectedPinnedItem() {
        int index = pinnedResults.getSelectedIndex();
        return index >= 0 && index < displayedPins.size() ? displayedPins.get(index) : null;
    }

    public boolean isPinnedResultsFocused() {
        if (pinnedResults.isFocused()) return true;
        if (super.isSearchFocused() || getResults().isFocused()) return false;
        return focusTarget == FocusTarget.PINNED;
    }

    public boolean isNormalResultsFocused() {
        if (getResults().isFocused()) return true;
        if (super.isSearchFocused() || pinnedResults.isFocused()) return false;
        return focusTarget == FocusTarget.NORMAL;
    }

    @Override
    public boolean isSearchFocused() {
        if (super.isSearchFocused()) return true;
        if (getResults().isFocused() || pinnedResults.isFocused()) return false;
        return focusTarget == FocusTarget.SEARCH;
    }

    @Override
    public void focusSearch() {
        focusTarget = FocusTarget.SEARCH;
        super.focusSearch();
    }

    @Override
    public void focusResults() {
        focusTarget = FocusTarget.NORMAL;
        super.focusResults();
    }

    public void toggleFocus() {
        if (isSearchFocused()) focusResults();
        else if (isNormalResultsFocused()) focusPinnedResults();
        else focusSearch();
    }

    public void focusPinnedResults() {
        focusTarget = FocusTarget.PINNED;
        pinnedResults.takeFocus();
    }

    public void clearFocusTarget() {
        focusTarget = FocusTarget.NONE;
    }

    @Override
    public void focusDefault() {
        focusResults();
    }

    public boolean toggleSelectedPin() {
        Item item = getSelectedItem();
        if (item == null) return false;
        boolean pinned = PlayerActions.togglePin(item);
        refresh();
        return pinned;
    }

    private void focusNormalItem(Item item) {
        String label = displayedItems.entrySet().stream()
                .filter(entry -> entry.getValue() == item)
                .map(Map.Entry::getKey).findFirst().orElse(null);
        if (label != null) {
            selectLabel(label);
            focusResults();
        }
    }

    private void updateSelectionDetails() {
        Item item = isPinnedResultsFocused()
                ? getSelectedPinnedItem() : displayedItems.get(getSelectedLabel());
        if (item == null) {
            selectionDetails.setText("No item selected.");
            return;
        }
        String details = "%s | quantity: %d".formatted(item.displayName(), item.getQuantity());
        Material material = Materials.materialRegistry.forItem(item);
        if (material != null) {
            String metadata = material.category().name().toLowerCase().replace('_', ' ');
            if (!material.chemicalSymbol().isBlank()) metadata += ", " + material.chemicalSymbol();
            details += " | %s: %s".formatted(metadata, material.displayName());
        }
        if (item instanceof Tool tool) {
            details += " | tool tier: %s".formatted(tool.getProgressionTier());
        } else if (item instanceof CraftingPattern pattern) {
            details += " | pattern: %s -> %s".formatted(pattern.getCustomName(),
                    pattern.isConfigured() ? pattern.getTargetItemId() : "Blank");
        }
        selectionDetails.setText(details);
    }

    private static String itemLabel(Item item) {
        if (item instanceof Tool tool) {
            return "%s | %s".formatted(item.displayName(), tool.getProgressionTier());
        }
        if (item instanceof CraftingPattern pattern) {
            return "%s | %s -> %s".formatted(item.displayName(), pattern.getCustomName(),
                    pattern.isConfigured() ? pattern.getTargetItemId() : "Blank");
        }
        return "%s: %d".formatted(item.displayName(), item.getQuantity());
    }

    private static final class ResponsiveLists extends Panel {
        private boolean sideBySide;

        private ResponsiveLists() {
            super(new LinearLayout(Direction.VERTICAL));
        }

        @Override
        public ResponsiveLists setSize(TerminalSize size) {
            boolean wide = size != null && size.getColumns() >= 100;
            if (wide != sideBySide) {
                sideBySide = wide;
                setLayoutManager(wide ? new GridLayout(2) : new LinearLayout(Direction.VERTICAL));
            }
            super.setSize(size);
            return this;
        }

    }

    private enum FocusTarget {
        NONE,
        SEARCH,
        NORMAL,
        PINNED
    }
}
