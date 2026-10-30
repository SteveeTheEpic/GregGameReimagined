package de.stevee.greggame.presentation.terminal.panel;

import com.googlecode.lanterna.TextColor;
import com.googlecode.lanterna.gui2.*;
import de.stevee.greggame.domain.energy.Energy;
import lombok.Getter;

/** Displays the finite EU buffer and generation rate. */
public class EnergyPanel {
    @Getter
    private final Panel root = new Panel(new BorderLayout());
    private final Label stored = new Label("");
    private final Label generation = new Label("");
    private final Label free = new Label("");
    private final Label voltage = new Label("");
    private final Label transfer = new Label("");

    public EnergyPanel() {
        Label title = new Label("Energy Network");
        title.setForegroundColor(TextColor.ANSI.CYAN_BRIGHT);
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
        stored.setText("Stored: %,d / %,d EU".formatted(Energy.getStored(), Energy.getCapacity()));
        generation.setText("Generation: +%,d EU/t".formatted(Energy.getProduction()));
        free.setText("Free capacity: %,d EU".formatted(Energy.getFreeCapacity()));
        voltage.setText("Network voltage: %s (%s EU/packet)"
                .formatted(Energy.getAvailableTier(), Energy.getAvailableTier().getVoltage()));
        transfer.setText("Transfer limit: %,d EU/t (4 A)".formatted(Energy.getMaxDrawPerTick()));
        stored.setForegroundColor(Energy.getStored() > 0 ? TextColor.ANSI.GREEN_BRIGHT : TextColor.ANSI.RED_BRIGHT);
        generation.setForegroundColor(TextColor.ANSI.CYAN_BRIGHT);
        free.setForegroundColor(TextColor.ANSI.YELLOW_BRIGHT);
        voltage.setForegroundColor(TextColor.ANSI.YELLOW_BRIGHT);
        transfer.setForegroundColor(TextColor.ANSI.YELLOW_BRIGHT);
        root.invalidate();
    }
    public void focusDefault() { }
}
