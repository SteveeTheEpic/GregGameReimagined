package de.stevee.greggame.android;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import de.stevee.greggame.domain.energy.Energy.VF;
import de.stevee.greggame.shared.appearance.VoltageArtwork;

final class VoltageIllustration {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private VF tier;
    private VoltageArtwork artwork;
    private Shader glow;

    VoltageIllustration() {
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        showTier(VF.ULV);
    }

    static String name(VF tier) {
        return VoltageArtwork.name(tier);
    }

    boolean showTier(VF next) {
        if (tier == next) return false;
        tier = next;
        artwork = new VoltageArtwork(next);
        glow = null;
        return true;
    }

    void draw(Canvas canvas, int width, int height, int artWidth, int artHeight) {
        artwork.draw(new CanvasSurface(canvas), width, height, artWidth, artHeight);
    }

    private final class CanvasSurface implements VoltageArtwork.Surface {
        private final Canvas canvas;

        CanvasSurface(Canvas canvas) { this.canvas = canvas; }

        @Override public void save() { canvas.save(); }
        @Override public void restore() { canvas.restore(); }
        @Override public void translate(float x, float y) { canvas.translate(x, y); }
        @Override public void scale(float factor) { canvas.scale(factor, factor); }
        @Override public void rotate(float angle, float x, float y) { canvas.rotate(angle, x, y); }

        @Override public void path(int color, float width, boolean closed, float... points) {
            path.rewind();
            path.moveTo(points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
            if (closed) path.close();
            brush(color, width);
            canvas.drawPath(path, paint);
        }

        @Override public void cubic(int color, float width, float x, float y, float cx1, float cy1,
                                    float cx2, float cy2, float endX, float endY) {
            path.rewind();
            path.moveTo(x, y);
            path.cubicTo(cx1, cy1, cx2, cy2, endX, endY);
            brush(color, width);
            canvas.drawPath(path, paint);
        }

        @Override public void quadratic(int color, float width, float x, float y, float cx, float cy,
                                        float endX, float endY) {
            path.rewind();
            path.moveTo(x, y);
            path.quadTo(cx, cy, endX, endY);
            brush(color, width);
            canvas.drawPath(path, paint);
        }

        @Override public void roundRect(int color, float left, float top, float right, float bottom, float radius) {
            brush(color, 0);
            canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint);
        }

        @Override public void oval(int color, float width, float left, float top, float right, float bottom) {
            brush(color, width);
            canvas.drawOval(left, top, right, bottom, paint);
        }

        @Override public void arc(int color, float width, float left, float top, float right, float bottom,
                                  float start, float sweep) {
            brush(color, width);
            canvas.drawArc(left, top, right, bottom, start, sweep, false, paint);
        }

        @Override public void glow(int color, int transparent, float x, float y, float radius,
                                   float left, float top, float right, float bottom) {
            if (glow == null) glow = new RadialGradient(x, y, radius, color, transparent, Shader.TileMode.CLAMP);
            brush(0xffffffff, 0);
            paint.setShader(glow);
            canvas.drawRect(left, top, right, bottom, paint);
            paint.setShader(null);
        }

        private void brush(int color, float width) {
            paint.setColor(color);
            paint.setStyle(width == 0 ? Paint.Style.FILL : Paint.Style.STROKE);
            if (width > 0) paint.setStrokeWidth(width);
        }
    }
}
