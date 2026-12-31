package com.etdah.rembuseapps.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/**
 * Tempat gambar contoh di Cara pakai. Gambarnya dirancang pada bidang
 * 358 x 320 dp, lalu diperkecil atau diperbesar supaya muat di layar apa pun.
 */
public class MuatGambar extends FrameLayout {

    private static final float LEBAR = 358;
    private static final float TINGGI = 320;
    private static final float SKALA_MAKS = 1.25f;

    public MuatGambar(Context context, AttributeSet attrs) {
        super(context, attrs);
        // Hanya gambar: isinya sudah dijelaskan oleh teks langkah di bawahnya.
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
    }

    @Override
    protected void onMeasure(int lebarSpec, int tinggiSpec) {
        int w = MeasureSpec.getSize(lebarSpec);
        int h = MeasureSpec.getMode(tinggiSpec) == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(tinggiSpec) : getSuggestedMinimumHeight();
        int lebar = MeasureSpec.makeMeasureSpec(
                Math.round(Gaya.dp(getContext(), LEBAR)), MeasureSpec.EXACTLY);
        int tinggi = MeasureSpec.makeMeasureSpec(
                Math.round(Gaya.dp(getContext(), TINGGI)), MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).measure(lebar, tinggi);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onLayout(boolean berubah, int l, int t, int r, int b) {
        int w = r - l;
        int h = b - t;
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            float skala = Math.min(SKALA_MAKS, Math.min(
                    (float) w / v.getMeasuredWidth(), (float) h / v.getMeasuredHeight()));
            v.setPivotX(0);
            v.setPivotY(0);
            v.setScaleX(skala);
            v.setScaleY(skala);
            int x = Math.round((w - v.getMeasuredWidth() * skala) / 2f);
            int y = Math.round((h - v.getMeasuredHeight() * skala) / 2f);
            v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
        }
    }

    /** Tombol pada gambar contoh tidak bisa ditekan. */
    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        return true;
    }
}
