package de.stevee.greggame.presentation.terminal.ui;

import com.googlecode.lanterna.TerminalPosition;
import com.googlecode.lanterna.input.MouseAction;
import com.googlecode.lanterna.input.MouseActionType;
import com.googlecode.lanterna.terminal.swing.SwingTerminal;

import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;

/** Feeds Swing pointer events into the same queue as terminal keyboard input. */
public final class SwingMouseInput extends MouseAdapter {
    private final SwingTerminal terminal;

    private SwingMouseInput(SwingTerminal terminal) {
        this.terminal = terminal;
    }

    public static void install(SwingTerminal terminal) {
        var listener = new SwingMouseInput(terminal);
        terminal.addMouseListener(listener);
        terminal.addMouseWheelListener(listener);
    }

    @Override
    public void mouseClicked(MouseEvent event) {
        if (event.getButton() == MouseEvent.BUTTON1 || event.getButton() == MouseEvent.BUTTON3) {
            send(event, MouseActionType.CLICK_RELEASE, event.getButton());
        }
    }

    @Override
    public void mouseWheelMoved(MouseWheelEvent event) {
        int rotation = event.getWheelRotation();
        MouseActionType direction = rotation < 0 ? MouseActionType.SCROLL_UP : MouseActionType.SCROLL_DOWN;
        for (int i = 0; i < Math.abs(rotation); i++) send(event, direction, 0);
    }

    private void send(MouseEvent event, MouseActionType type, int button) {
        var font = terminal.getFontConfiguration();
        int column = Math.floorDiv(event.getX(), font.getFontWidth());
        int row = Math.floorDiv(event.getY(), font.getFontHeight());
        var size = terminal.getTerminalSize();
        if (column >= 0 && column < size.getColumns() && row >= 0 && row < size.getRows()) {
            terminal.addInput(new MouseAction(type, button, new TerminalPosition(column, row)));
        }
    }
}
