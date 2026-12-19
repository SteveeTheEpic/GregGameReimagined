package de.stevee.greggame.presentation.terminal.panel;

import com.googlecode.lanterna.gui2.BorderLayout;
import com.googlecode.lanterna.gui2.Borders;
import com.googlecode.lanterna.gui2.Direction;
import com.googlecode.lanterna.gui2.Label;
import com.googlecode.lanterna.gui2.LinearLayout;
import com.googlecode.lanterna.gui2.Panel;
import de.stevee.greggame.application.service.PlayerActions;
import de.stevee.greggame.domain.crafting.CraftMultiplier;
import de.stevee.greggame.domain.crafting.RecipeRegistry;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.MachineCatalog;
import de.stevee.greggame.domain.machine.MachineDevelopment;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.infrastructure.network.MultiplayerService;
import de.stevee.greggame.presentation.terminal.component.AccentLabel;
import de.stevee.greggame.presentation.terminal.component.HoverActionListBox;

final class DevelopmentConsolePanel extends Panel {
    private final Machine machine;
    private final Label telemetry = new Label("");
    private final HoverActionListBox controls = new HoverActionListBox();

    DevelopmentConsolePanel(Machine machine) {
        super(new BorderLayout());
        this.machine = machine;
        var profile = MachineDevelopment.forMachine(machine);
        var header = new Panel(new LinearLayout(Direction.VERTICAL));
        header.addComponent(new AccentLabel(profile.title() + " · Tier IV"));
        header.addComponent(new Label(profile.operation()));
        header.addComponent(telemetry);
        addComponent(header.withBorder(Borders.singleLine("Production telemetry")), BorderLayout.Location.TOP);
        for (var recipe : MachineCatalog.developmentPrograms(machine)) {
            controls.addItem("Run " + recipe.displayName(), () -> PlayerActions.runRecipe(machine, recipe, CraftMultiplier.MAXIMUM));
            controls.addItem("Repeat " + recipe.displayName(), () -> PlayerActions.repeatRecipe(machine, recipe));
        }
        controls.addItem("Stop repeating", () -> PlayerActions.repeatRecipe(machine, null));
        addComponent(controls.withBorder(Borders.singleLine("Advanced programs")), BorderLayout.Location.CENTER);
        refresh();
    }

    void refresh() {
        var multiplayer = MultiplayerService.getInstance();
        String active = multiplayer.isClient()
                ? multiplayer.getRemoteProcesses().stream().filter(job -> machine.id().equals(job.machineId()))
                        .findFirst().map(job -> "%s · %d%% · %s".formatted(job.recipeName(),
                                (int) (100d * job.elapsedTicks() / Math.max(1, job.durationTicks())), job.diagnostic()))
                        .orElse("No active batch")
                : ProcessManager.getInstance().getActive().stream().filter(job -> job.getMachine() == machine)
                        .findFirst().map(job -> "%s · %d%% · %s".formatted(job.getRecipeName(),
                                job.getProgressPercent(), job.getDiagnostic())).orElse("No active batch");
        var repeat = RecipeRegistry.get(machine.getRepeatRecipeId());
        String text = "%s · %,d A per hatch · 4× batch capacity%n"
                .formatted(machine.getEffectiveVoltageTier(), machine.getPortAmperage())
                + "Perfect overclocking " + (machine.isOverclockingEnabled() ? "enabled" : "disabled")
                + "\nRepeat: " + (repeat == null ? "Off" : repeat.displayName())
                + "\n" + active;
        if (!text.equals(telemetry.getText())) telemetry.setText(text);
    }

    void focusDefault() { controls.takeFocus(); }
}
