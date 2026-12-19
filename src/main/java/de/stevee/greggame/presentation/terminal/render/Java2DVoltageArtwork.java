package de.stevee.greggame.presentation.terminal.render;

import de.stevee.greggame.shared.appearance.VoltageArtwork;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayDeque;
import java.util.Deque;

final class Java2DVoltageArtwork implements VoltageArtwork.Surface {
    private final Graphics2D graphics;
    private final Deque<AffineTransform> transforms = new ArrayDeque<>();

    Java2DVoltageArtwork(Graphics2D graphics) {
        this.graphics = graphics;
    }

    @Override public void save() { transforms.push(graphics.getTransform()); }
    @Override public void restore() { graphics.setTransform(transforms.pop()); }
    @Override public void translate(float x, float y) { graphics.translate(x, y); }
    @Override public void scale(float factor) { graphics.scale(factor, factor); }
    @Override public void rotate(float angle, float x, float y) { graphics.rotate(Math.toRadians(angle), x, y); }

    @Override public void path(int color, float width, boolean closed, float... points) {
        var path = new Path2D.Float();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
        if (closed) path.closePath();
        paint(path, color, width);
    }

    @Override public void cubic(int color, float width, float x, float y, float cx1, float cy1,
                                float cx2, float cy2, float endX, float endY) {
        var path = new Path2D.Float();
        path.moveTo(x, y);
        path.curveTo(cx1, cy1, cx2, cy2, endX, endY);
        paint(path, color, width);
    }

    @Override public void quadratic(int color, float width, float x, float y, float cx, float cy,
                                    float endX, float endY) {
        var path = new Path2D.Float();
        path.moveTo(x, y);
        path.quadTo(cx, cy, endX, endY);
        paint(path, color, width);
    }

    @Override public void roundRect(int color, float left, float top, float right, float bottom, float radius) {
        paint(new RoundRectangle2D.Float(left, top, right - left, bottom - top, 2 * radius, 2 * radius), color, 0);
    }

    @Override public void oval(int color, float width, float left, float top, float right, float bottom) {
        paint(new Ellipse2D.Float(left, top, right - left, bottom - top), color, width);
    }

    @Override public void arc(int color, float width, float left, float top, float right, float bottom,
                              float start, float sweep) {
        int closure = width == 0 ? Arc2D.CHORD : Arc2D.OPEN;
        paint(new Arc2D.Float(left, top, right - left, bottom - top, -start, -sweep, closure), color, width);
    }

    @Override public void glow(int color, int transparent, float x, float y, float radius,
                               float left, float top, float right, float bottom) {
        graphics.setPaint(new RadialGradientPaint(x, y, radius,
                new float[]{0f, 1f}, new Color[]{new Color(color, true), new Color(transparent, true)}));
        graphics.fill(new Rectangle2D.Float(left, top, right - left, bottom - top));
    }

    private void paint(Shape shape, int color, float width) {
        graphics.setColor(new Color(color, true));
        if (width == 0) {
            graphics.fill(shape);
        } else {
            graphics.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            graphics.draw(shape);
        }
    }
}
