package com.etdah.rembuseapps.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** Enam garis kemajuan di Cara pakai; terisi halus saat pindah langkah. */
public class JejakLangkah extends View {

    private static final int JUMLAH = 6;

    private final Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF kotak = new RectF();
    private float nilai;
    private ValueAnimator animator;

    public JejakLangkah(Context context, AttributeSet attrs) {
        super(context, attrs);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** @param langkah banyaknya garis yang terisi (1-6) */
    void setLangkah(int langkah) {
        if (animator != null) animator.cancel();
        if (!isLaidOut() || !isShown()) {
            nilai = langkah;
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(nilai, langkah);
        animator.setDuration(360);
        animator.setInterpolator(Gaya.HALUS);
        animator.addUpdateListener(a -> {
            nilai = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float jarak = Gaya.dp(getContext(), 5);
        float lebar = (getWidth() - jarak * (JUMLAH - 1)) / JUMLAH;
        float r = getHeight() / 2f;
        for (int i = 0; i < JUMLAH; i++) {
            float x = i * (lebar + jarak);
            cat.setColor(0x3325062F);
            kotak.set(x, 0, x + lebar, getHeight());
            canvas.drawRoundRect(kotak, r, r, cat);

            float isi = Math.max(0, Math.min(1, nilai - i));
            if (isi <= 0) continue;
            cat.setColor(Gaya.TINTA);
            kotak.right = x + Math.max(getHeight(), lebar * isi);
            canvas.drawRoundRect(kotak, r, r, cat);
        }
    }
}
