package de.stevee.greggame.presentation.terminal.panel;

import de.stevee.greggame.application.service.GameMessages;
import de.stevee.greggame.application.service.PlayerActions;
import de.stevee.greggame.domain.item.AutoFarming;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.ItemRegistry;
import de.stevee.greggame.presentation.terminal.render.DefaultPanel;
import java.util.Set;

public final class FarmPanel extends DefaultPanel {
    private boolean choosing;
    private Set<Item> active;

    public FarmPanel() {
        super("Farming");
        refresh();
    }

    public void refresh() {
        Set<Item> current = Set.copyOf(AutoFarming.snapshot().keySet());
        if (current.equals(active)) return;
        active = current;
        if (choosing || getList().getItemCount() == 0) rebuild();
        else setTitle(manualTitle());
    }

    private String manualTitle() {
        return "Farming | Auto farming jobs: " + active.size();
    }

    private void rebuild() {
        int selected = Math.max(0, getList().getSelectedIndex());
        clearItems();
        setTitle(choosing ? "Auto farming | Select a resource to start or stop its job" : manualTitle());
        if (choosing) {
            addItem("Back to manual farming", () -> showPicker(false));
        } else {
            addItem("Configure auto farming", () -> showPicker(true));
        }
        for (Item item : ItemRegistry.all()) {
            if (!item.farmable) continue;
            boolean running = active.contains(item);
            if (choosing) addItem((running ? "Stop " : "Start ") + item.displayName(), () -> select(item, !running));
            else addItem(item.displayName(), () -> PlayerActions.gather(item));
        }
        getList().setSelectedIndex(selected);
    }

    private void showPicker(boolean show) {
        choosing = show;
        rebuild();
        getList().setSelectedIndex(0);
    }

    private void select(Item item, boolean start) {
        try {
            PlayerActions.setAutoFarmActive(item, start);
            refresh();
        } catch (IllegalArgumentException | IllegalStateException error) {
            GameMessages.publish(error.getMessage());
        }
    }

    public boolean hasManualSelection() {
        return !choosing && getList().getSelectedIndex() > 0;
    }
}
