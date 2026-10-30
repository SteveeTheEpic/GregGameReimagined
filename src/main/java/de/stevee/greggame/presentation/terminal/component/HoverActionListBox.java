package de.stevee.greggame.presentation.terminal.component;

import com.googlecode.lanterna.gui2.ActionListBox;
import com.googlecode.lanterna.gui2.Interactable;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.MouseAction;
import com.googlecode.lanterna.input.MouseActionType;
import com.googlecode.lanterna.TerminalPosition;

import java.util.ArrayList;
import java.util.List;

public class HoverActionListBox extends ActionListBox {
    List<Listener> listeners = new ArrayList<>();

    @Override
    public Interactable.Result handleKeyStroke(KeyStroke keyStroke) {
        int oldIndex = getSelectedIndex();

        Interactable.Result result = super.handleKeyStroke(keyStroke);
        int newIndex = getSelectedIndex();

        if (newIndex != oldIndex) {
            for (Listener listener : listeners) {
                listener.onIndexChange(newIndex);
            }
        }

        return result;
    }

    public void addListener(Listener listener) {
        listeners.add(listener);
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    public boolean containsGlobalPosition(TerminalPosition position) {
        TerminalPosition origin = getGlobalPosition();
        var size = getSize();
        return origin != null && position.getColumn() >= origin.getColumn()
                && position.getRow() >= origin.getRow()
                && position.getColumn() < origin.getColumn() + size.getColumns()
                && position.getRow() < origin.getRow() + size.getRows();
    }

    public boolean selectByMouse(MouseAction action) {
        if (!containsGlobalPosition(action.getPosition()) || getItemCount() == 0) return false;
        int oldIndex = getSelectedIndex();
        int index = getIndexByMouseAction(new MouseAction(MouseActionType.CLICK_DOWN,
                action.getButton(), action.getPosition()));
        if (index < 0 || index >= getItemCount()) return false;
        takeFocus();
        setSelectedIndex(index);
        if (oldIndex != index) notifySelection(index);
        return true;
    }

    public void activateSelectedByMouse() {
        if (getSelectedIndex() >= 0 && getSelectedIndex() < getItemCount()) runSelectedItem();
    }

    public void navigateBy(int offset) {
        if (getItemCount() == 0) return;
        int oldIndex = Math.max(getSelectedIndex(), 0);
        int nextIndex = Math.clamp(oldIndex + offset, 0, getItemCount() - 1);
        setSelectedIndex(nextIndex);
        if (oldIndex != nextIndex) notifySelection(nextIndex);
    }

    private void notifySelection(int index) {
        for (Listener listener : listeners) listener.onIndexChange(index);
    }

    public interface Listener {
        void onIndexChange(int newIndex);
    }
}
