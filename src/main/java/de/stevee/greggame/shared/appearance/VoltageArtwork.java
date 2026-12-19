package de.stevee.greggame.shared.appearance;

import de.stevee.greggame.domain.energy.Energy.VF;

/** The artwork geometry and framing shared by the Android and desktop renderers. */
public final class VoltageArtwork {
    public static final float WIDTH = 120;
    public static final float HEIGHT = 76;
    private final VF tier;
    private final int accent;
    private final int dark;
    private final int light;

    public VoltageArtwork(VF tier) {
        this.tier = tier;
        var palette = VoltageTheme.forTier(tier);
        accent = palette.accent();
        dark = palette.background();
        light = palette.text();
    }

    public static String name(VF tier) {
        return switch (tier) {
            case ULV -> "Steam Pipes";
            case LV -> "Workshop Press";
            case MV -> "Integrated Circuit";
            case HV -> "Transmission Tower";
            case EV -> "Turbine";
            case IV -> "Reactor Chamber";
            case LuV -> "Crystal Core";
            case ZPM -> "Fusion Ring";
            case UV -> "Solar Array";
            case UHV -> "Ice Lattice";
            case UEV -> "Space Elevator";
            case UIV -> "Orbital Station";
            case UMV -> "Greenhouse";
            case UXV -> "Void Engine";
            case OpV -> "Event Horizon";
            case MAX -> "White Star";
        };
    }

    public void draw(Surface canvas, int width, int height, int artWidth, int artHeight) {
        float scale = Math.min(artWidth / WIDTH, Math.min(artHeight, height) / HEIGHT);
        if (scale <= 0) return;
        canvas.save();
        canvas.translate(width - WIDTH * scale, (height - HEIGHT * scale) * 0.32f);
        canvas.scale(scale);
        canvas.glow(tint(accent, 54), tint(accent, 0), 75, 36, 144,
                WIDTH - width / scale, -height / scale, WIDTH, height / scale);
        switch (tier) {
            case ULV -> steamPipes(canvas);
            case LV -> workshopPress(canvas);
            case MV -> circuit(canvas);
            case HV -> powerPylon(canvas);
            case EV -> turbine(canvas);
            case IV -> reactor(canvas);
            case LuV -> crystal(canvas);
            case ZPM -> fusionRing(canvas);
            case UV -> solarArray(canvas);
            case UHV -> iceLattice(canvas);
            case UEV -> spaceElevator(canvas);
            case UIV -> orbitalStation(canvas);
            case UMV -> greenhouse(canvas);
            case UXV -> voidEngine(canvas);
            case OpV -> eventHorizon(canvas);
            case MAX -> whiteStar(canvas);
        }
        canvas.restore();
    }

    private void steamPipes(Surface c) {
        int copper = tint(accent, 178);
        poly(c, copper, 12, 11, 62, 39, 62, 39, 38, 68, 38);
        poly(c, dark, 7, 11, 62, 39, 62, 39, 38, 68, 38);
        poly(c, tint(accent, 171), 10, 19, 19, 19, 45, 57, 45, 57, 63, 104, 63);
        poly(c, dark, 5, 19, 19, 19, 45, 57, 45, 57, 63, 104, 63);
        poly(c, copper, 8, 92, 61, 92, 45, 101, 45);
        poly(c, dark, 4, 92, 61, 92, 45, 101, 45);
        box(c, 8, 56, 13, 68, copper, 1.5f);
        box(c, 13, 16, 25, 21, copper, 1.5f);
        box(c, 99, 40, 104, 50, copper, 1.5f);
        box(c, 101, 57, 107, 69, copper, 1.5f);
        box(c, 25, 53, 31, 70, accent, 2);
        box(c, 50, 34, 55, 46, accent, 2);
        box(c, 72, 57, 77, 69, accent, 2);
        box(c, 65, 29, 71, 47, copper, 2);
        for (int x = 73; x <= 93; x += 10) {
            c.cubic(tint(light, 220 - (x - 73) * 4), 2.4f,
                    x, 31, x + 15, 22, x - 6, 21, x + 6, 12);
        }
    }

    private void workshopPress(Surface c) {
        box(c, 22, 59, 98, 66, tint(accent, 170), 2);
        box(c, 27, 12, 93, 23, tint(accent, 200), 3);
        box(c, 30, 22, 36, 59, tint(accent, 143), 1);
        box(c, 84, 22, 90, 59, tint(accent, 143), 1);
        box(c, 51, 23, 69, 38, accent, 3);
        box(c, 57, 37, 63, 47, light, 1);
        box(c, 45, 47, 75, 52, accent, 2);
        box(c, 48, 55, 72, 59, light, 1);
        line(c, 13, 55, 23, 55, tint(accent, 91), 2);
        line(c, 97, 55, 107, 55, tint(accent, 91), 2);
    }

