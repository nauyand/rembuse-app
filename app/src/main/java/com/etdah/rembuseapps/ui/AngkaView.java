package com.etdah.rembuseapps.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.util.AttributeSet;

import androidx.appcompat.widget.AppCompatTextView;

/** Teks angka yang berhitung naik/turun ke nilai barunya. */
public class AngkaView extends AppCompatTextView {

    public interface Format {
        String teks(double nilai);
    }

    private Format format = nilai -> String.valueOf(Math.round(nilai));
    private double nilai = Double.NaN;
    private double tampil;
    private ValueAnimator animator;

    public AngkaView(Context context) {
        this(context, null);
    }

    public AngkaView(Context context, AttributeSet attrs) {
        super(context, attrs);
        // Lebar tiap angka sama, supaya tulisan tidak bergetar saat berhitung.
        setFontFeatureSettings("tnum");
    }

    public void setFormat(Format f) {
        format = f;
    }

    /** Langsung menampilkan nilai akhir jika halaman tidak sedang terlihat. */
    public void setNilai(double baru) {
        if (baru == nilai) return;
        boolean pertama = Double.isNaN(nilai);
        nilai = baru;
        if (animator != null) animator.cancel();
        if (pertama || !isLaidOut() || !isShown()) {
            tampilkan(baru);
        } else {
            hitungDari(tampil);
        }
    }

    /** Mengulang hitungan dari angka tertentu, misalnya saat halaman dibuka. */
    public void hitungDari(double awal) {
        if (Double.isNaN(nilai) || awal == nilai) return;
        if (animator != null) animator.cancel();
        double tujuan = nilai;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(620);
        animator.setInterpolator(Gaya.MASUK);
        animator.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            tampilkan(t >= 1f ? tujuan : awal + (tujuan - awal) * t);
        });
        animator.start();
    }

    private void tampilkan(double n) {
        tampil = n;
        setText(format.teks(n));
    }
}
