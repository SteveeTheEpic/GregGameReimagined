package de.stevee.greggame.presentation.terminal.panel;

import com.googlecode.lanterna.TerminalPosition;
import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.TextColor;
import com.googlecode.lanterna.gui2.*;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import com.googlecode.lanterna.input.MouseAction;
import com.googlecode.lanterna.input.MouseActionType;
import de.stevee.greggame.application.service.TutorialService;
import de.stevee.greggame.presentation.terminal.component.HoverActionListBox;

import java.util.Set;

public final class TutorialOverlay extends BasicWindow {
    private final WindowBasedTextGUI gui;
    private final Runnable onComplete;
    private final Panel content = new Panel(new LinearLayout(Direction.VERTICAL));
    private final HoverActionListBox navigation = new HoverActionListBox();
    private TextBox explanation;

    public TutorialOverlay(WindowBasedTextGUI gui, Runnable onComplete) {
        this.gui = gui;
        this.onComplete = onComplete;
        setHints(Set.of(Hint.NO_DECORATIONS, Hint.FIXED_SIZE, Hint.MODAL));
        setComponent(content.withBorder(Borders.doubleLine("Welcome — Tutorial")));
        refresh();
    }

    public void refresh() {
        content.removeAllComponents();
        var tutorial = TutorialService.getInstance();
        var step = tutorial.getStep();
        if (step == null) return;
        TerminalSize screen = gui.getScreen().getTerminalSize();
        int columns = Math.max(1, screen.getColumns());
        int rows = Math.max(1, screen.getRows());
        int width = Math.clamp(columns - 2, 1, 64);
        int height = Math.clamp(rows - 2, 1, 16);
        int bodyWidth = Math.max(1, width - 4);
        int bodyHeight = Math.max(1, height - 9);
        setFixedSize(new TerminalSize(width, height));
        setPosition(new TerminalPosition(Math.max(0, (columns - width) / 2),
                Math.max(0, (rows - height) / 2)));

        Label title = new Label("%d / %d — %s".formatted(
                tutorial.getCurrentStep() + 1, tutorial.getSteps().size(), step.title()));
        title.setForegroundColor(TextColor.ANSI.CYAN_BRIGHT);
        content.addComponent(title);
        explanation = new TextBox(new TerminalSize(bodyWidth, bodyHeight),
                step.instruction(), TextBox.Style.MULTI_LINE);
        explanation.setReadOnly(true);
        explanation.setVerticalFocusSwitching(false);
        explanation.setHorizontalFocusSwitching(false);
        content.addComponent(explanation);
        navigation.clearItems();
        if (tutorial.getCurrentStep() > 0) {
            navigation.addItem("Previous", () -> {
                tutorial.previous();
                refresh();
            });
        }
        navigation.addItem(tutorial.getCurrentStep() + 1 == tutorial.getSteps().size()
                ? "Finish tutorial" : "Continue", this::advance);
        navigation.addItem("Skip tutorial", this::skip);
        content.addComponent(navigation.withBorder(Borders.singleLine("Tutorial controls")));
        content.addComponent(new Label("Keyboard: Up/Down scroll, Enter continues, Left/Backspace goes back, Escape skips"));
        content.invalidate();
    }

    public boolean handleTutorialInput(KeyStroke key) {
        if (key == null) return true;
        if (key instanceof MouseAction mouse) {
            if (mouse.getActionType() == MouseActionType.CLICK_RELEASE && contains(mouse.getPosition())) {
                if (mouse.getButton() == 1 && navigation.selectByMouse(mouse)) {
                    navigation.activateSelectedByMouse();
                }
            }
            return true;
        }
        if (key.getKeyType() == KeyType.ArrowUp || key.getKeyType() == KeyType.ArrowDown
                || key.getKeyType() == KeyType.PageUp || key.getKeyType() == KeyType.PageDown) {
            explanation.takeFocus();
            int repeats = key.isShiftDown() ? 5 : 1;
            for (int index = 0; index < repeats; index++) explanation.handleInput(key);
            return true;
        }
        TutorialService tutorial = TutorialService.getInstance();
        if (key.getKeyType() == KeyType.Enter
                || key.getKeyType() == KeyType.Character && key.getCharacter() == ' ') {
            advance();
        } else if (key.getKeyType() == KeyType.ArrowLeft || key.getKeyType() == KeyType.Backspace) {
            tutorial.previous();
            refresh();
        } else if (key.getKeyType() == KeyType.Escape) {
            skip();
        }
        return true;
    }

    private void advance() {
        TutorialService tutorial = TutorialService.getInstance();
        tutorial.advance();
        if (tutorial.isCompleted()) {
            gui.removeWindow(this);
            onComplete.run();
        } else {
            refresh();
        }
    }

    private void skip() {
        TutorialService.getInstance().skip();
        gui.removeWindow(this);
        onComplete.run();
    }

    private boolean contains(TerminalPosition position) {
        TerminalPosition origin = getPosition();
        return position.getColumn() >= origin.getColumn() && position.getRow() >= origin.getRow()
                && position.getColumn() < origin.getColumn() + getSize().getColumns()
                && position.getRow() < origin.getRow() + getSize().getRows();
    }

    @Override
    public boolean handleInput(KeyStroke key) {
        return handleTutorialInput(key);
    }
}
