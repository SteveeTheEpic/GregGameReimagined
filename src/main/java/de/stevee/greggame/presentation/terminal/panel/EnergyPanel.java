package de.stevee.greggame.presentation.terminal.panel;

import com.googlecode.lanterna.TextColor;
import com.googlecode.lanterna.gui2.*;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.presentation.terminal.component.AccentLabel;
import de.stevee.greggame.presentation.terminal.render.DesktopTheme;
import lombok.Getter;

/** Displays the finite EU buffer and generation rate. */
public class EnergyPanel {
    @Getter
    private final Panel root = new Panel(new BorderLayout());
    private final Label stored = new Label("");
    private final Label generation = new AccentLabel("");
    private final Label free = new AccentLabel("");
    private final Label voltage = new AccentLabel("");
    private final Label transfer = new AccentLabel("");

    public EnergyPanel() {
        Label title = new AccentLabel("Energy Network");
        root.addComponent(title.withBorder(Borders.singleLine()), BorderLayout.Location.TOP);

        Panel info = new Panel(new LinearLayout(Direction.VERTICAL));
        info.addComponent(stored);
        info.addComponent(generation);
        info.addComponent(free);
        info.addComponent(voltage);
        info.addComponent(transfer);
        root.addComponent(info.withBorder(Borders.singleLine("EU")), BorderLayout.Location.CENTER);

        refresh();
    }

    public void refresh() {
        boolean unlimited = Energy.hasUnlimitedStorage();
        stored.setText("Stored: %,d / %s EU".formatted(Energy.getStoredExact(),
                unlimited ? "∞" : "%,d".formatted(Energy.getCapacity())));
        generation.setText("Generation: +%,d EU/t".formatted(Energy.getProduction()));
        free.setText(unlimited ? "Capacity: Unlimited" : "Free capacity: %,d EU".formatted(Energy.getFreeCapacity()));
        voltage.setText("Network voltage: %s (%s EU/packet)"
                .formatted(Energy.getAvailableTier(), Energy.getAvailableTier().getVoltage()));
        long throughput = Energy.getMaxDrawPerTick();
        transfer.setText("Buffer transfer limit: %,d EU/t · %,d A at %s".formatted(throughput,
                throughput / Energy.getAvailableTier().getVoltage(), Energy.getAvailableTier()));
        stored.setForegroundColor(DesktopTheme.semantic(stored,
                Energy.getStored() > 0 ? TextColor.ANSI.GREEN_BRIGHT : TextColor.ANSI.RED_BRIGHT));
        root.invalidate();
    }
    public void focusDefault() { }
}
