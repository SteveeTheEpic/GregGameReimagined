package de.stevee.greggame.presentation.terminal.render;

import com.googlecode.lanterna.TextColor;

public final class CraftabilityStyle {
    private CraftabilityStyle() { }

    public static TextColor foreground(boolean craftable) {
        return craftable ? TextColor.ANSI.GREEN_BRIGHT : TextColor.ANSI.WHITE;
    }
}
