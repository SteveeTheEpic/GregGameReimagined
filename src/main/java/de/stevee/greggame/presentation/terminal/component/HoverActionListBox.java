package de.stevee.greggame.presentation.terminal.component;

import com.googlecode.lanterna.gui2.ActionListBox;
import com.googlecode.lanterna.gui2.Interactable;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.MouseAction;
import com.googlecode.lanterna.TerminalPosition;

import java.util.ArrayList;
import java.util.List;

public class HoverActionListBox extends ActionListBox {
    private final List<Listener> listeners = new ArrayList<>();

    @Override
    public Interactable.Result handleKeyStroke(KeyStroke keyStroke) {
        int oldIndex = getSelectedIndex();

        Interactable.Result result = super.handleKeyStroke(keyStroke);
        int newIndex = getSelectedIndex();

        if (newIndex != oldIndex) notifySelection(newIndex);

        return result;
    }

    public void addListener(Listener listener) {
        listeners.add(listener);
    }

    public boolean containsGlobalPosition(TerminalPosition position) {
        return MouseHitTest.contains(this, position);
    }

    public boolean selectByMouse(MouseAction action) {
        int oldIndex = getSelectedIndex();
        int index = MouseHitTest.rowAt(this, action.getPosition(), scrollOffset);
        if (index < 0) return false;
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