    private void circuit(Surface c) {
        box(c, 43, 20, 77, 56, tint(accent, 148), 4);
        box(c, 47, 24, 73, 52, dark, 3);
        box(c, 53, 30, 67, 46, accent, 2);
        for (int y = 26; y <= 50; y += 8) {
            int end = y + (y < 39 ? -5 : 5);
            poly(c, tint(accent, 195), 1.8f, 43, y, 31, y, 25, end, 14, end);
            poly(c, tint(accent, 195), 1.8f, 77, y, 92, y, 98, end, 107, end);
            dot(c, 14, end, 2.5f, light);
            dot(c, 107, end, 2.5f, light);
        }
    }

    private void powerPylon(Surface c) {
        poly(c, accent, 2.6f, 42, 67, 55, 17, 60, 10, 65, 17, 79, 67);
        poly(c, tint(accent, 160), 1.5f, 42, 66, 73, 49, 50, 38, 67, 26, 56, 18);
        poly(c, tint(accent, 160), 1.5f, 79, 66, 47, 49, 70, 38, 53, 26, 64, 18);
        line(c, 40, 25, 80, 25, accent, 2.6f);
        line(c, 34, 38, 86, 38, accent, 2.6f);
        box(c, 35, 66, 48, 70, tint(accent, 187), 1.2f);
        box(c, 73, 66, 86, 70, tint(accent, 187), 1.2f);
        poly(c, light, 2, 27, 25, 20, 33, 28, 33, 20, 43);
        poly(c, light, 2, 100, 25, 92, 33, 100, 33, 92, 43);
    }

    private void turbine(Surface c) {
        circle(c, 60, 38, 29, tint(accent, 193), 2.5f);
        circle(c, 60, 38, 24, tint(accent, 105), 1);
        c.save();
        for (int i = 0; i < 6; i++) {
            polygon(c, tint(accent, 186), 60, 36, 63, 17, 74, 22, 66, 34);
            c.rotate(60, 60, 38);
        }
        c.restore();
        dot(c, 60, 38, 6, light);
        line(c, 12, 31, 25, 31, accent, 1.8f);
        line(c, 95, 45, 109, 45, accent, 1.8f);
    }

    private void reactor(Surface c) {
        box(c, 38, 13, 82, 63, tint(accent, 196), 9);
        box(c, 42, 18, 78, 58, dark, 6);
        box(c, 48, 24, 72, 52, tint(accent, 132), 4);
        box(c, 56, 22, 64, 54, light, 4);
        for (int y = 26; y <= 50; y += 12) {
            poly(c, tint(accent, 171), 2, 17, y + 5, 27, y, 38, y);
            poly(c, tint(accent, 171), 2, 82, y, 93, y, 103, y + 5);
        }
    }

    private void crystal(Surface c) {
        polygon(c, tint(accent, 105), 60, 7, 77, 26, 73, 51, 60, 68, 45, 51, 42, 26);
        polygon(c, tint(accent, 122), 60, 7, 59, 29, 42, 26);
        polygon(c, tint(accent, 210), 60, 7, 77, 26, 59, 29);
        polygon(c, tint(accent, 202), 59, 29, 73, 51, 60, 68);
        poly(c, light, 1.6f, 60, 7, 77, 26, 73, 51, 60, 68, 45, 51, 42, 26, 60, 7, 59, 29, 60, 68);
        poly(c, tint(light, 170), 1.2f, 42, 26, 59, 29, 77, 26);
        spark(c, 28, 24, 5);
        spark(c, 91, 50, 6);
    }

    private void fusionRing(Surface c) {
        oval(c, 19, 16, 101, 60, tint(accent, 107), 2);
        oval(c, 30, 21, 90, 55, tint(accent, 205), 2);
        dot(c, 60, 38, 15, tint(accent, 79));
        dot(c, 60, 38, 10, accent);
        dot(c, 60, 38, 5, light);
        dot(c, 21, 31, 3.4f, light);
        dot(c, 92, 48, 3.4f, light);
        spark(c, 95, 16, 5);
    }

