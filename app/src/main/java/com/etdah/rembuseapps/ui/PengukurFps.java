package com.etdah.rembuseapps.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.Choreographer;

import androidx.appcompat.widget.AppCompatTextView;

/** Angka FPS langsung di layar, untuk memeriksa kelancaran di HP sebenarnya. */
public class PengukurFps extends AppCompatTextView implements Choreographer.FrameCallback {

    private boolean jalan;
    private long awal;
    private int jumlah;

    public PengukurFps(Context context, AttributeSet attrs) {
        super(context, attrs);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xD925062F);
        g.setCornerRadius(Gaya.dp(context, 12));
        setBackground(g);
        setTextColor(0xFFFFFFFF);
        setFontFeatureSettings("tnum");
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setVisibility(GONE);
    }

    public void setAktif(boolean aktif) {
        setVisibility(aktif ? VISIBLE : GONE);
        if (aktif == jalan) return;
        jalan = aktif;
        awal = 0;
        if (aktif) {
            Choreographer.getInstance().postFrameCallback(this);
        } else {
            Choreographer.getInstance().removeFrameCallback(this);
        }
    }

    @Override
    public void doFrame(long waktu) {
        if (!jalan) return;
        if (awal == 0) {
            awal = waktu;
            jumlah = 0;
        } else {
            jumlah++;
            long lama = waktu - awal;
            if (lama >= 500_000_000L) {
                setText(Math.round(jumlah * 1e9f / lama) + " fps  •  layar "
                        + LayarCepat.sekarang((Activity) getContext()) + " Hz");
                awal = waktu;
                jumlah = 0;
            }
        }
        // Meminta gambar ulang, supaya yang diukur frame yang benar-benar tampil.
        invalidate();
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    protected void onDetachedFromWindow() {
        setAktif(false);
        super.onDetachedFromWindow();
    }
}
