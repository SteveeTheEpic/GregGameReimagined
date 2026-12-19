package de.stevee.greggame.presentation.terminal.component;

import com.googlecode.lanterna.TextColor;
import com.googlecode.lanterna.gui2.Label;
import de.stevee.greggame.presentation.terminal.render.DesktopTheme;

public final class AccentLabel extends Label {
    public AccentLabel(String text) {
        super(text);
    }

    @Override protected void onBeforeDrawing() {
        var accent = DesktopTheme.semantic(this, TextColor.ANSI.CYAN_BRIGHT);
        if (!accent.equals(getForegroundColor())) setForegroundColor(accent);
        super.onBeforeDrawing();
    }
}