    private void solarArray(Surface c) {
        polygon(c, tint(accent, 116), 19, 27, 51, 27, 43, 53, 11, 53);
        polygon(c, tint(accent, 116), 68, 27, 100, 27, 108, 53, 76, 53);
        for (int i = 0; i < 5; i++) {
            line(c, 19 + i * 8, 27, 11 + i * 8, 53, tint(accent, 230), 1.2f);
            line(c, 68 + i * 8, 27, 76 + i * 8, 53, tint(accent, 230), 1.2f);
        }
        poly(c, accent, 1.5f, 19, 27, 51, 27, 43, 53, 11, 53, 19, 27);
        poly(c, accent, 1.5f, 68, 27, 100, 27, 108, 53, 76, 53, 68, 27);
        line(c, 15, 40, 47, 40, accent, 1.2f);
        line(c, 72, 40, 104, 40, accent, 1.2f);
        poly(c, light, 2, 48, 43, 60, 43, 60, 60, 73, 60);
        line(c, 60, 43, 72, 43, light, 2);
        dot(c, 73, 60, 2, light);
        spark(c, 60, 17, 5);
    }

    private void iceLattice(Surface c) {
        c.save();
        for (int i = 0; i < 6; i++) {
            line(c, 60, 38, 60, 10, tint(accent, 230), 2.2f);
            poly(c, light, 1.8f, 51, 17, 60, 25, 69, 17);
            line(c, 60, 10, 76, 14, tint(accent, 78), 1);
            c.rotate(60, 60, 38);
        }
        c.restore();
        dot(c, 60, 38, 4, light);
        spark(c, 26, 48, 4);
        spark(c, 94, 28, 4);
    }

    private void spaceElevator(Surface c) {
        dot(c, 47, 49, 22, tint(accent, 75));
        polygon(c, tint(accent, 103), 28, 46, 36, 36, 46, 35, 51, 41, 45, 46, 42, 54, 35, 53);
        polygon(c, tint(accent, 82), 47, 56, 54, 48, 62, 49, 66, 55, 59, 64, 50, 66, 52, 61);
        c.arc(tint(light, 88), 1.1f, 28, 30, 66, 68, 79, 104);
        circle(c, 47, 49, 22, tint(accent, 217), 1.8f);

        // Draw the tether radially from the planet's upper-right surface.
        c.save();
        c.rotate(47, 63, 34);
        line(c, 61.6f, 8, 61.6f, 32, tint(accent, 138), 1);
        line(c, 64.4f, 8, 64.4f, 32, light, 1.4f);

        box(c, 50, 3, 76, 7, tint(accent, 190), 1);
        for (int x = 54; x <= 72; x += 3) {
            line(c, x, 3.5f, x, 6.5f, dark, 0.8f);
        }
        box(c, 58, 0, 68, 10, accent, 2);
        box(c, 60, 2, 66, 5, dark, 1);
        line(c, 61, 8, 65, 8, light, 1);

        polygon(c, accent, 63, 13, 67, 17, 67, 22, 65, 24, 61, 24, 59, 22, 59, 17);
        box(c, 60.5f, 17, 65.5f, 20, dark, 1);
        line(c, 61.5f, 17.7f, 64.5f, 17.7f, light, 0.9f);

        polygon(c, tint(accent, 204), 56, 36, 59.5f, 30.5f, 66.5f, 30.5f, 70, 36);
        box(c, 55, 35, 71, 38, tint(accent, 215), 1.2f);
        line(c, 60.5f, 33, 65.5f, 33, light, 1);
        c.restore();

        spark(c, 28, 17, 4);
        spark(c, 99, 29, 3);
        dot(c, 85, 51, 1.4f, accent);
    }

    private void orbitalStation(Surface c) {
        oval(c, 35, 13, 85, 63, tint(accent, 200), 3);
        circle(c, 60, 38, 18, tint(accent, 118), 1.3f);
        line(c, 22, 38, 98, 38, light, 2);
        line(c, 60, 20, 60, 55, light, 1.8f);
        dot(c, 60, 38, 6, accent);
        box(c, 13, 30, 31, 46, tint(accent, 165), 2);
        box(c, 89, 30, 107, 46, tint(accent, 165), 2);
        line(c, 13, 38, 31, 38, dark, 1.3f);
        line(c, 89, 38, 107, 38, dark, 1.3f);
        spark(c, 99, 17, 4);
    }

