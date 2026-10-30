package de.stevee.greggame.presentation.terminal.window;

import com.googlecode.lanterna.gui2.BasicWindow;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import com.googlecode.lanterna.input.MouseAction;
import de.stevee.greggame.application.Controller;

import java.util.List;

public class GameWindow extends BasicWindow {
    private final Controller controller;

    public GameWindow(Controller controller) {
        this.controller = controller;

        setHints(List.of(Hint.FULL_SCREEN, Hint.NO_DECORATIONS, Hint.FIXED_SIZE));
        setComponent(controller.getUI().getRoot());
    }

    @Override
    public boolean handleInput(KeyStroke key) {
        if (controller.getUI().isTutorialActive()) {
            return controller.getUI().handleTutorialInput(key);
        }
        if (key instanceof MouseAction mouse) {
            return controller.getUI().handleMouseInput(mouse);
        }
        controller.getUI().observeModifiers(key);
        if (key.getKeyType() == KeyType.Tab && controller.getUI().handleTab()) return true;
        if (key.isShiftDown() && (key.getKeyType() == KeyType.ArrowUp
                || key.getKeyType() == KeyType.ArrowDown
                || key.getKeyType() == KeyType.ArrowLeft
                || key.getKeyType() == KeyType.ArrowRight)
                && controller.getUI().navigateFocusedList(key.getKeyType())) {
            return true;
        }
        if (key.getKeyType() == KeyType.F10 && key.isShiftDown()) {
            controller.getUI().openContextMenuForFocused();
            return true;
        }
        if (key.getKeyType() == KeyType.Enter && controller.getUI().activateCraftWithMultiplier()) {
            return true;
        }
        if (controller.handleGlobalKey(key)) {
            return true;
        }

        return super.handleInput(key);
    }
}
