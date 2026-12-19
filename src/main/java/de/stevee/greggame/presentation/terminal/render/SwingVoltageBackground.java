package de.stevee.greggame.presentation.terminal.render;

import de.stevee.greggame.domain.energy.Energy.VF;
import de.stevee.greggame.presentation.terminal.render.DesktopAppearance.Look;
import de.stevee.greggame.shared.appearance.VoltageArtwork;
import de.stevee.greggame.shared.appearance.VoltageTheme;

import javax.swing.JComponent;
import javax.swing.JLayer;
import javax.swing.plaf.LayerUI;
import java.awt.Graphics;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.function.Supplier;

/** Replaces plain terminal background pixels with the shared tier illustration. */
public final class SwingVoltageBackground extends LayerUI<JComponent> {
    private final Supplier<Look> currentLook;
    private VF cachedTier;
    private BufferedImage terminalImage;
    private int[] artworkPixels;
    private SwingVoltageBackground(Supplier<Look> currentLook) {
        this.currentLook = currentLook;
    }

    public static JLayer<JComponent> wrap(JComponent terminal, Supplier<Look> currentLook) {
        return new JLayer<>(terminal, new SwingVoltageBackground(currentLook));
    }

    @Override public void paint(Graphics graphics, JComponent component) {
        int width = component.getWidth();
        int height = component.getHeight();
        if (width <= 0 || height <= 0) return;
        Look look = currentLook.get();
        if (terminalImage == null || terminalImage.getWidth() != width || terminalImage.getHeight() != height
                || cachedTier != look.artwork()) {
            prepareArtwork(width, height, look.artwork());
        }
        var palette = VoltageTheme.forTier(look.theme());
        int background = palette.background() & 0xffffff;
        int surface = palette.surface() & 0xffffff;

        var region = new Rectangle(0, 0, width, height);
        var clip = graphics.getClipBounds();
        if (clip != null) region = region.intersection(clip);
        if (region.isEmpty()) return;

        var terminalGraphics = terminalImage.createGraphics();
        try {
            terminalGraphics.setClip(region);
            super.paint(terminalGraphics, component);
        } finally {
            terminalGraphics.dispose();
        }

        int[] terminalPixels = pixels(terminalImage);
        int right = region.x + region.width;
        int bottom = region.y + region.height;
        for (int y = region.y; y < bottom; y++) {
            int start = y * width + region.x;
            int end = y * width + right;
            for (int i = start; i < end; i++) {
                int art = artworkPixels[i];
                if (art == 0) continue;
                int base = terminalPixels[i] & 0xffffff;
                if (base == background || base == surface) {
                    terminalPixels[i] = blend(base, art);
                }
            }
        }
        graphics.drawImage(terminalImage, 0, 0, null);
    }

    private void prepareArtwork(int width, int height, VF tier) {
        if (terminalImage == null || terminalImage.getWidth() != width || terminalImage.getHeight() != height) {
            terminalImage = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        }
        var art = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
        var graphics = art.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int padding = Math.min(width, height) / 22;
            graphics.translate(0, padding);
            new VoltageArtwork(tier).draw(new Java2DVoltageArtwork(graphics), width, height - 2 * padding,
                    width * 2 / 3, height * 3 / 4);
        } finally {
            graphics.dispose();
        }
        artworkPixels = pixels(art);
        cachedTier = tier;
    }

    private static int[] pixels(BufferedImage image) {
        return ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
    }

    private static int blend(int base, int premultipliedArt) {
        // Use 32% opacity so the brightest artwork stays behind all labels and controls.
        int opacity = 82;
        int baseWeight = 255 * 255 - (premultipliedArt >>> 24) * opacity;
        int red = blendChannel(base >>> 16, premultipliedArt >>> 16, baseWeight, opacity);
        int green = blendChannel(base >>> 8, premultipliedArt >>> 8, baseWeight, opacity);
        int blue = blendChannel(base, premultipliedArt, baseWeight, opacity);
        return red << 16 | green << 8 | blue;
    }

    private static int blendChannel(int base, int art, int baseWeight, int opacity) {
        return ((base & 255) * baseWeight + (art & 255) * opacity * 255 + 32512) / (255 * 255);
    }
}
