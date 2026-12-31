package com.etdah.rembuseapps.ui;

import android.animation.ValueAnimator;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** Kolom isian yang tampak cekung; garis ungu muncul saat sedang diisi. */
public class LekukDrawable extends Drawable {

    private final float dp = Resources.getSystem().getDisplayMetrics().density;
    private final Paint isi = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dalam = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint garis = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF kotak = new RectF();
    private boolean fokus;
    private float nilai;
    private ValueAnimator animator;

    public LekukDrawable() {
        isi.setColor(0xBFFFFFFF);
        garis.setStyle(Paint.Style.STROKE);
    }

    @Override
    protected void onBoundsChange(@NonNull Rect b) {
        dalam.setShader(new LinearGradient(0, b.top, 0, b.top + 6 * dp,
                0x2E460A5A, 0x00460A5A, Shader.TileMode.CLAMP));
    }

    @Override
    public boolean isStateful() {
        return true;
    }

    @Override
    protected boolean onStateChange(@NonNull int[] state) {
        boolean baru = false;
        for (int s : state) {
            if (s == android.R.attr.state_focused || s == android.R.attr.state_pressed) baru = true;
        }
        if (baru == fokus) return false;
        fokus = baru;

        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(nilai, fokus ? 1f : 0f);
        animator.setDuration(180);
        animator.setInterpolator(Gaya.HALUS);
        animator.addUpdateListener(a -> {
            nilai = (float) a.getAnimatedValue();
            invalidateSelf();
        });
        animator.start();
        return true;
    }

    @Override
    public void draw(@NonNull Canvas c) {
        float r = 14 * dp;
        Rect b = getBounds();

        kotak.set(b.left, b.top, b.right, b.bottom);
        c.drawRoundRect(kotak, r, r, isi);
        c.drawRoundRect(kotak, r, r, dalam);

        float tebal = Gaya.campur(1f, 2f, nilai) * dp;
        garis.setStrokeWidth(tebal);
        garis.setColor(Gaya.campurWarna(0x24460A5A, Gaya.AXIUS, nilai));
        kotak.inset(tebal / 2, tebal / 2);
        c.drawRoundRect(kotak, r - tebal / 2, r - tebal / 2, garis);
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter filter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
