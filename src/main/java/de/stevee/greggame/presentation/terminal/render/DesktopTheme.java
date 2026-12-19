package de.stevee.greggame.presentation.terminal.render;

import com.googlecode.lanterna.TextColor;
import com.googlecode.lanterna.graphics.PropertyTheme;
import com.googlecode.lanterna.gui2.Component;
import de.stevee.greggame.domain.energy.Energy.VF;
import de.stevee.greggame.shared.appearance.VoltageTheme;

import java.util.EnumMap;
import java.util.Map;
import java.util.Properties;

public final class DesktopTheme extends PropertyTheme {
    private static final Map<VF, DesktopTheme> THEMES = createThemes();
    private static final TextColor MIXED = new TextColor.RGB(255, 190, 80);

    private final VF tier;
    private final TextColor text;
    private final TextColor accent;
    private final TextColor ready;
    private final TextColor blocked;
    private final TextColor surface;
    private final TextColor highlight;

    private DesktopTheme(VF tier, VoltageTheme palette) {
        super(properties(palette), false);
        this.tier = tier;
        text = rgb(palette.text());
        accent = rgb(palette.accent());
        ready = rgb(palette.ready());
        blocked = rgb(palette.blocked());
        surface = rgb(palette.surface());
        highlight = rgb(palette.highlight());
    }

    public VF tier() { return tier; }

    public static DesktopTheme forTier(VF tier) {
        return THEMES.get(tier);
    }

    public static TextColor semantic(Component component, TextColor color) {
        if (!(component.getTheme() instanceof DesktopTheme theme)) return color;
        if (MIXED.equals(color)) return theme.accent;
        if (!(color instanceof TextColor.ANSI ansi)) return color;
        return switch (ansi) {
            case WHITE, WHITE_BRIGHT -> theme.text;
            case CYAN, CYAN_BRIGHT, YELLOW, YELLOW_BRIGHT -> theme.accent;
            case GREEN, GREEN_BRIGHT -> theme.ready;
            case RED, RED_BRIGHT, MAGENTA, MAGENTA_BRIGHT -> theme.blocked;
            default -> color;
        };
    }

    public static TextColor listBackground(Component component, boolean focusedSelection) {
        if (component.getTheme() instanceof DesktopTheme theme) {
            return focusedSelection ? theme.highlight : theme.surface;
        }
        return focusedSelection ? TextColor.ANSI.BLUE : TextColor.ANSI.BLACK;
    }

    private static Map<VF, DesktopTheme> createThemes() {
        var themes = new EnumMap<VF, DesktopTheme>(VF.class);
        for (VF tier : VF.values()) themes.put(tier, new DesktopTheme(tier, VoltageTheme.forTier(tier)));
        return Map.copyOf(themes);
    }

    private static Properties properties(VoltageTheme palette) {
        var props = new Properties();
        style(props, "", "", palette.text(), palette.background(), "");
        style(props, "", "[SELECTED]", palette.text(), palette.highlight(), "BOLD");
        style(props, "", "[ACTIVE]", palette.background(), palette.accent(), "BOLD");
        style(props, "", "[PRELIGHT]", palette.accent(), palette.raised(), "BOLD");
        style(props, "", "[INSENSITIVE]", palette.muted(), palette.background(), "");
        String gui = "com.googlecode.lanterna.gui2.";
        style(props, gui + "AbstractBorder.", "", palette.border(), palette.background(), "");
        style(props, gui + "AbstractBorder.", "[ACTIVE]", palette.accent(), palette.background(), "");
        style(props, gui + "AbstractBorder.", "[PRELIGHT]", palette.muted(), palette.background(), "");
        String corners = gui + "Borders$SingleLine.char";
        props.setProperty(corners + "[TOP_LEFT_CORNER]", "╭");
        props.setProperty(corners + "[TOP_RIGHT_CORNER]", "╮");
        props.setProperty(corners + "[BOTTOM_LEFT_CORNER]", "╰");
        props.setProperty(corners + "[BOTTOM_RIGHT_CORNER]", "╯");
        style(props, gui + "AbstractListBox.", "", palette.text(), palette.surface(), "");
        style(props, gui + "TextBox.", "", palette.text(), palette.surface(), "");
        style(props, gui + "TextBox.", "[ACTIVE]", palette.text(), palette.raised(), "");
        style(props, gui + "Button.", "", palette.accent(), palette.raised(), "BOLD");
        style(props, gui + "GUIBackdrop.", "", palette.text(), palette.background(), "");
        style(props, gui + "DefaultWindowDecorationRenderer.", "[ACTIVE]", palette.accent(), palette.background(), "BOLD");
        return props;
    }

    private static void style(Properties properties, String prefix, String state, int fg, int bg, String modifiers) {
        properties.setProperty(prefix + "foreground" + state, "#%06x".formatted(fg & 0x00ffffff));
        properties.setProperty(prefix + "background" + state, "#%06x".formatted(bg & 0x00ffffff));
        properties.setProperty(prefix + "sgr" + state, modifiers);
    }

    public static TextColor rgb(int color) {
        return new TextColor.RGB(color >> 16 & 255, color >> 8 & 255, color & 255);
    }
}
