package android.graphics;
public class Paint {
    public static final int ANTI_ALIAS_FLAG = 1;
    public enum Style { FILL, STROKE, FILL_AND_STROKE }
    public enum Cap { BUTT, ROUND, SQUARE }
    public enum Join { MITER, ROUND, BEVEL }
    public enum Align { LEFT, CENTER, RIGHT }
    public int color = 0xFF000000; public Style style = Style.FILL; public float strokeWidth = 0; public Cap cap = Cap.BUTT; public Join join = Join.MITER;
    public Typeface typeface = Typeface.DEFAULT; public float textSize = 12; public Align align = Align.LEFT; public Shader shader; public boolean aa;
    public Paint() {} public Paint(int flags) { aa = (flags & 1) != 0; }
    public void reset() { color = 0xFF000000; style = Style.FILL; strokeWidth = 0; cap = Cap.BUTT; join = Join.MITER; typeface = Typeface.DEFAULT; textSize = 12; align = Align.LEFT; shader = null; aa = false; }
    public void setAntiAlias(boolean b) { aa = b; } public boolean isAntiAlias() { return aa; }
    public void setFilterBitmap(boolean b) { } public boolean isFilterBitmap() { return true; }
    public void setColor(int c) { color = c; } public int getColor() { return color; }
    public void setStyle(Style s) { style = s; } public Style getStyle() { return style; }
    public void setStrokeWidth(float w) { strokeWidth = w; } public float getStrokeWidth() { return strokeWidth; }
    public void setStrokeCap(Cap c) { cap = c; } public Cap getStrokeCap() { return cap; }
    public void setStrokeJoin(Join j) { join = j; } public Join getStrokeJoin() { return join; }
    public void setTypeface(Typeface t) { typeface = t; } public Typeface getTypeface() { return typeface; }
    public void setTextSize(float s) { textSize = s; } public float getTextSize() { return textSize; }
    public void setTextAlign(Align a) { align = a; } public Align getTextAlign() { return align; }
    public void setShader(Shader s) { shader = s; } public Shader getShader() { return shader; }
    public float measureText(String t) {
        java.awt.Font f = typeface.font.deriveFont(textSize);
        java.awt.font.FontRenderContext frc = new java.awt.font.FontRenderContext(null, true, true);
        return (float) f.getStringBounds(t, frc).getWidth();
    }
}
