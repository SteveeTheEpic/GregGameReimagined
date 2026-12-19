package de.stevee.greggame.presentation.terminal.component;

import com.googlecode.lanterna.SGR;
import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.TerminalTextUtils;
import com.googlecode.lanterna.gui2.AbstractComponent;
import com.googlecode.lanterna.gui2.ComponentRenderer;
import com.googlecode.lanterna.gui2.TextGUIGraphics;
import de.stevee.greggame.application.service.VoltageProgress;
import de.stevee.greggame.domain.energy.Energy.VF;
import de.stevee.greggame.presentation.terminal.render.DesktopTheme;
import de.stevee.greggame.presentation.terminal.render.DesktopAppearance.Look;
import de.stevee.greggame.shared.appearance.VoltageArtwork;
import de.stevee.greggame.shared.appearance.VoltageTheme;

public final class VoltageBanner extends AbstractComponent<VoltageBanner> {
    private static final int METER_WIDTH = 8;
    private VF tier = VF.ULV;
    private Look look = new Look(tier, tier);
    private String headline = VoltageProgress.summary(tier);
    private int filled;
    private boolean unlimited;

    public synchronized void show(VF voltage, Look look, long stored, long capacity, boolean unlimited) {
        int nextFilled = capacity <= 0 ? 0 : (int) Math.clamp(METER_WIDTH * (double) stored / capacity, 0, METER_WIDTH);
        if (tier == voltage && nextFilled == filled && this.look.equals(look) && this.unlimited == unlimited) return;
        if (tier != voltage) headline = VoltageProgress.summary(voltage);
        tier = voltage;
        this.look = look;
        filled = nextFilled;
        this.unlimited = unlimited;
        invalidate();
    }

    @Override protected ComponentRenderer<VoltageBanner> createDefaultRenderer() {
        return new ComponentRenderer<>() {
            @Override public TerminalSize getPreferredSize(VoltageBanner banner) {
                return new TerminalSize(TerminalTextUtils.getColumnWidth(banner.headline), 1);
            }

            @Override public void drawComponent(TextGUIGraphics graphics, VoltageBanner banner) {
                int width = graphics.getSize().getColumns();
                if (width < 1 || graphics.getSize().getRows() < 1) return;
                var theme = VoltageTheme.forTier(banner.look.theme());
                graphics.setBackgroundColor(DesktopTheme.rgb(theme.surface()));
                graphics.setForegroundColor(DesktopTheme.rgb(theme.text()));
                graphics.clearModifiers().fill(' ');
                graphics.putString(0, 0, TerminalTextUtils.fitString(banner.headline, width), SGR.BOLD);

                int used = TerminalTextUtils.getColumnWidth(banner.headline);
                String scene = VoltageArtwork.name(banner.look.artwork());
                int right = width - TerminalTextUtils.getColumnWidth(scene) - 1;
                graphics.setForegroundColor(DesktopTheme.rgb(theme.accent()));
                if (right > used + 1) graphics.putString(right, 0, scene);
                else right = width;
                if (banner.unlimited && right - used >= 4) {
                    graphics.putString(used + 2, 0, "∞");
                } else if (right - used >= METER_WIDTH + 4) {
                    graphics.putString(used + 2, 0, "━".repeat(banner.filled));
                    graphics.setForegroundColor(DesktopTheme.rgb(theme.border()));
                    graphics.putString(used + 2 + banner.filled, 0, "─".repeat(METER_WIDTH - banner.filled));
                }
            }
        };
    }
}