    private void greenhouse(Surface c) {
        c.arc(accent, 2, 20, 15, 100, 95, 180, 180);
        c.arc(tint(accent, 124), 1.4f, 37, 15, 83, 95, 180, 180);
        line(c, 20, 55, 100, 55, accent, 2.5f);
        box(c, 22, 55, 98, 59, tint(accent, 108), 1);
        box(c, 14, 58, 106, 65, tint(accent, 162), 2);
        c.quadratic(light, 2.1f, 60, 55, 59, 42, 67, 31);
        c.save();
        c.rotate(-37, 55, 43);
        c.oval(tint(accent, 199), 0, 46, 39, 62, 47);
        c.restore();
        c.save();
        c.rotate(-40, 72, 31);
        c.oval(accent, 0, 62, 27, 82, 35);
        c.restore();
    }

    private void voidEngine(Surface c) {
        polygon(c, tint(accent, 113), 40, 24, 76, 24, 91, 17, 91, 59, 76, 52, 40, 52);
        poly(c, accent, 2, 40, 24, 76, 24, 91, 17, 91, 59, 76, 52, 40, 52, 40, 24);
        oval(c, 79, 16, 101, 60, light, 2);
        oval(c, 84, 24, 96, 52, tint(accent, 133), 2);
        poly(c, accent, 2.5f, 41, 30, 30, 30, 19, 35, 31, 38, 15, 43, 41, 47);
        spark(c, 21, 20, 4);
        spark(c, 108, 52, 4);
    }

    private void eventHorizon(Surface c) {
        dot(c, 60, 38, 21, dark);
        circle(c, 60, 38, 22, tint(accent, 176), 2.4f);
        c.save();
        c.rotate(-18, 60, 38);
        c.arc(tint(accent, 115), 2, 15, 24, 105, 52, 165, 210);
        c.arc(accent, 3, 15, 24, 105, 52, 0, 180);
        c.restore();
        spark(c, 29, 18, 4);
        spark(c, 94, 53, 4);
    }

    private void whiteStar(Surface c) {
        circle(c, 60, 38, 24, tint(accent, 111), 1);
        circle(c, 60, 38, 16, tint(accent, 145), 1.5f);
        polygon(c, light, 60, 7, 65, 32, 100, 38, 65, 44, 60, 69, 55, 44, 20, 38, 55, 32);
        poly(c, accent, 1.8f, 43, 23, 60, 38, 76, 54);
        poly(c, accent, 1.8f, 76, 23, 60, 38, 43, 54);
        spark(c, 92, 17, 4);
        spark(c, 26, 57, 4);
    }

    private void spark(Surface c, float x, float y, float radius) {
        line(c, x - radius, y, x + radius, y, light, 1.1f);
        line(c, x, y - radius, x, y + radius, light, 1.1f);
    }

    private void poly(Surface c, int color, float width, float... points) {
        c.path(color, width, false, points);
    }

    private void polygon(Surface c, int color, float... points) {
        c.path(color, 0, true, points);
    }

    private static void line(Surface c, float x1, float y1, float x2, float y2, int color, float width) {
        c.path(color, width, false, x1, y1, x2, y2);
    }

    private static void box(Surface c, float left, float top, float right, float bottom, int color, float radius) {
        c.roundRect(color, left, top, right, bottom, radius);
    }

    private static void oval(Surface c, float left, float top, float right, float bottom, int color, float width) {
        c.oval(color, width, left, top, right, bottom);
    }

    private static void circle(Surface c, float x, float y, float radius, int color, float width) {
        c.oval(color, width, x - radius, y - radius, x + radius, y + radius);
    }

    private static void dot(Surface c, float x, float y, float radius, int color) {
        circle(c, x, y, radius, color, 0);
    }

    private static int tint(int color, int alpha) {
        return (color & 0x00ffffff) | (alpha << 24);
    }

    public interface Surface {
        void save();
        void restore();
        void translate(float x, float y);
        void scale(float factor);
        void rotate(float angle, float x, float y);
        void path(int color, float width, boolean closed, float... points);
        void cubic(int color, float width, float x, float y, float cx1, float cy1, float cx2, float cy2,
                   float endX, float endY);
        void quadratic(int color, float width, float x, float y, float cx, float cy, float endX, float endY);
        void roundRect(int color, float left, float top, float right, float bottom, float radius);
        void oval(int color, float width, float left, float top, float right, float bottom);
        void arc(int color, float width, float left, float top, float right, float bottom,
                 float start, float sweep);
        void glow(int color, int transparent, float x, float y, float radius,
                  float left, float top, float right, float bottom);
    }
}
