package com.etdah.rembuseapps.ui;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Outline;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.OverScroller;

import androidx.annotation.NonNull;

import com.etdah.rembuseapps.Pratinjau;

/** Kertas putih yang isinya bisa digeser, dilempar, dan dicubit untuk diperbesar. */
public class WadahLembar extends FrameLayout {

    private static final float MAKS = 3f;

    private final LembarView lembar;
    private final GestureDetector geser;
    private final ScaleGestureDetector cubit;
    private final OverScroller pelempar;
    private ValueAnimator animator;

    private Pratinjau data;
    private int sheet;
    private float skala = 1f;
    private float x, y;

    public WadahLembar(Context context, AttributeSet attrs) {
        super(context, attrs);

        lembar = new LembarView(context);
        lembar.setPivotX(0);
        lembar.setPivotY(0);
        addView(lembar, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));

        // Sudut kertas dipotong oleh kartu grafis, tidak perlu lapisan tambahan.
        setClipToOutline(true);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Gaya.dp(context, 19));
            }
        });

        pelempar = new OverScroller(context);
        cubit = new ScaleGestureDetector(context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(@NonNull ScaleGestureDetector d) {
                        perbesar(skala * d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                        return true;
                    }
                });
        geser = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(@NonNull MotionEvent e) {
                hentikan();
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent a, @NonNull MotionEvent b, float dx, float dy) {
                pindah(x - dx, y - dy);
                return true;
            }

            @Override
            public boolean onFling(MotionEvent a, @NonNull MotionEvent b, float vx, float vy) {
                pelempar.fling(Math.round(x), Math.round(y), Math.round(vx), Math.round(vy),
                        Math.round(batasX()), 0, Math.round(batasY()), 0);
                postInvalidateOnAnimation();
                return true;
            }

            @Override
            public boolean onDoubleTap(@NonNull MotionEvent e) {
                perbesarHalus(skala > 1.4f ? skalaAwal() : 2f, e.getX(), e.getY());
                return true;
            }
        });
    }

    public void tampilkan(Pratinjau p, int sheetBaru) {
        data = p;
        sheet = sheetBaru;
        hentikan();
        if (getWidth() > 0) {
            x = 0;
            y = 0;
            lembar.tampilkan(p, sheetBaru, getWidth());
            skala = skalaAwal();
            terapkan();
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int lamaW, int lamaH) {
        super.onSizeChanged(w, h, lamaW, lamaH);
        // Lebar baru diketahui di sini; susun isinya setelah tata letak selesai.
        if (data != null && w > 0 && w != lamaW) post(() -> tampilkan(data, sheet));
    }

    /** Isi boleh lebih besar dari kertas. */
    @Override
    protected void measureChildWithMargins(View anak, int l, int lPakai, int t, int tPakai) {
        int bebas = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        anak.measure(bebas, bebas);
    }

    @Override
    protected void onMeasure(int l, int t) {
        super.onMeasure(l, t);
        setMeasuredDimension(MeasureSpec.getSize(l), MeasureSpec.getSize(t));
    }

    /** Dipanggil tombol − dan +. */
    public void zoom(float kali) {
        perbesarHalus(skala * kali, getWidth() / 2f, getHeight() / 2f);
    }

    private float skalaMin() {
        if (lembar.lebarIsi() == 0) return 1f;
        return Math.min(1f, Math.max(0.3f, getWidth() / lembar.lebarIsi()));
    }

    /** Sheet yang hampir muat dipaskan selebar layar; yang jauh lebih lebar digeser. */
    private float skalaAwal() {
        float pas = skalaMin();
        return pas >= 0.75f ? pas : 1f;
    }

    private float batasX() {
        return Math.min(0, getWidth() - lembar.getWidth() * skala);
    }

    private float batasY() {
        return Math.min(0, getHeight() - lembar.getHeight() * skala);
    }

    private void perbesarHalus(float tujuan, float fx, float fy) {
        hentikan();
        float akhir = Math.max(skalaMin(), Math.min(MAKS, tujuan));
        animator = ValueAnimator.ofFloat(skala, akhir);
        animator.setDuration(260);
        animator.setInterpolator(Gaya.HALUS);
        animator.addUpdateListener(a -> perbesar((float) a.getAnimatedValue(), fx, fy));
        animator.start();
    }

    /** Titik di bawah jari tetap di tempatnya saat ukuran berubah. */
    private void perbesar(float baru, float fx, float fy) {
        float s = Math.max(skalaMin(), Math.min(MAKS, baru));
        float kali = s / skala;
        skala = s;
        pindah(fx - (fx - x) * kali, fy - (fy - y) * kali);
    }

    private void pindah(float keX, float keY) {
        x = Math.max(batasX(), Math.min(0, keX));
        y = Math.max(batasY(), Math.min(0, keY));
        terapkan();
    }

    private void terapkan() {
        lembar.setScaleX(skala);
        lembar.setScaleY(skala);
        lembar.setTranslationX(x);
        lembar.setTranslationY(y);
    }

    private void hentikan() {
        pelempar.forceFinished(true);
        if (animator != null) animator.cancel();
    }

    @Override
    public void computeScroll() {
        if (pelempar.computeScrollOffset()) {
            pindah(pelempar.getCurrX(), pelempar.getCurrY());
            postInvalidateOnAnimation();
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        return true;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        cubit.onTouchEvent(e);
        if (!cubit.isInProgress()) geser.onTouchEvent(e);
        return true;
    }

    @Override
    public boolean canScrollHorizontally(int arah) {
        return arah > 0 ? x > batasX() : x < 0;
    }

    @Override
    public boolean canScrollVertically(int arah) {
        return arah > 0 ? y > batasY() : y < 0;
    }

    void kosongkan() {
        data = null;
        lembar.kosongkan();
    }

    LembarView lembar() {
        return lembar;
    }
}
