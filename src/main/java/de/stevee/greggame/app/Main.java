package de.stevee.greggame.app;

import com.googlecode.lanterna.gui2.MultiWindowTextGUI;
import com.googlecode.lanterna.gui2.SameTextGUIThread;
import com.googlecode.lanterna.terminal.DefaultTerminalFactory;
import com.googlecode.lanterna.terminal.MouseCaptureMode;
import com.googlecode.lanterna.terminal.swing.AWTTerminalFontConfiguration;
import com.googlecode.lanterna.terminal.swing.SwingTerminal;
import com.googlecode.lanterna.terminal.swing.SwingTerminalFontConfiguration;
import com.googlecode.lanterna.terminal.swing.SwingTerminalFrame;

import de.stevee.greggame.application.Controller;
import de.stevee.greggame.application.scheduler.GameTick;
import de.stevee.greggame.domain.crafting.RecipeCatalog;
import de.stevee.greggame.domain.crafting.RecipeRegistry;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import de.stevee.greggame.infrastructure.network.MultiplayerService;
import de.stevee.greggame.infrastructure.persistence.SaveService;
import de.stevee.greggame.presentation.terminal.component.ScrollingLabel;
import de.stevee.greggame.presentation.terminal.render.DesktopAppearance;
import de.stevee.greggame.presentation.terminal.render.DesktopTheme;
import de.stevee.greggame.presentation.terminal.render.SwingVoltageBackground;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.presentation.terminal.ui.SwingMouseInput;
import de.stevee.greggame.presentation.terminal.ui.UI;
import de.stevee.greggame.presentation.terminal.window.GameWindow;

import java.awt.Font;
import javax.swing.SwingUtilities;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static de.stevee.greggame.application.scheduler.Scheduler.scheduler;
import static de.stevee.greggame.presentation.terminal.ui.UI.gui;

public class Main {
    private static final AtomicBoolean SCHEDULER_STARTED = new AtomicBoolean();

    public static void main(String[] args) throws Exception {
        ContentBootstrap.initialize();
        if (args.length == 1 && args[0].equals("--verify-content")) {
            var errors = RecipeCatalog.validate();
            if (!errors.isEmpty()) throw new IllegalStateException(String.join("; ", errors));
            createFontConfiguration();
            System.out.printf("Loaded %d recipes. Unicode: Ω — ⚙%n", RecipeRegistry.byId().size());
            return;
        }
        DefaultTerminalFactory tf = new DefaultTerminalFactory();
        tf.setTerminalEmulatorTitle("GregGame Reimagined");
        tf.setMouseCaptureMode(MouseCaptureMode.CLICK_RELEASE);
        tf.setPreferTerminalEmulator(true);
        tf.setTerminalEmulatorFontConfiguration(createFontConfiguration());
        var screen = tf.createScreen();
        screen.startScreen();

        gui = new MultiWindowTextGUI(new SameTextGUIThread.Factory(), screen);
        gui.setTheme(DesktopTheme.forTier(Progression.networkVoltage()));
        var saves = SaveService.getInstance();
        var appearance = new DesktopAppearance(saves.getDirectory().resolve("desktop-appearance.properties"));
        Controller controller = new Controller(appearance);
        SaveService.StartupResult startup = saves.loadLatestOrInitialize();
        if (startup.warning() != null) controller.ui.logInfo("Save warning: " + startup.warning());
        else if (startup.recoveredFromBackup()) {
            controller.ui.logInfo("Recovered an earlier committed save generation: " + startup.slotId());
        }
        controller.ui.refreshAll();
        if (startup.offline().applied()) controller.ui.logInfo(startup.offline().message().replace('\n', ' '));
        if (screen.getTerminal() instanceof SwingTerminalFrame frame) {
            SwingUtilities.invokeAndWait(() -> {
                for (var component : frame.getContentPane().getComponents()) {
                    if (component instanceof SwingTerminal terminal) {
                        SwingMouseInput.install(terminal);
                        frame.setContentPane(SwingVoltageBackground.wrap(terminal, appearance::look));
                        frame.validate();
                        terminal.requestFocusInWindow();
                        break;
                    }
                }
            });
        }
        gui.addWindow(new GameWindow(controller));
        controller.ui.showTutorialIfNeeded();
        long lastNetworkSequence = 0;

        try {
            initializeScheduler();
            while (!Controller.end) {
                boolean didWork = gui.getGUIThread().processEventsAndUpdate();
                MultiplayerService.getInstance().processHostCommands();
                gui.getScreen().doResizeIfNecessary();
                controller.ui.refreshProcesses();
                controller.ui.refreshCraftAvailability();
                controller.ui.refreshSaveStatus();
                controller.ui.refreshAutoCrafting();
                controller.ui.refreshPanelAvailability();
                String networkNotification;
                while ((networkNotification = MultiplayerService.getInstance().pollNotification()) != null) {
                    controller.ui.logInfo(networkNotification);
                }
                long networkSequence = MultiplayerService.getInstance().getLastAppliedSequence();
                if (networkSequence > 0 && networkSequence != lastNetworkSequence) {
                    lastNetworkSequence = networkSequence;
                    controller.ui.refreshAll();
                }

                if (!didWork) {
                    Thread.sleep(10);
                }
            }
        } finally {
            scheduler.shutdown();
            try {
                if (MultiplayerService.getInstance().isClient()) {
                    controller.ui.logInfo("Shared world is saved by the host");
                } else if (SaveService.getInstance().saveOnShutdown()) {
                    controller.ui.logInfo("Saved game on exit");
                } else if (SaveService.getInstance().getCurrentSlot() != null) {
                    controller.ui.logInfo("Skipped final save while processes were active; the last committed save was preserved");
                }
            } catch (java.io.IOException | RuntimeException exception) {
                controller.ui.logInfo("Final save failed: " + exception.getMessage());
            } finally {
                MultiplayerService.getInstance().leave();
                screen.stopScreen();
            }
        }
    }

    private static SwingTerminalFontConfiguration createFontConfiguration() {
        return new SwingTerminalFontConfiguration(
                true,
                AWTTerminalFontConfiguration.BoldMode.EVERYTHING_BUT_SYMBOLS,
                new Font("Consolas", Font.PLAIN, 24),
                new Font(Font.MONOSPACED, Font.PLAIN, 24));
    }

    private static void initializeScheduler() {
        if (!SCHEDULER_STARTED.compareAndSet(false, true)) return;
        long autosaveIntervalMs = SaveService.getAutosaveIntervalMillis();
        scheduler.executeWithFixedDelay(
                () -> {
                    GameTick.tick();
                    ScrollingLabel.tickAll();
                },
                0,
                GameTick.INTERVAL_MILLIS,
                TimeUnit.MILLISECONDS
        );

        scheduler.executeWithFixedDelay(
                () -> {
                    if (UI.getINSTANCE() != null) UI.getINSTANCE().refreshEnergy();
                },
                0,
                250,
                TimeUnit.MILLISECONDS
        );

        scheduler.executeWithFixedDelay(() -> {
            try {
                SaveService.getInstance().autosaveIfSafe();
            } catch (java.io.IOException | RuntimeException exception) {
                if (UI.getINSTANCE() != null) UI.getINSTANCE().logInfo("Autosave failed: " + exception.getMessage());
            }
        }, autosaveIntervalMs, autosaveIntervalMs, TimeUnit.MILLISECONDS);
    }

}
