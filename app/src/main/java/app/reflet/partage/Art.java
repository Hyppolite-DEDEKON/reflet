package app.reflet.partage;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Les trois illustrations de la maquette, dessinées en code. */
final class Art extends View {
    static final int WELCOME = 0, SHARE = 1, HOTSPOT = 2;
    private static final float[][] SIZE = {{390, 372}, {342, 180}, {342, 196}};
    private final int kind;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private Canvas k;

    Art(Context c, int kind) {
        super(c);
        this.kind = kind;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        setMeasuredDimension(width, Math.round(width * SIZE[kind][1] / SIZE[kind][0]));
    }

    private void box(int color, float x, float y, float w, float h, float radius) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        r.set(x, y, x + w, y + h);
        k.drawRoundRect(r, radius, radius, p);
    }

    private void path(int color, float stroke, float... v) {
        // 2 valeurs par point : départ, puis des courbes quadratiques (contrôle, arrivée).
        Path q = new Path();
        q.moveTo(v[0], v[1]);
        for (int i = 2; i + 3 < v.length; i += 4) q.quadTo(v[i], v[i + 1], v[i + 2], v[i + 3]);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(stroke);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(color);
        k.drawPath(q, p);
    }

    /** Le même petit écran, sur le téléphone puis sur l'ordinateur. */
    private void screen(float x, float y, float w, float h, float radius) {
        box(Ui.WHITE, x, y, w, h, radius);
        Path clip = new Path();
        r.set(x, y, x + w, y + h);
        clip.addRoundRect(r, radius, radius, Path.Direction.CW);
        k.save();
        k.clipPath(clip);
        float b = y + h * .43f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFB59F);
        k.drawRect(x, y, x + w, b, p);
        Path hill = new Path();
        hill.moveTo(x, y + h * .365f);
        hill.quadTo(x + w * .27f, y + h * .175f, x + w * .51f, y + h * .285f);
        hill.quadTo(x + w * .75f, y + h * .39f, x + w, y + h * .21f);
        hill.lineTo(x + w, b);
        hill.lineTo(x, b);
        hill.close();
        p.setColor(0xFFF0562E);
        k.drawPath(hill, p);
        p.setColor(0xFFFFF3EE);
        k.drawCircle(x + w * .79f, y + h * .11f, w * .09f, p);
        k.restore();
        box(Ui.INK, x + w * .1f, y + h * .49f, w * .63f, h * .045f, h * .02f);
        box(Ui.BORDER, x + w * .1f, y + h * .58f, w * .8f, h * .032f, h * .016f);
        box(Ui.BORDER, x + w * .1f, y + h * .645f, w * .7f, h * .032f, h * .016f);
        box(Ui.COBALT, x + w * .1f, y + h * .83f, w * .8f, h * .1f, h * .05f);
    }

    @Override protected void onDraw(Canvas canvas) {
        k = canvas;
        float s = getWidth() / SIZE[kind][0];
        k.save();
        k.scale(s, s);
        if (kind == WELCOME) {
            box(0xFF1735B5, 0, 300, 390, 72, 0);
            box(0xFF0F2478, 54, 312, 400, 18, 0);
            box(0xFF0E1530, 84, 58, 350, 246, 14);
            box(0xFFE9EDF9, 94, 68, 330, 218, 6);
            box(0xFF98A8DE, 60, 298, 400, 16, 8);
            box(0xFFC6D0F2, 60, 296, 400, 9, 0);
            screen(214, 78, 98, 198, 12);
            box(0xFF0F2478, 36, 344, 150, 8, 4);
            box(0xFF3D55B8, 38, 112, 122, 236, 22);
            box(0xFF0E1530, 34, 112, 122, 236, 22);
            screen(41, 119, 108, 222, 16);
        } else if (kind == SHARE) {
            box(0xFF1735B5, 128, 34, 260, 140, 12);
            box(0xFF4966E4, 138, 44, 250, 120, 5);
            box(0xFF0E1530, 30, 28, 80, 150, 16);
            screen(36, 34, 68, 138, 11);
            path(Ui.WHITE, 7, 124, 104, 160, 104, 196, 104);
            path(Ui.WHITE, 7, 176, 84, 186, 94, 196, 104, 186, 114, 176, 124);
        } else {
            box(0xFFE3E9FF, 0, 0, 342, 196, 28);
            path(Ui.COBALT, 8, 112, 52, 150, 100, 112, 148);
            path(Ui.COBALT, 8, 136, 36, 188, 100, 136, 164);
            path(Ui.COBALT, 8, 160, 20, 226, 100, 160, 180);
            box(Ui.INK, 34, 38, 62, 124, 14);
            box(0xFFFF8A6B, 40, 44, 50, 112, 9);
            box(Ui.INK, 220, 58, 104, 72, 8);
            box(Ui.WHITE, 226, 64, 92, 60, 3);
            box(Ui.TEXT, 208, 132, 128, 10, 5);
        }
        k.restore();
    }
}
