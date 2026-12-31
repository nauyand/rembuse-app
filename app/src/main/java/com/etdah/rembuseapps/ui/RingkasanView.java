package com.etdah.rembuseapps.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import java.text.NumberFormat;
import java.util.Locale;

/** Pembagian pengeluaran per jenis: satu batang bertumpuk dan keterangannya. */
public class RingkasanView extends View {

    private static final String[] LABEL = {"Material", "Jasa", "Operasional"};

    private final double[] nilai = new double[3];
    private final float[] dari = new float[3];
    private final float[] ke = new float[3];
    private final float[] bagian = new float[3];
    private final float[] lebarKolom = new float[3];

    /** Bagian batang yang terisi (1 = penuh). */
    private float isiDari, isiKe, isi;
    private float tumbuh = 1f;
    private ValueAnimator animator;

    private final Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint angka = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF kotak = new RectF();
    private final Path klip = new Path();
    private final NumberFormat format = NumberFormat.getIntegerInstance(new Locale("id", "ID"));
    private final float tinggiBatang;

    public RingkasanView(Context context) {
        this(context, null);
    }

    public RingkasanView(Context context, AttributeSet attrs) {
        super(context, attrs);
        tinggiBatang = Gaya.dp(context, 18);

        label.setTypeface(Gaya.semi(context));
        label.setTextSize(Gaya.sp(context, 13));
        label.setColor(Gaya.REDUP);
        angka.setTypeface(Gaya.ekstra(context));
        angka.setTextSize(Gaya.sp(context, 15));
        angka.setColor(Gaya.TINTA);
        angka.setFontFeatureSettings("tnum");
    }

    public void setData(double material, double jasa, double operasional) {
        nilai[0] = material;
        nilai[1] = jasa;
        nilai[2] = operasional;
        double total = material + jasa + operasional;

        for (int i = 0; i < 3; i++) {
            dari[i] = bagian[i];
            ke[i] = total > 0 ? (float) (nilai[i] / total) : bagian[i];
        }
        isiDari = isi;
        isiKe = total > 0 ? 1f : 0f;

        setContentDescription(total > 0
                ? "Material Rp" + format.format(material) + ", Jasa Rp" + format.format(jasa)
                        + ", Operasional Rp" + format.format(operasional)
                : "Belum ada pengeluaran");

        jalankan(isLaidOut() && isShown());
    }

    /** Batang tumbuh dari kiri, saat halaman dibuka. */
    public void tumbuhDariAwal() {
        isiDari = 0f;
        System.arraycopy(ke, 0, dari, 0, 3);
        jalankan(true);
    }

    private void jalankan(boolean animasi) {
        if (animator != null) animator.cancel();
        if (!animasi) {
            tumbuh = 1f;
            hitung();
            return;
        }
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(620);
        animator.setInterpolator(Gaya.MASUK);
        animator.addUpdateListener(a -> {
            tumbuh = (float) a.getAnimatedValue();
            hitung();
        });
        animator.start();
    }

    private void hitung() {
        for (int i = 0; i < 3; i++) bagian[i] = Gaya.campur(dari[i], ke[i], tumbuh);
        isi = Gaya.campur(isiDari, isiKe, tumbuh);
        invalidate();
    }

    private float tinggiBaris(Paint p) {
        return p.descent() - p.ascent();
    }

    @Override
    protected void onMeasure(int lebarSpec, int tinggiSpec) {
        float tinggi = tinggiBatang + Gaya.dp(getContext(), 14)
                + tinggiBaris(label) + Gaya.dp(getContext(), 1) + tinggiBaris(angka);
        setMeasuredDimension(MeasureSpec.getSize(lebarSpec), Math.round(tinggi));
    }

    @Override
    protected void onSizeChanged(int w, int h, int lamaW, int lamaH) {
        super.onSizeChanged(w, h, lamaW, lamaH);
        klip.reset();
        klip.addRoundRect(new RectF(0, 0, w, tinggiBatang),
                tinggiBatang / 2, tinggiBatang / 2, Path.Direction.CW);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float jarak = Gaya.dp(getContext(), 3);

        int simpan = canvas.save();
        canvas.clipPath(klip);
        cat.setColor(0x21460A5A);
        canvas.drawRect(0, 0, w, tinggiBatang, cat);

        float x = 0;
        float penuh = w * isi;
        for (int i = 0; i < 3; i++) {
            float lebar = penuh * bagian[i];
            if (lebar <= 0.5f) continue;
            // Celah hanya di antara dua warna, tidak di ujung batang.
            float celah = x + lebar < penuh - 0.5f ? jarak : 0;
            cat.setColor(Gaya.WARNA_JENIS[i]);
            canvas.drawRect(x, 0, Math.max(x + 1, x + lebar - celah), tinggiBatang, cat);
            x += lebar;
        }
        canvas.restoreToCount(simpan);

        float yLabel = tinggiBatang + Gaya.dp(getContext(), 14) - label.ascent();
        float yAngka = yLabel + label.descent() + Gaya.dp(getContext(), 1) - angka.ascent();
        float titik = Gaya.dp(getContext(), 10);
        float sela = Gaya.dp(getContext(), 6);

        float[] lebar = lebarKolom;
        float jumlah = 0;
        for (int i = 0; i < 3; i++) {
            lebar[i] = Math.max(titik + sela + label.measureText(LABEL[i]),
                    angka.measureText(format.format(nilai[i])));
            jumlah += lebar[i];
        }
        float antara = Math.max(sela, (w - jumlah) / 2f);

        x = 0;
        for (int i = 0; i < 3; i++) {
            float tengah = yLabel + (label.ascent() + label.descent()) / 2f;
            kotak.set(x, tengah - titik / 2, x + titik, tengah + titik / 2);
            cat.setColor(Gaya.WARNA_JENIS[i]);
            float r = Gaya.dp(getContext(), 4);
            canvas.drawRoundRect(kotak, r, r, cat);
            canvas.drawText(LABEL[i], x + titik + sela, yLabel, label);
            canvas.drawText(format.format(nilai[i]), x, yAngka, angka);
            x += lebar[i] + antara;
        }
    }
}
