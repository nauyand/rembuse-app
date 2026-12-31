package com.etdah.rembuseapps.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;

import androidx.core.content.res.ResourcesCompat;

import com.etdah.rembuseapps.R;

/** Warna, huruf, dan irama gerak yang dipakai semua komponen. */
public final class Gaya {

    public static final int DASAR = 0xFFF6F3F8;
    public static final int TINTA = 0xFF25062F;
    public static final int REDUP = 0xFF4E3359;
    public static final int AXIUS = 0xFF730D89;
    public static final int UNGU_TEKS = 0xFF6B0C82;
    public static final int MERAH = 0xFF8A1707;
    public static final int GARIS = 0x24460A5A;

    /** Warna batang ringkasan: Material, Jasa, Operasional. */
    static final int[] WARNA_JENIS = {0xFF730D89, 0xFFB48AC3, 0xFFDCCBE4};

    /** Bergerak lalu berhenti lembut: perpindahan umum. */
    public static final Interpolator HALUS = new PathInterpolator(0.2f, 0f, 0f, 1f);
    /** Muncul ke layar. */
    public static final Interpolator MASUK = new PathInterpolator(0.05f, 0.7f, 0.1f, 1f);
    /** Meninggalkan layar. */
    public static final Interpolator KELUAR = new PathInterpolator(0.3f, 0f, 0.8f, 0.15f);
    /** Sedikit melewati tujuan lalu kembali, seperti benda kenyal. */
    public static final Interpolator KENYAL = new OvershootInterpolator(1.15f);

    private Gaya() {
    }

    public static float dp(Context c, float nilai) {
        return nilai * c.getResources().getDisplayMetrics().density;
    }

    static float sp(Context c, float nilai) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, nilai,
                c.getResources().getDisplayMetrics());
    }

    static Typeface huruf(Context c, int id) {
        Typeface t = ResourcesCompat.getFont(c, id);
        return t == null ? Typeface.DEFAULT_BOLD : t;
    }

    static Typeface semi(Context c) {
        return huruf(c, R.font.jakarta_semi);
    }

    static Typeface tebal(Context c) {
        return huruf(c, R.font.jakarta_tebal);
    }

    static Typeface ekstra(Context c) {
        return huruf(c, R.font.jakarta_ekstra);
    }

    static float campur(float a, float b, float t) {
        return a + (b - a) * t;
    }

    static int campurWarna(int a, int b, float t) {
        float u = Math.max(0f, Math.min(1f, t));
        return Color.argb(
                Math.round(campur(Color.alpha(a), Color.alpha(b), u)),
                Math.round(campur(Color.red(a), Color.red(b), u)),
                Math.round(campur(Color.green(a), Color.green(b), u)),
                Math.round(campur(Color.blue(a), Color.blue(b), u)));
    }

    static int putih(float pekat) {
        return Color.argb(Math.round(255 * Math.max(0f, Math.min(1f, pekat))), 255, 255, 255);
    }
}
