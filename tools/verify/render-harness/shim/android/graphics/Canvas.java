package android.graphics;
import java.awt.*;
import java.awt.geom.*;
import java.util.ArrayDeque;
public class Canvas {
    final Graphics2D g; private final ArrayDeque<Shape> clips = new ArrayDeque<>();
    public Canvas(Bitmap b) { g = b.img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE); }
    private void apply(Paint p) {
        g.setPaint(p.shader != null ? p.shader.awt : new Color(p.color, true));
        int cap = p.cap == Paint.Cap.ROUND ? BasicStroke.CAP_ROUND : p.cap == Paint.Cap.SQUARE ? BasicStroke.CAP_SQUARE : BasicStroke.CAP_BUTT;
        int join = p.join == Paint.Join.ROUND ? BasicStroke.JOIN_ROUND : p.join == Paint.Join.BEVEL ? BasicStroke.JOIN_BEVEL : BasicStroke.JOIN_MITER;
        g.setStroke(new BasicStroke(Math.max(p.strokeWidth, 0.01f), cap, join));
    }
    private void draw(Shape s, Paint p) { apply(p); if (p.style == Paint.Style.STROKE) g.draw(s); else g.fill(s); }
    public void drawCircle(float cx, float cy, float r, Paint p) { draw(new Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r), p); }
    public void drawLine(float x1, float y1, float x2, float y2, Paint p) { apply(p); g.draw(new Line2D.Float(x1, y1, x2, y2)); }
    public void drawRect(float l, float t, float r, float b, Paint p) { draw(new Rectangle2D.Float(l, t, r - l, b - t), p); }
    public void drawRoundRect(RectF r, float rx, float ry, Paint p) { draw(new RoundRectangle2D.Float(r.left, r.top, r.width(), r.height(), rx * 2, ry * 2), p); }
    public void drawBitmap(Bitmap b, Rect src, RectF dst, Paint p) { g.drawImage(b.img, Math.round(dst.left), Math.round(dst.top), Math.round(dst.width()), Math.round(dst.height()), null); }
    public void drawPath(Path path, Paint p) { draw(path.p, p); }
    public void clipPath(Path path) { g.clip(path.p); }
    public int save() { clips.push(g.getClip() == null ? new Rectangle(-100000, -100000, 200000, 200000) : g.getClip()); return clips.size(); }
    public void restore() { if (!clips.isEmpty()) g.setClip(clips.pop()); }
    public void drawText(String t, float x, float y, Paint p) {
        apply(p);
        Font f = p.typeface.font.deriveFont(p.textSize);
        float w = p.measureText(t);
        float dx = p.align == Paint.Align.CENTER ? -w / 2 : p.align == Paint.Align.RIGHT ? -w : 0;
        g.setFont(f);
        g.drawString(t, x + dx, y);
    }
}
