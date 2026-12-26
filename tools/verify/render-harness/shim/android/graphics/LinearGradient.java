package android.graphics;
import java.awt.Color;
import java.awt.LinearGradientPaint;
import java.awt.geom.Point2D;
public class LinearGradient extends Shader {
    public LinearGradient(float x0, float y0, float x1, float y1, int c0, int c1, TileMode m) {
        this(x0, y0, x1, y1, new int[]{c0, c1}, new float[]{0f, 1f}, m);
    }
    public LinearGradient(float x0, float y0, float x1, float y1, int[] colors, float[] pos, TileMode m) {
        if (x0 == x1 && y0 == y1) { x1 += 0.001f; }
        Color[] cs = new Color[colors.length];
        for (int i = 0; i < colors.length; i++) cs[i] = new Color(colors[i], true);
        float[] p = pos.clone();
        for (int i = 1; i < p.length; i++) if (p[i] <= p[i - 1]) p[i] = p[i - 1] + 0.0001f;
        awt = new LinearGradientPaint(new Point2D.Float(x0, y0), new Point2D.Float(x1, y1), p, cs);
    }
}
