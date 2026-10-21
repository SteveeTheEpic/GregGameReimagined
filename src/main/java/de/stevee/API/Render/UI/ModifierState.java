package de.stevee.API.Render.UI;

import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.MouseAction;
import de.stevee.API.Craft.CraftMultiplier;

public final class ModifierState {
    private static final long KEYBOARD_MODIFIER_TIMEOUT_NANOS = 5_000_000_000L;
    private boolean keyboardControlDown;
    private boolean keyboardAltDown;
    private long lastKeyboardEventNanos;

    public synchronized void observe(KeyStroke key) {
        if (key == null || key instanceof MouseAction) return;
        keyboardControlDown = key.isCtrlDown();
        keyboardAltDown = key.isAltDown();
        lastKeyboardEventNanos = System.nanoTime();
    }

    public synchronized long quantityMultiplier() {
        expireKeyboardModifiers();
        return CraftMultiplier.effective(1, keyboardControlDown, keyboardAltDown);
    }

    public synchronized long quantityMultiplier(long customMultiplier) {
        expireKeyboardModifiers();
        return CraftMultiplier.effective(customMultiplier, keyboardControlDown, keyboardAltDown);
    }

    public synchronized boolean isControlEnabled() {
        expireKeyboardModifiers();
        return keyboardControlDown;
    }

    public synchronized boolean isAltEnabled() {
        expireKeyboardModifiers();
        return keyboardAltDown;
    }

    public synchronized void resetKeyboardModifiers() {
        keyboardControlDown = false;
        keyboardAltDown = false;
        lastKeyboardEventNanos = 0;
    }

    public synchronized void reset() {
        resetKeyboardModifiers();
    }

    private void expireKeyboardModifiers() {
        if (System.nanoTime() - lastKeyboardEventNanos > KEYBOARD_MODIFIER_TIMEOUT_NANOS) {
            keyboardControlDown = false;
            keyboardAltDown = false;
        }
    }
}
