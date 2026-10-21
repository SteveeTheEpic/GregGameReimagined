package de.stevee;

import com.googlecode.lanterna.graphics.PropertyTheme;
import com.googlecode.lanterna.graphics.Theme;
import com.googlecode.lanterna.gui2.*;
import com.googlecode.lanterna.screen.Screen;
import com.googlecode.lanterna.terminal.DefaultTerminalFactory;
import com.googlecode.lanterna.terminal.MouseCaptureMode;
import com.googlecode.lanterna.terminal.swing.SwingTerminalFontConfiguration;
import com.googlecode.lanterna.terminal.swing.AWTTerminalFontConfiguration;
import de.stevee.API.services.SaveService;
import de.stevee.API.Network.MultiplayerService;
import de.stevee.API.Registry.ContentBootstrap;
import de.stevee.API.Craft.RecipeCatalog;
import de.stevee.API.Craft.RecipeRegistry;
import de.stevee.API.Render.UI.UI;
import de.stevee.Utils.Lists;
import de.stevee.Windows.GameWindow;
import de.stevee.Logic.Controller;

import java.io.StringReader;
import java.awt.Font;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.TimeUnit;

import static de.stevee.API.Scheduler.Scheduler.scheduler;
import static de.stevee.API.Render.UI.UI.gui;

public class Main {
    private static final AtomicBoolean SCHEDULER_STARTED = new AtomicBoolean();

    public static void main(String[] args) throws Exception {
        if (args.length == 1 && args[0].equals("--verify-content")) {
            var errors = RecipeCatalog.validate();
            if (!errors.isEmpty()) throw new IllegalStateException(String.join("; ", errors));
            createFontConfiguration();
            System.out.printf("Loaded %d recipes. Unicode: Ω — ⚙%n", RecipeRegistry.byId().size());
            return;
        }
        DefaultTerminalFactory tf = new DefaultTerminalFactory();
        tf.setTerminalEmulatorFontConfiguration(createFontConfiguration());
        tf.setMouseCaptureMode(MouseCaptureMode.CLICK_RELEASE);
        Screen screen = tf.createScreen();
        screen.startScreen();

        gui = new MultiWindowTextGUI(new SameTextGUIThread.Factory(), screen);
        gui.setTheme(createTheme());
        Controller controller = new Controller();
        SaveService.StartupResult startup = SaveService.getInstance().loadLatestOrInitialize();
        if (startup.warning() != null) controller.ui.logInfo("Save warning: " + startup.warning());
        else if (startup.recoveredFromBackup()) {
            controller.ui.logInfo("Recovered an earlier committed save generation: " + startup.slotId());
        }
        controller.ui.refreshAll();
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
                Lists::updateProgress,
                0,
                50,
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

    private static Theme createTheme() throws Exception {
        String propsText = ""
                + "foreground = white\n"
                + "background = black\n"
                + "sgr =\n"
                + "\n"
                + "foreground[SELECTED] = yellow\n"
                + "background[SELECTED] = black\n"
                + "sgr[SELECTED] = BOLD\n"
                + "\n"
                + "foreground[ACTIVE] = cyan\n"
                + "background[ACTIVE] = black\n"
                + "sgr[ACTIVE] = BOLD\n"
                + "\n"
                + "foreground[PRELIGHT] = green\n"
                + "background[PRELIGHT] = black\n"
                + "sgr[PRELIGHT] = BOLD\n";

        Properties p = new Properties();
        p.load(new StringReader(propsText));
        return new PropertyTheme(p, false);
    }
}
