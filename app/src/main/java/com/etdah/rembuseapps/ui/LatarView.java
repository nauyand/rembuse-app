package com.etdah.rembuseapps.ui;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.util.LruCache;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import androidx.core.graphics.PathParser;

import com.etdah.rembuseapps.R;

/**
 * Latar diam di belakang semua panel kaca.
 *
 * Karena tidak pernah bergerak, versi buramnya cukup dibuat SEKALI. Panel kaca
 * tinggal memotong gambar buram itu, jadi tidak ada efek blur yang dihitung
 * ulang di tiap frame. Ini yang membuat tampilan kaca tetap ringan di HP biasa.
 */
public class LatarView extends View {

    /** Ukuran kanvas pada desain. */
    private static final float LEBAR = 390f;
    private static final float TINGGI = 844f;

    /** Bar miring: x1, y1, x2, y2, tebal. Logo: x, y, skala. */
    private static final float[][] BAR = {
            {400, 20, 250, 270, 120}, {-10, 210, 120, -10, 120}, {420, 250, 250, 540, 130}
    };
    private static final float[][] LOGO = {
            {-70, 398, 0.74f}, {-250, 250, 0.86f}, {-420, 120, 0.98f}
    };

    /** Blur 27 px pada desain; gambar buram dibuat 1/4 ukuran dp. */
    private static final float SKALA_BURAM = 0.25f;
    private static final int RADIUS_BURAM = 6;

    /** Lebar maksimal gambar latar yang tajam, supaya hemat memori. */
    private static final int LEBAR_MAKS = 720;

    private static final LruCache<String, Lukisan> SIMPANAN = new LruCache<>(3);

    /** Latar yang sudah jadi: versi tajam dan versi buram. */
    static class Lukisan {
        Bitmap tajam, buram;
        float skalaBuram;
    }

    private final Paint cat = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect tujuan = new Rect();
    private final int varian;
    private Lukisan lukisan;

    public LatarView(Context context) {
        this(context, null);
    }

    public LatarView(Context context, AttributeSet attrs) {
        super(context, attrs);
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.LatarView);
        varian = Math.max(0, Math.min(2, a.getInt(R.styleable.LatarView_varian, 0)));
        a.recycle();
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onSizeChanged(int w, int h, int lamaW, int lamaH) {
        super.onSizeChanged(w, h, lamaW, lamaH);
        lukisan = w > 0 && h > 0 ? ambil(w, h) : null;
        tujuan.set(0, 0, w, h);
    }

    private Lukisan ambil(int w, int h) {
        String kunci = w + "x" + h + "-" + varian;
        Lukisan l = SIMPANAN.get(kunci);
        if (l != null) return l;

        l = new Lukisan();
        float kecil = Math.min(1f, (float) LEBAR_MAKS / w);
        l.tajam = lukis(Math.round(w * kecil), Math.round(h * kecil));

        float dp = getResources().getDisplayMetrics().density;
        int bw = Math.max(8, Math.round(w / dp * SKALA_BURAM));
        int bh = Math.max(8, Math.round(h / dp * SKALA_BURAM));
        l.buram = buramkan(lukis(bw, bh));
        l.skalaBuram = (float) w / bw;

        SIMPANAN.put(kunci, l);
        return l;
    }

    /** Menggambar latar memenuhi ukuran yang diminta (dipotong, tidak gepeng). */
    private Bitmap lukis(int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(Gaya.DASAR);

        float skala = Math.max(w / LEBAR, h / TINGGI);
        c.translate((w - LEBAR * skala) / 2f, (h - TINGGI * skala) / 2f);
        c.scale(skala, skala);

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFEAE1EF);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        float[] bar = BAR[varian];
        p.setStrokeWidth(bar[4]);
        c.drawLine(bar[0], bar[1], bar[2], bar[3], p);

        Path logo = PathParser.createPathFromPathData(getResources().getString(R.string.jalur_logo));
        logo.setFillType(Path.FillType.EVEN_ODD);
        float[] letak = LOGO[varian];
        c.translate(letak[0], letak[1]);
        c.scale(letak[2], letak[2]);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFD6C5DF);
        c.drawPath(logo, p);
        return b;
    }

    /** Tiga kali blur kotak, hasilnya mendekati blur Gauss. */
    private static Bitmap buramkan(Bitmap b) {
        int w = b.getWidth();
        int h = b.getHeight();
        int[] a = new int[w * h];
        int[] t = new int[w * h];
        b.getPixels(a, 0, w, 0, 0, w, h);
        for (int i = 0; i < 3; i++) {
            kotak(a, t, w, h);
            kotak(t, a, h, w);
        }
        b.setPixels(a, 0, w, 0, 0, w, h);
        return b;
    }

    /** Meratakan tiap baris, hasilnya ditulis sebagai kolom (tertranspos). */
    private static void kotak(int[] dari, int[] ke, int w, int h) {
        int n = RADIUS_BURAM * 2 + 1;
        for (int y = 0; y < h; y++) {
            int awal = y * w;
            int r = 0, g = 0, b = 0;
            for (int i = -RADIUS_BURAM; i <= RADIUS_BURAM; i++) {
                int p = dari[awal + Math.max(0, Math.min(w - 1, i))];
                r += (p >> 16) & 255;
                g += (p >> 8) & 255;
                b += p & 255;
            }
            for (int x = 0; x < w; x++) {
                ke[x * h + y] = 0xFF000000 | (r / n) << 16 | (g / n) << 8 | (b / n);
                int masuk = dari[awal + Math.min(w - 1, x + RADIUS_BURAM + 1)];
                int keluar = dari[awal + Math.max(0, x - RADIUS_BURAM)];
                r += ((masuk >> 16) & 255) - ((keluar >> 16) & 255);
                g += ((masuk >> 8) & 255) - ((keluar >> 8) & 255);
                b += (masuk & 255) - (keluar & 255);
            }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (lukisan != null) canvas.drawBitmap(lukisan.tajam, null, tujuan, cat);
    }

    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }

    /** Pewarna berisi latar buram, atau null jika latar belum punya ukuran. */
    BitmapShader pewarna() {
        return lukisan == null ? null
                : new BitmapShader(lukisan.buram, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    }

    /** Menggeser pewarna supaya potongannya tepat di posisi panel. */
    void geser(Matrix m, float x, float y) {
        m.setScale(lukisan.skalaBuram, lukisan.skalaBuram);
        m.postTranslate(-x, -y);
    }

    Bitmap gambarTajam() {
        return lukisan == null ? null : lukisan.tajam;
    }

    /** Latar terdekat di belakang sebuah tampilan. */
    static LatarView cari(View v) {
        ViewParent p = v.getParent();
        while (p instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) p;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (g.getChildAt(i) instanceof LatarView) return (LatarView) g.getChildAt(i);
            }
            p = p.getParent();
        }
        return null;
    }
}
