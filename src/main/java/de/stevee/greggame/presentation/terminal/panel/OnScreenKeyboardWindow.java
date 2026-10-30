package de.stevee.greggame.presentation.terminal.panel;

import com.googlecode.lanterna.TerminalPosition;
import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.*;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import com.googlecode.lanterna.input.MouseAction;
import com.googlecode.lanterna.input.MouseActionType;
import de.stevee.greggame.presentation.terminal.component.HoverActionListBox;
import lombok.Getter;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class OnScreenKeyboardWindow extends BasicWindow {
    private final TextBox target;
    private final WindowBasedTextGUI gui;
    private final String originalText;
    private final StringBuilder draft;
    private final Label preview = new Label("");
    private final Label shiftStatus = new Label("Shift inactive");
    private final List<HoverActionListBox> keys = new ArrayList<>();
    private final List<String> keyLabels = new ArrayList<>();
    private boolean shiftEnabled;
    @Getter
    private boolean closed;

    public OnScreenKeyboardWindow(TextBox target, WindowBasedTextGUI gui, TerminalSize screenSize) {
        this.target = Objects.requireNonNull(target);
        this.gui = Objects.requireNonNull(gui);
        this.originalText = Objects.toString(target.getText(), "");
        this.draft = new StringBuilder(originalText);
        setHints(List.of(Hint.NO_DECORATIONS, Hint.FIXED_SIZE, Hint.MODAL));

        Panel layout = new Panel(new LinearLayout(
                Direction.VERTICAL));
        layout.addComponent(new Label("On-screen keyboard — click keys, Enter to apply, Esc to cancel"));
        layout.addComponent(preview.withBorder(Borders.singleLine("Text")));
        layout.addComponent(shiftStatus);
        Panel keyGrid = new Panel(new GridLayout(10));
        for (String row : List.of("1234567890", "qwertyuiop", "asdfghjkl_", "zxcvbnm- .")) {
            for (char character : row.toCharArray()) {
                String key = character == ' ' ? "Space" : Character.toString(character);
                addKey(keyGrid, key, () -> {
                    draft.append(shiftEnabled ? Character.toUpperCase(character) : character);
                    shiftEnabled = false;
                });
            }
        }
        addKey(keyGrid, "Shift", () -> shiftEnabled = !shiftEnabled);
        addKey(keyGrid, "Del", () -> {
            if (!draft.isEmpty()) draft.deleteCharAt(draft.length() - 1);
        });
        addKey(keyGrid, "Clear", () -> draft.setLength(0));
        addKey(keyGrid, "Cancel", this::cancel);
        addKey(keyGrid, "Enter", this::commit);
        layout.addComponent(keyGrid.withBorder(Borders.singleLine("Keys")));
        setComponent(layout);
        refreshPreview();

        int width = Math.min(screenSize.getColumns(), Math.clamp(screenSize.getColumns() - 4, 40, 78));
        int height = Math.min(screenSize.getRows(), Math.clamp(screenSize.getRows() - 2, 12, 20));
        setFixedSize(new TerminalSize(width, height));
        setPosition(new TerminalPosition(Math.max(0, (screenSize.getColumns() - width) / 2),
                Math.max(0, (screenSize.getRows() - height) / 2)));
    }

    private void addKey(Panel grid, String label, Runnable action) {
        HoverActionListBox key = new HoverActionListBox();
        key.setPreferredSize(new TerminalSize(Math.max(4, label.length() + 2), 1));
        key.addItem(label, () -> {
            if (closed) return;
            action.run();
            refreshPreview();
        });
        keys.add(key);
        keyLabels.add(label);
        grid.addComponent(key);
    }

    private void refreshPreview() {
        preview.setText(draft.toString());
        shiftStatus.setText(shiftEnabled ? "Shift active for the next letter" : "Shift inactive");
        invalidate();
    }

    private void commit() {
        if (closed) return;
        target.setText(draft.toString());
        closeDialog();
    }

    private void cancel() {
        if (closed) return;
        target.setText(originalText);
        closeDialog();
    }

    public void dismiss() {
        cancel();
    }

    private void closeDialog() {
        closed = true;
        gui.removeWindow(this);
    }

    @Override
    public boolean handleInput(KeyStroke key) {
        if (key instanceof MouseAction mouse) {
            if (mouse.getActionType() == MouseActionType.CLICK_RELEASE) {
                for (HoverActionListBox control : keys) {
                    if (control.containsGlobalPosition(mouse.getPosition())) {
                        if (mouse.getButton() == 1 && control.selectByMouse(mouse)) {
                            control.activateSelectedByMouse();
                        }
                        return true;
                    }
                }
            }
            return true;
        }
        if (key.getKeyType() == KeyType.Escape) {
            cancel();
            return true;
        }
        if (key.getKeyType() == KeyType.Enter) {
            commit();
            return true;
        }
        if (key.getKeyType() == KeyType.Backspace) {
            if (!draft.isEmpty()) draft.deleteCharAt(draft.length() - 1);
            refreshPreview();
            return true;
        }
        if (key.getKeyType() == KeyType.Character && !key.isCtrlDown() && !key.isAltDown()) {
            char character = key.getCharacter();
            if (!Character.isISOControl(character)) {
                draft.append(character);
                refreshPreview();
            }
            return true;
        }
        return true;
    }

    public void focusDefault() {
        if (!keys.isEmpty()) keys.getFirst().takeFocus();
    }

    public HoverActionListBox getKey(String label) {
        for (int index = 0; index < keyLabels.size(); index++) {
            if (keyLabels.get(index).equals(label)) return keys.get(index);
        }
        return null;
    }
}
