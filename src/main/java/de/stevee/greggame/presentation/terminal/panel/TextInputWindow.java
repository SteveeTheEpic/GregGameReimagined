package de.stevee.greggame.presentation.terminal.panel;

import com.googlecode.lanterna.TerminalPosition;
import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.BasicWindow;
import com.googlecode.lanterna.gui2.Borders;
import com.googlecode.lanterna.gui2.Label;
import com.googlecode.lanterna.gui2.Panel;
import com.googlecode.lanterna.gui2.TextBox;
import com.googlecode.lanterna.gui2.WindowBasedTextGUI;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import com.googlecode.lanterna.input.MouseAction;
import com.googlecode.lanterna.input.MouseActionType;
import de.stevee.greggame.presentation.terminal.component.HoverActionListBox;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

public final class TextInputWindow extends BasicWindow {
    private final WindowBasedTextGUI gui;
    private final TextBox input;
    private final HoverActionListBox controls = new HoverActionListBox();
    private final Consumer<String> onSubmit;
    private boolean closed;

    public TextInputWindow(WindowBasedTextGUI gui, TerminalSize screenSize,
                           String title, String description, String initialValue,
                           Consumer<String> onSubmit) {
        this.gui = Objects.requireNonNull(gui);
        this.onSubmit = Objects.requireNonNull(onSubmit);
        setHints(List.of(Hint.NO_DECORATIONS, Hint.FIXED_SIZE, Hint.MODAL));
        Panel content = new Panel(new com.googlecode.lanterna.gui2.LinearLayout(
                com.googlecode.lanterna.gui2.Direction.VERTICAL));
        content.addComponent(new Label(description + " — type a name, Enter to confirm, Escape to cancel"));
        input = new TextBox(new TerminalSize(Math.clamp(screenSize.getColumns() - 6, 10, 60), 1),
                Objects.requireNonNullElse(initialValue, ""));
        content.addComponent(input.withBorder(Borders.singleLine(title)));
        controls.addItem("Create", this::submit);
        controls.addItem("Cancel", this::closeDialog);
        content.addComponent(controls.withBorder(Borders.singleLine("Actions")));
        setComponent(content);
        int width = Math.clamp(Math.min(68, screenSize.getColumns() - 2), 24, screenSize.getColumns());
        int height = Math.min(screenSize.getRows(), 8);
        setFixedSize(new TerminalSize(width, height));
        setPosition(new TerminalPosition(Math.max(0, (screenSize.getColumns() - width) / 2),
                Math.max(0, (screenSize.getRows() - height) / 2)));
    }

    @Override
    public boolean handleInput(KeyStroke key) {
        if (key instanceof MouseAction mouse) {
            if (mouse.getActionType() == MouseActionType.CLICK_RELEASE) {
                if (input.getGlobalPosition() != null && contains(input, mouse.getPosition())) {
                    OnScreenKeyboardWindow keyboard =
                            new OnScreenKeyboardWindow(input, gui, gui.getScreen().getTerminalSize());
                    gui.addWindow(keyboard);
                    gui.moveToTop(keyboard);
                } else if (controls.selectByMouse(mouse) && mouse.getButton() == 1) {
                    controls.activateSelectedByMouse();
                }
            }
            return true;
        }
        if (key.getKeyType() == KeyType.Escape) {
            closeDialog();
            return true;
        }
        if (key.getKeyType() == KeyType.Enter) {
            submit();
            return true;
        }
        if (key.getKeyType() == KeyType.Backspace) {
            String value = Objects.toString(input.getText(), "");
            if (!value.isEmpty()) input.setText(value.substring(0, value.length() - 1));
            return true;
        }
        if (key.getKeyType() == KeyType.Character && !key.isCtrlDown() && !key.isAltDown()) {
            char character = key.getCharacter();
            if (!Character.isISOControl(character)) input.setText(input.getText() + character);
            return true;
        }
        return true;
    }

    private static boolean contains(com.googlecode.lanterna.gui2.Component component,
                                    TerminalPosition position) {
        TerminalPosition origin = component.getGlobalPosition();
        TerminalSize size = component.getSize();
        return origin != null && position.getColumn() >= origin.getColumn()
                && position.getRow() >= origin.getRow()
                && position.getColumn() < origin.getColumn() + size.getColumns()
                && position.getRow() < origin.getRow() + size.getRows();
    }

    private void submit() {
        if (closed) return;
        onSubmit.accept(Objects.toString(input.getText(), "").trim());
        close();
    }

    private void closeDialog() {
        if (closed) return;
        closed = true;
        gui.removeWindow(this);
    }
}
