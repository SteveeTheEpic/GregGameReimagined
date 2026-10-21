package de.stevee.Windows.Panels;

import com.googlecode.lanterna.TerminalPosition;
import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.BasicWindow;
import com.googlecode.lanterna.gui2.Borders;
import com.googlecode.lanterna.gui2.Label;
import com.googlecode.lanterna.gui2.LinearLayout;
import com.googlecode.lanterna.gui2.Direction;
import com.googlecode.lanterna.gui2.Panel;
import com.googlecode.lanterna.gui2.TextBox;
import com.googlecode.lanterna.gui2.WindowBasedTextGUI;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import com.googlecode.lanterna.input.MouseAction;
import com.googlecode.lanterna.input.MouseActionType;
import de.stevee.API.Render.UI.Component.HoverActionListBox;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

public final class ConfirmationWindow extends BasicWindow {
    private final WindowBasedTextGUI gui;
    private final Consumer<Boolean> decision;
    private final HoverActionListBox choices = new HoverActionListBox();
    private boolean closed;

    public ConfirmationWindow(WindowBasedTextGUI gui, TerminalSize screenSize, String title,
                              String message, Consumer<Boolean> decision) {
        this.gui = Objects.requireNonNull(gui);
        this.decision = Objects.requireNonNull(decision);
        setHints(List.of(Hint.NO_DECORATIONS, Hint.FIXED_SIZE, Hint.MODAL));
        int width = Math.min(screenSize.getColumns(), Math.max(24, Math.min(64, screenSize.getColumns() - 2)));
        int height = Math.min(screenSize.getRows(), 8);
        Panel content = new Panel(new LinearLayout(Direction.VERTICAL));
        TextBox explanation = new TextBox(new TerminalSize(Math.max(1, width - 4), 2),
                message, TextBox.Style.MULTI_LINE);
        explanation.setReadOnly(true);
        content.addComponent(explanation);
        choices.addItem("Yes", () -> finish(true));
        choices.addItem("No", () -> finish(false));
        choices.setSelectedIndex(1);
        content.addComponent(choices.withBorder(Borders.singleLine(title)));
        setComponent(content);
        setFixedSize(new TerminalSize(width, height));
        setPosition(new TerminalPosition(Math.max(0, (screenSize.getColumns() - width) / 2),
                Math.max(0, (screenSize.getRows() - height) / 2)));
    }

    @Override
    public boolean handleInput(KeyStroke key) {
        if (key instanceof MouseAction mouse) {
            if (mouse.getActionType() == MouseActionType.CLICK_RELEASE) {
                if (contains(mouse.getPosition())) {
                    if (mouse.getButton() == 1 && choices.selectByMouse(mouse)) choices.activateSelectedByMouse();
                } else {
                    finish(false);
                }
            }
            return true;
        }
        if (key.getKeyType() == KeyType.Escape) {
            finish(false);
            return true;
        }
        if (key.getKeyType() == KeyType.Enter) {
            choices.runSelectedItem();
            return true;
        }
        return super.handleInput(key);
    }

    private boolean contains(TerminalPosition position) {
        TerminalPosition origin = getPosition();
        return position.getColumn() >= origin.getColumn() && position.getRow() >= origin.getRow()
                && position.getColumn() < origin.getColumn() + getSize().getColumns()
                && position.getRow() < origin.getRow() + getSize().getRows();
    }

    private void finish(boolean accepted) {
        if (closed) return;
        closed = true;
        gui.removeWindow(this);
        decision.accept(accepted);
    }
}
