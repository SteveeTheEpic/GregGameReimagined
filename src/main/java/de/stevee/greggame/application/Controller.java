package de.stevee.greggame.application;

import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import de.stevee.greggame.presentation.terminal.window.Section;
import de.stevee.greggame.presentation.terminal.ui.UI;
import de.stevee.greggame.infrastructure.network.MultiplayerService;
import de.stevee.greggame.presentation.terminal.panel.TextInputWindow;
import de.stevee.greggame.presentation.terminal.render.DesktopAppearance;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public class Controller {
    public final UI ui;
    public static boolean end = false;

    private final Map<KeyType, Runnable> keyTypeMap = new HashMap<>();
    private final Map<Character, Runnable> keyCharMap = new HashMap<>();

    public Controller() throws IOException {
        this(new DesktopAppearance());
    }

    public Controller(DesktopAppearance appearance) throws IOException {
        end = false;
        this.ui = new UI(this, appearance);
        DebugKeybinds.register(this);

        bindKey(KeyType.Escape, () -> {
            if (ui.isSearchGui() && ui.isSearchFocused()) {
                ui.focusResults();
            }
            ui.focusSidebar();
        });

        bindKey('p', ui::toggleInventoryPin);
        bindKey('P', ui::toggleInventoryPin);
        bindKey('a', ui::toggleAdvancedRecipes);
        bindKey('A', ui::toggleAdvancedRecipes);
        bindKey('h', this::showHostDialog);
        bindKey('H', this::showHostDialog);
        bindKey('j', this::showJoinDialog);
        bindKey('J', this::showJoinDialog);
        bindKey('l', () -> MultiplayerService.getInstance().leave());
        bindKey('L', () -> MultiplayerService.getInstance().leave());

        bindKey(KeyType.Backspace, () -> {
            if (ui.getActiveSection() == Section.MACHINES && ui.getMachinePanel().getMachineInfo().getChildCount() > 0) {
                ui.getMachinePanel().hidePanel();
                return;
            }

            if (!ui.isTextInputFocused()) {
                ui.focusSidebar();
            }
        });


        ui.setActiveSection(Section.FARM);
        ui.logInfo("Welcome!");
    }

    void bindDebug(char key, Runnable task) {
        bindKey(key, task);
    }

    private void bindKey(KeyType key, Runnable task) {
        keyTypeMap.put(key, task);
    }

    private void bindKey(char key, Runnable task) {
        keyCharMap.put(key, task);
    }

    public UI getUI() {
        return ui;
    }

    public void runSelected(Section section) throws IOException {
        if (section == Section.QUIT) {
            end = true;
            return;
        }
        if (!ui.isSectionAvailable(section)) {
            ui.logInfo(section.title() + " is not available yet");
            return;
        }
        ui.setActiveSection(section);
    }

    public boolean handleGlobalKey(KeyStroke k) {
        if (k == null) return false;
        MultiplayerService.Mode networkMode = MultiplayerService.getInstance().getMode();
        if ((networkMode == MultiplayerService.Mode.CLIENT || networkMode == MultiplayerService.Mode.CONNECTING)
                && k.getKeyType() == KeyType.Character
                && "12345678".indexOf(k.getCharacter()) >= 0) return false;
        if (ui.isTextInputFocused()
                && (k.getKeyType() == KeyType.Character || k.getKeyType() == KeyType.Backspace)) return false;

        if (k.getKeyType() == KeyType.Character && keyCharMap.containsKey(k.getCharacter())) {
            keyCharMap.get(k.getCharacter()).run();
            return true;
        } else if (keyTypeMap.containsKey(k.getKeyType())) {
            keyTypeMap.get(k.getKeyType()).run();
            return true;
        }

        return false;
    }

    private void showHostDialog() {
        if (UI.gui == null) return;
        TextInputWindow dialog = new TextInputWindow(UI.gui, UI.gui.getScreen().getTerminalSize(),
                "Host Multiplayer", "Port", "47653", value -> {
            try {
                int port = Integer.parseInt(value);
                int boundPort = MultiplayerService.getInstance().host(port);
                ui.logInfo("Hosting multiplayer on port " + boundPort);
            } catch (IOException | RuntimeException exception) {
                ui.logInfo("Could not host multiplayer: " + exception.getMessage());
            }
        });
        UI.gui.addWindow(dialog);
        UI.gui.moveToTop(dialog);
    }

    private void showJoinDialog() {
        if (UI.gui == null) return;
        TextInputWindow dialog = new TextInputWindow(UI.gui, UI.gui.getScreen().getTerminalSize(),
                "Join Multiplayer", "Host address and port (host:port)", "127.0.0.1:47653",
                value -> {
                    try {
                        int separator = value.lastIndexOf(':');
                        if (separator <= 0 || separator == value.length() - 1) {
                            throw new IllegalArgumentException("Use host:port, for example 127.0.0.1:47653");
                        }
                        String host = value.substring(0, separator);
                        if (host.startsWith("[") && host.endsWith("]")) {
                            host = host.substring(1, host.length() - 1);
                        }
                        int port = Integer.parseInt(value.substring(separator + 1));
                        MultiplayerService.getInstance().join(host, port);
                        ui.logInfo("Connecting to " + host + ":" + port);
                    } catch (RuntimeException exception) {
                        ui.logInfo("Could not join multiplayer: " + exception.getMessage());
                    }
                });
        UI.gui.addWindow(dialog);
        UI.gui.moveToTop(dialog);
    }
}
