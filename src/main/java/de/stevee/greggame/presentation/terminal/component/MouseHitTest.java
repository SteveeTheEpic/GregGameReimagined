package de.stevee.greggame.presentation.terminal.component;

import com.googlecode.lanterna.TerminalPosition;
import com.googlecode.lanterna.gui2.AbstractListBox;
import com.googlecode.lanterna.gui2.Component;

public final class MouseHitTest {
    private MouseHitTest() { }

    public static boolean contains(Component component, TerminalPosition point) {
        var origin = component.getGlobalPosition();
        var size = component.getSize();
        return origin != null && size != null
                && point.getColumn() >= origin.getColumn() && point.getRow() >= origin.getRow()
                && point.getColumn() < origin.getColumn() + size.getColumns()
                && point.getRow() < origin.getRow() + size.getRows();
    }

    static int rowAt(AbstractListBox<?, ?> list, TerminalPosition point, TerminalPosition scrollOffset) {
        if (list.getItemCount() == 0 || !contains(list, point)) return -1;
        int row = point.getRow() - list.getGlobalPosition().getRow() - scrollOffset.getRow();
        return row >= 0 && row < list.getItemCount() ? row : -1;
    }
}
