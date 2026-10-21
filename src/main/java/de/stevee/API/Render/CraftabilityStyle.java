package de.stevee.API.Render;

import com.googlecode.lanterna.TextColor;

public final class CraftabilityStyle {
    private CraftabilityStyle() { }

    public static TextColor foreground(boolean craftable) {
        return craftable ? TextColor.ANSI.GREEN_BRIGHT : TextColor.ANSI.WHITE;
    }
}
