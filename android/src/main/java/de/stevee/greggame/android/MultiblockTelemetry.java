package de.stevee.greggame.android;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.shared.appearance.MultiblockConsole;
import de.stevee.greggame.shared.appearance.VoltageTheme;

final class MultiblockTelemetry extends FrameLayout {
    private final GameDashboard dashboard;
    private final VoltageTheme palette;
    private final MultiblockConsole profile;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final VoltageIllustration artwork = new VoltageIllustration();
    private final TextView state;
    private final TextView batch;
    private int progress;

    MultiblockTelemetry(GameDashboard dashboard, Machine machine, MultiblockConsole profile) {
        super(dashboard.getContext());
        this.dashboard = dashboard;
        this.profile = profile;
        var voltage = machine.getDefinition().getVoltageTier();
        palette = VoltageTheme.forTier(voltage);
        artwork.showTier(profile.artworkTier(voltage));
        setWillNotDraw(false);
        setBackground(dashboard.shape(palette.background(), palette.border(), 14));
        var labels = new LinearLayout(getContext());
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(dashboard.dp(13), dashboard.dp(9), dashboard.dp(10), 0);
        labels.addView(dashboard.text(profile.title() + "  /  " + voltage, 12, palette.accent(), "monospace"));
        state = dashboard.text("", 13, palette.text(), "sans-serif-medium");
        labels.addView(state);
        batch = dashboard.text("", 11, palette.muted(), "monospace");
        labels.addView(batch);
        addView(labels);
    }

    void show(Machine machine, int jobs, int progress) {
        GameDashboard.showText(state, MultiblockConsole.structure(machine));
        GameDashboard.showText(batch, jobs == 0 ? profile.readout(machine) + "  ·  idle"
                : jobs + " active  ·  batch " + progress + "%");
        if (this.progress != progress) {
            this.progress = progress;
            invalidate();
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;
        float margin = dashboard.dp(12);
        float bottom = height - dashboard.dp(10);
        float signalEnd = width * .58f;
        int checkpoint = canvas.saveLayerAlpha(width * .48f, 0, width, height, 168);
        artwork.draw(canvas, width - dashboard.dp(7), height, (int) (width * .43f), height);
        canvas.restoreToCount(checkpoint);

        int segments = switch (profile) {
            case EXTRACTION -> 16;
            case SPACE_ELEVATOR -> 16;
            case EYE_OF_HARMONY -> 24;
            case QUANTUM -> 16;
            case GODFORGE -> 24;
            case GATE_ASSEMBLY -> 15;
            case STARGATE -> 9;
            case NANOCHIP -> 12;
            case ORBITAL -> 10;
            case PLASMA -> 20;
            case STELLAR -> 8;
        };
        float pitch = (signalEnd - margin) / segments;
        for (int i = 0; i < segments; i++) {
            paint.setColor(i * 100 < progress * segments ? palette.accent() : palette.border());
            float x = margin + i * pitch;
            float heightOfBand = dashboard.dp(profile == MultiblockConsole.PLASMA && i % 4 == 0 ? 7 : 4);
            canvas.drawRoundRect(x, bottom - heightOfBand, x + pitch * .74f, bottom, 2, 2, paint);
        }
    }
}
