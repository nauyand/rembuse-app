package com.etdah.rembuseapps.ui;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;

import com.etdah.rembuseapps.R;

/** Panel kaca. Jika bisa diklik, panel ikut turun saat ditekan. */
public class PanelKaca extends LinearLayout implements ViewTreeObserver.OnPreDrawListener {

    private final KacaDrawable kaca;
    private final Tekanan tekanan;
    private LatarView latar;
    private int posisiX = Integer.MIN_VALUE;
    private int posisiY = Integer.MIN_VALUE;

    public PanelKaca(Context context) {
        this(context, null);
    }

    public PanelKaca(Context context, AttributeSet attrs) {
        super(context, attrs);

        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.PanelKaca);
        kaca = KacaDrawable.kaca(context,
                a.getDimension(R.styleable.PanelKaca_radius, Gaya.dp(context, 30)),
                a.getDimension(R.styleable.PanelKaca_tebal, Gaya.dp(context, 9)),
                a.getFloat(R.styleable.PanelKaca_pekatAtas, 0.64f),
                a.getFloat(R.styleable.PanelKaca_pekatBawah, 0.37f));
        a.recycle();

        setBackground(kaca);
        setClipChildren(false);
        setClipToPadding(false);

        tekanan = new Tekanan(nilai -> {
            kaca.setTekan(nilai);
            invalidate();
        });
    }

    KacaDrawable kaca() {
        return kaca;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        latar = LatarView.cari(this);
        posisiX = Integer.MIN_VALUE;
        getViewTreeObserver().addOnPreDrawListener(this);
    }

    @Override
    protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnPreDrawListener(this);
        kaca.lepasLatar();
        super.onDetachedFromWindow();
    }

    /** Potongan latar buram mengikuti letak panel, misalnya saat digulir. */
    @Override
    public boolean onPreDraw() {
        if (latar == null || latar.getWidth() == 0 || !isShown()) return true;

        int x = 0;
        int y = 0;
        View v = this;
        while (v != latar.getParent()) {
            x += v.getLeft();
            y += v.getTop();
            ViewParent p = v.getParent();
            if (!(p instanceof View)) break;
            v = (View) p;
            x -= v.getScrollX();
            y -= v.getScrollY();
        }

        // Yang berada di luar layar tidak perlu diperbarui.
        boolean terlihat = y < latar.getHeight() && y + getHeight() > -latar.getHeight() / 4;
        if (terlihat && (x != posisiX || y != posisiY)) {
            posisiX = x;
            posisiY = y;
            kaca.setLatar(latar, x, y);
        }
        return true;
    }

    @Override
    public void setPressed(boolean pressed) {
        super.setPressed(pressed);
        if (tekanan != null && isClickable()) tekanan.ubah(pressed);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        float turun = kaca.geserTekan();
        if (turun == 0) {
            super.dispatchDraw(canvas);
            return;
        }
        int simpan = canvas.save();
        canvas.translate(0, turun);
        super.dispatchDraw(canvas);
        canvas.restoreToCount(simpan);
    }

    /** false: saat memudar, tepi dan bayangan di luar batas tidak terpotong. */
    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }
}
