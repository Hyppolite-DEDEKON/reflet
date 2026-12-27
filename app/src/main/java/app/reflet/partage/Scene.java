package app.reflet.partage;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;

/**
 * Le motif de Reflet : un téléphone, dont la moitié droite apparaît sur l'ordinateur.
 * Cette moitié montre l'état du partage : floue, nette, figée ou masquée.
 */
final class Scene extends View {
    static final int BLURRED = 0, SHARP = 1, EMPTY = 2;
    static final int NONE = 0, WIFI = 1, NUMBER = 2, PAUSE = 3, HIDE = 4, LOCK = 5;
    private static final int W = 390, AXIS = 195, BLUR_X = 40, BLUR_Y = -50, BLUR_W = 320, BLUR_H = 560, SHRINK = 4;

    private final Ui ui;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF r = new RectF();
    private Canvas k;
    private Bitmap blurred;
    private int height = 340, top = 62, badge;
    /** Opacités : image floue, image nette, voile, pastille. */
    private final float[] now = {0, 0, 0, 0}, from = new float[4], goal = new float[4];
    private boolean drawn;
    private ValueAnimator move;

    Scene(Ui ui) {
        super(ui.c);
        this.ui = ui;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Hauteurs en dp. L'état change en douceur depuis celui affiché. */
    Scene set(int height, int top, int image, int badge) {
        this.height = height;
        this.top = top;
        float[] to = {image == BLURRED ? .7f : 0, image == SHARP ? 1 : 0, badge == PAUSE ? .55f : badge == HIDE || badge == LOCK ? 1 : 0, badge == NONE ? 0 : 1};
        if (badge != NONE) this.badge = badge;
        requestLayout();
        boolean same = true;
        for (int i = 0; i < 4; i++) same &= goal[i] == to[i];
        if (same && drawn) return this;
        System.arraycopy(to, 0, goal, 0, 4);
        if (move != null) move.cancel();
        if (!drawn) {
            System.arraycopy(to, 0, now, 0, 4);
            drawn = true;
            return this;
        }
        System.arraycopy(now, 0, from, 0, 4);
        move = ValueAnimator.ofFloat(0, 1);
        move.setDuration(650);
        move.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                float t = (Float) a.getAnimatedValue();
                for (int i = 0; i < 4; i++) now[i] = from[i] + (goal[i] - from[i]) * t;
                invalidate();
            }
        });
        move.start();
        return this;
    }

    @Override protected void onMeasure(int w, int h) { setMeasuredDimension(MeasureSpec.getSize(w), ui.dp(height)); }

    private void box(int color, float x, float y, float w, float h, float radius) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        r.set(x, y, x + w, y + h);
        k.drawRoundRect(r, radius, radius, p);
    }

    private void hill(int color, float... v) {
        Path q = new Path();
        q.moveTo(v[0], v[1]);
        for (int i = 2; i < v.length; i += 4) q.quadTo(v[i], v[i + 1], v[i + 2], v[i + 3]);
        q.lineTo(301, 200);
        q.lineTo(89, 200);
        q.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        k.drawPath(q, p);
    }

    /** L'écran du téléphone, 212 × 460 à partir de (89, 0). */
    private void picture() {
        box(ui.card, 89, 0, 212, 460, 28);
        k.save();
        Path c = new Path();
        r.set(89, 0, 301, 460);
        c.addRoundRect(r, 28, 28, Path.Direction.CW);
        k.clipPath(c);
        box(0xFFFFB59F, 89, 0, 212, 200, 0);
        p.setColor(0xFFFFF3EE);
        k.drawCircle(252, 58, 21, p);
        hill(0xFFF0562E, 89, 156, 140, 64, 196, 122, 252, 172, 301, 98);
        hill(0xFFC93F1C, 89, 186, 142, 142, 197, 176, 250, 204, 301, 164);
        k.restore();
        box(0xFF10141C, 111, 236, 138, 17, 8);
        box(0xFFA9B3C6, 111, 270, 168, 11, 5);
        box(0xFFA9B3C6, 111, 292, 146, 11, 5);
        box(0xFF1B3FD6, 111, 332, 168, 40, 20);
    }

    /** Flou calculé une fois sur une petite image : il coûte peu et marche sur tous les Android. */
    private void blur() {
        int w = BLUR_W / SHRINK, h = BLUR_H / SHRINK;
        blurred = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas saved = k;
        k = new Canvas(blurred);
        k.drawColor(ui.pc);
        k.scale(1f / SHRINK, 1f / SHRINK);
        k.translate(-BLUR_X, -BLUR_Y);
        picture();
        k = saved;
        int[] a = new int[w * h], b = new int[w * h];
        blurred.getPixels(a, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 3; pass++) {
            average(a, b, w, h, 1, w);
            average(b, a, h, w, w, 1);
        }
        blurred.setPixels(a, 0, w, 0, 0, w, h);
    }

    /** Moyenne glissante le long de chaque ligne (n pas de « step »), pour « lines » lignes. */
    private static void average(int[] in, int[] out, int n, int lines, int step, int jump) {
        for (int l = 0; l < lines; l++) for (int i = 0; i < n; i++) {
            int red = 0, green = 0, blue = 0;
            for (int d = -3; d <= 3; d++) {
                int c = in[l * jump + Math.max(0, Math.min(n - 1, i + d)) * step];
                red += c >> 16 & 255;
                green += c >> 8 & 255;
                blue += c & 255;
            }
            out[l * jump + i * step] = 0xFF000000 | red / 7 << 16 | green / 7 << 8 | blue / 7;
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        k = canvas;
        float s = Math.min(getWidth() / (float) W, ui.dp(130) / 100f), wide = getWidth() / s, h = getHeight() / s;
        k.save();
        k.scale(s, s);
        box(ui.stage, 0, 0, wide, h, 0);
        box(ui.floor, 0, h - 64, wide, 64, 0);
        k.translate(wide / 2 - AXIS, 0);
        float right = AXIS + wide / 2;

        // Le téléphone, dans la main.
        k.save();
        k.clipRect(-wide, 0, AXIS, h);
        box(ui.frame, 72, top + 90, 8, 52, 2);
        box(ui.frame, 76, top - 13, 238, 486, 40);
        k.translate(0, top);
        picture();
        k.restore();

        // L'ordinateur.
        box(ui.frame, AXIS, top - 34, wide, h, 14);
        k.save();
        Path c = new Path();
        r.set(AXIS + 12, top - 22, right + 40, h + 40);
        c.addRoundRect(r, 5, 5, Path.Direction.CW);
        k.clipPath(c);
        k.drawColor(ui.pc);
        if (now[0] > 0) {
            if (blurred == null) blur();
            p.setColor(0xFF000000);
            p.setAlpha(Math.round(now[0] * 255));
            r.set(BLUR_X, top + BLUR_Y, BLUR_X + BLUR_W, top + BLUR_Y + BLUR_H);
            k.drawBitmap(blurred, null, r, p);
            p.setAlpha(255);
        }
        if (now[1] > 0) {
            int layer = k.saveLayerAlpha(AXIS, 0, right + 40, h, Math.round(now[1] * 255));
            k.translate(0, top);
            picture();
            k.restoreToCount(layer);
        }
        if (now[2] > 0) k.drawColor(ui.frame & 0xFFFFFF | Math.round(now[2] * 255) << 24);
        k.restore();
        if (now[3] > 0) badge(right, h);
        k.restore();
    }

    private void badge(float right, float h) {
        float x = (AXIS + 12 + right) / 2, y = (top + h) / 2;
        int layer = k.saveLayerAlpha(0, 0, right, h, Math.round(now[3] * 255));
        if (badge == NUMBER) {
            number(142, y, 40, 92, 78);
            number(x, y, 72, 142, 118);
        } else if (badge == WIFI) {
            disc(142, y, 34, R.drawable.ic_wifi);
            disc(x, y, 34, R.drawable.ic_wifi);
        } else if (badge == PAUSE) {
            disc(x, y, 36, R.drawable.ic_pause);
        } else {
            icon(x, y, 30, badge == LOCK ? R.drawable.ic_lock : R.drawable.ic_eye, Ui.WHITE);
        }
        k.restoreToCount(layer);
    }

    private void number(float x, float y, float size, float w, float h) {
        box(Ui.WHITE, x - w / 2, y - h / 2, w, h, 18);
        p.setColor(0xFF1B3FD6);
        p.setTextSize(size);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(ui.bold);
        k.drawText("68", x, y + size * .35f, p);
    }

    private void disc(float x, float y, float radius, int res) {
        box(Ui.WHITE, x - radius, y - radius, radius * 2, radius * 2, radius);
        icon(x, y, radius * .58f, res, 0xFF10141C);
    }

    private void icon(float x, float y, float half, int res, int color) {
        Drawable d = getContext().getDrawable(res).mutate();
        d.setTint(color);
        d.setBounds(Math.round(x - half), Math.round(y - half), Math.round(x + half), Math.round(y + half));
        d.draw(k);
    }
}
