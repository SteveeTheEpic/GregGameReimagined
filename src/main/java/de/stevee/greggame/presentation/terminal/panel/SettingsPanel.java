package de.stevee.greggame.presentation.terminal.panel;

import com.googlecode.lanterna.gui2.Button;
import com.googlecode.lanterna.gui2.Direction;
import com.googlecode.lanterna.gui2.LinearLayout;
import com.googlecode.lanterna.gui2.Panel;
import de.stevee.greggame.domain.energy.Energy.VF;
import de.stevee.greggame.presentation.terminal.render.DefaultPanel;
import de.stevee.greggame.presentation.terminal.render.DesktopAppearance;
import de.stevee.greggame.presentation.terminal.render.DesktopAppearance.Style;
import de.stevee.greggame.shared.appearance.VoltageArtwork;
import de.stevee.greggame.shared.appearance.VoltageTheme;

import java.util.function.Consumer;

public final class SettingsPanel extends DefaultPanel {
    private final DesktopAppearance appearance;
    private final Runnable apply;
    private final Consumer<String> notify;
    private Style category = Style.THEME;

    public SettingsPanel(DesktopAppearance appearance, Runnable apply, Consumer<String> notify) {
        super("Settings");
        this.appearance = appearance;
        this.apply = apply;
        this.notify = notify;
        var tabs = new Panel(new LinearLayout(Direction.HORIZONTAL));
        tabs.addComponent(new Button("Themes", () -> open(Style.THEME)));
        tabs.addComponent(new Button("Artwork", () -> open(Style.ARTWORK)));
        addHeaderComponent(tabs);
        refresh();
    }

    public void toggleCategory() {
        open(category == Style.THEME ? Style.ARTWORK : Style.THEME);
    }

    private void open(Style category) {
        this.category = category;
        refresh();
        getList().setSelectedIndex(0);
        focusDefault();
    }

    public void refresh() {
        setTitle(category == Style.THEME ? "Settings / Themes" : "Settings / Artwork");
        int selection = Math.max(0, getList().getSelectedIndex());
        VF selected = appearance.selected(category);
        clearItems();
        addItem((selected == null ? "[Active] " : "") + "Follow grid voltage (" + appearance.grid() + ")",
                () -> select(null));
        for (VF tier : VF.values()) {
            String state = !appearance.unlocked(tier) ? "[Locked] " : selected == tier ? "[Active] " : "";
            String name = category == Style.THEME ? VoltageTheme.forTier(tier).name() : VoltageArtwork.name(tier);
            addItem(state + tier + "  " + name, () -> select(tier));
        }
        getList().setSelectedIndex(selection);
    }

    private void select(VF tier) {
        if (!appearance.select(category, tier)) {
            notify.accept("Reach " + tier + " grid voltage to unlock this option.");
            return;
        }
        apply.run();
        refresh();
    }
}
