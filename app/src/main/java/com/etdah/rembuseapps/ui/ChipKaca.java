package com.etdah.rembuseapps.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.appcompat.widget.AppCompatTextView;

/** Tombol saringan berbentuk pil; warnanya berubah halus saat dipilih. */
public class ChipKaca extends AppCompatTextView {

    private final Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF kotak = new RectF();
    private final Tekanan tekanan;
    private ValueAnimator animator;
    private boolean dipilih;
    private float pilih;
    private float tekan;

    public ChipKaca(Context context) {
        this(context, null);
    }

    public ChipKaca(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
        setFocusable(true);
        tekanan = new Tekanan(nilai -> {
            tekan = nilai;
            invalidate();
        });
    }

    public void setDipilih(boolean ya) {
        if (dipilih == ya) return;
        dipilih = ya;
        if (animator != null) animator.cancel();
        if (!isLaidOut()) {
            terapkan(ya ? 1f : 0f);
            return;
        }
        animator = ValueAnimator.ofFloat(pilih, ya ? 1f : 0f);
        animator.setDuration(200);
        animator.setInterpolator(Gaya.HALUS);
        animator.addUpdateListener(a -> terapkan((float) a.getAnimatedValue()));
        animator.start();
    }

    private void terapkan(float nilai) {
        pilih = nilai;
        setTextColor(Gaya.campurWarna(Gaya.TINTA, 0xFFFFFFFF, nilai));
        invalidate();
    }

    @Override
    public void setPressed(boolean pressed) {
        super.setPressed(pressed);
        if (tekanan != null) tekanan.ubah(pressed);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(android.widget.Button.class.getName());
        info.setSelected(dipilih);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float tepi = Gaya.dp(getContext(), 3);
        float turun = tepi * 0.8f * tekan;
        float r = getHeight() / 2f;

        cat.setColor(Gaya.campurWarna(0xFFCFC3D8, 0x00CFC3D8, pilih));
        kotak.set(0, tepi, getWidth(), getHeight() + tepi);
        canvas.drawRoundRect(kotak, r, r, cat);

        canvas.translate(0, turun);
        cat.setColor(Gaya.campurWarna(0xFFFBF9FC, Gaya.TINTA, pilih));
        kotak.set(0, 0, getWidth(), getHeight());
        canvas.drawRoundRect(kotak, r, r, cat);
        super.onDraw(canvas);
        canvas.translate(0, -turun);
    }

    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }
}
