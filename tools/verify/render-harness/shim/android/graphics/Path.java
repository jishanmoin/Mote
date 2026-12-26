package android.graphics;
import java.awt.geom.*;
public class Path {
    public enum Direction { CW, CCW }
    public enum Op { DIFFERENCE, INTERSECT, UNION, XOR, REVERSE_DIFFERENCE }
    public Path2D.Float p = new Path2D.Float(Path2D.WIND_NON_ZERO);
    public void moveTo(float x, float y) { p.moveTo(x, y); }
    public void lineTo(float x, float y) { p.lineTo(x, y); }
    public void close() { p.closePath(); }
    public void addRoundRect(RectF r, float rx, float ry, Direction d) { p.append(new RoundRectangle2D.Float(r.left, r.top, r.width(), r.height(), rx * 2, ry * 2), false); }
    public void addCircle(float x, float y, float r, Direction d) { p.append(new Ellipse2D.Float(x - r, y - r, 2 * r, 2 * r), false); }
    public boolean op(Path o, Op op) {
        Area a = new Area(p), b = new Area(o.p);
        switch (op) { case DIFFERENCE: a.subtract(b); break; case INTERSECT: a.intersect(b); break; case UNION: a.add(b); break; default: a.exclusiveOr(b); }
        p = new Path2D.Float(a); return true;
    }
}
