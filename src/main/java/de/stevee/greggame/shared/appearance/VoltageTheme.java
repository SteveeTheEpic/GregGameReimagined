package de.stevee.greggame.shared.appearance;

import de.stevee.greggame.domain.energy.Energy.VF;

public record VoltageTheme(String name, int background, int accent) {
    public static VoltageTheme forTier(VF tier) {
        return switch (tier) {
            case ULV -> new VoltageTheme("Copper Foundry", 0xff0b1518, 0xfff5bb75);
            case LV -> new VoltageTheme("Steel Workshop", 0xff151822, 0xffc9d6f2);
            case MV -> new VoltageTheme("Amber Circuit", 0xff221a0c, 0xffffdc68);
            case HV -> new VoltageTheme("Crimson Relay", 0xff241015, 0xffff939d);
            case EV -> new VoltageTheme("Cobalt Turbine", 0xff10192c, 0xff83bcff);
            case IV -> new VoltageTheme("Indigo Reactor", 0xff1d142d, 0xffc3a5ff);
            case LuV -> new VoltageTheme("Amethyst Core", 0xff28132a, 0xfff4a9f0);
            case ZPM -> new VoltageTheme("Solar Forge", 0xff27170d, 0xffffaa59);
            case UV -> new VoltageTheme("Emerald Array", 0xff0a2117, 0xff76f1ae);
            case UHV -> new VoltageTheme("Glacier Grid", 0xff0b202c, 0xff93eefb);
            case UEV -> new VoltageTheme("Rose Plasma", 0xff2a1620, 0xffffb0d5);
            case UIV -> new VoltageTheme("Deep Orbit", 0xff10152c, 0xff9aa9ff);
            case UMV -> new VoltageTheme("Ion Garden", 0xff19200c, 0xffc0ea74);
            case UXV -> new VoltageTheme("Void Engine", 0xff21152a, 0xffed9dff);
            case OpV -> new VoltageTheme("Event Horizon", 0xff201921, 0xffffcfaf);
            case MAX -> new VoltageTheme("White Star", 0xff1b1c20, 0xfff8fafb);
        };
    }

    public int surface() { return blend(background, accent, 10); }
    public int raised() { return blend(background, accent, 16); }
    public int border() { return blend(background, accent, 31); }
    public int highlight() { return blend(background, accent, 24); }
    public int text() { return blend(0xfff5f6fa, accent, 10); }
    public int muted() { return blend(text(), background, 23); }
    public int ready() { return blend(0xff9decc3, accent, 15); }
    public int blocked() { return blend(0xffff9e9e, accent, 12); }
    public int ripple() { return (accent & 0x00ffffff) | 0x33000000; }

    private static int blend(int base, int overlay, int percent) {
        int remaining = 100 - percent;
        int red = ((base >> 16 & 255) * remaining + (overlay >> 16 & 255) * percent) / 100;
        int green = ((base >> 8 & 255) * remaining + (overlay >> 8 & 255) * percent) / 100;
        int blue = ((base & 255) * remaining + (overlay & 255) * percent) / 100;
        return 0xff000000 | red << 16 | green << 8 | blue;
    }
}
