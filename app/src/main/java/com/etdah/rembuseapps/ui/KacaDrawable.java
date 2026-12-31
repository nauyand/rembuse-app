package com.etdah.rembuseapps.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.util.LruCache;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Permukaan kaca atau tombol dengan tepi bawah tebal.
 *
 * Tepi dan bayangan digambar DI LUAR batas tampilan, jadi induknya harus
 * memakai clipChildren="false".
 */
public class KacaDrawable extends Drawable {

    private final float dp;
    private final float radius;
    private final float tebal;

    /** Warna tepi dari atas ke bawah. */
    private int[] lapis = {0xF2FFFFFF, 0xF5E9E0EE, 0xB3B29CBE};

    /** Permukaan: warna atas, bawah, dan pantulan di tepi bawah. */
    private int atas, bawah, pantul;
    private boolean tembusPandang;

    /** Garis tepi: atas dan samping. */
    private int garisAtas = Color.WHITE;
    private int garisSamping = 0xB3FFFFFF;
    private float tebalGaris;
    private int garisLuar = 0;

    /** Bayangan: warna, blur (sigma), turun, menyusut. */
    private int warnaBayangan = 0x3D3A2246;
    private float sigma, turun, susut;

    private float tekan;
    private float tinggiTambahan;
    private int alpha = 255;

    private BitmapShader latar;
    private final Matrix matriks = new Matrix();

    private final Paint catLatar = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint catMuka = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint catLapis = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint catGaris = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint catBayangan = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF kotak = new RectF();
    private float tinggiShader = -1;

    private KacaDrawable(Context c, float radius, float tebal) {
        dp = c.getResources().getDisplayMetrics().density;
        this.radius = radius;
        this.tebal = tebal;
        tebalGaris = 1.5f * dp;
        catGaris.setStyle(Paint.Style.STROKE);
    }

    /** Panel kaca: latar buram terlihat samar di baliknya. */
    static KacaDrawable kaca(Context c, float radius, float tebal, float pekatAtas, float pekatBawah) {
        KacaDrawable k = new KacaDrawable(c, radius, tebal);
        k.tembusPandang = true;
        k.atas = Gaya.putih(pekatAtas);
        k.bawah = Gaya.putih(pekatBawah);
        k.pantul = Gaya.putih(Math.max(pekatBawah, 0.82f));
        k.sigma = 14 * k.dp;
        k.turun = tebal + 18 * k.dp;
        k.susut = 8 * k.dp;
        return k;
    }

    /** Tombol utama ungu Axius. */
    static KacaDrawable ungu(Context c, float radius, float tebal) {
        KacaDrawable k = new KacaDrawable(c, radius, tebal);
        k.lapis = new int[]{0xFF9A5CAC, 0xFF74308A, 0xFF520C63};
        k.atas = 0xFF7D1794;
        k.bawah = 0xFF6A0B80;
        k.pantul = 0xFF85309A;
        k.garisAtas = 0x99FFFFFF;
        k.garisSamping = 0x38FFFFFF;
        k.garisLuar = 0xB3FFFFFF;
        k.warnaBayangan = 0x573A2246;
        k.sigma = 12 * k.dp;
        k.turun = tebal + 15 * k.dp;
        k.susut = 8 * k.dp;
        return k;
    }

    /** Pil ungu penanda menu aktif: tepi tipis satu warna. */
    static KacaDrawable unguTipis(Context c, float radius, float tebal) {
        KacaDrawable k = ungu(c, radius, tebal);
        k.lapis = new int[]{0xFF520C63};
        k.garisLuar = 0;
        k.warnaBayangan = 0x733A2246;
        k.sigma = 6 * k.dp;
        k.turun = 8 * k.dp;
        k.susut = 3 * k.dp;
        return k;
    }

    /** Tombol putih timbul. */
    static KacaDrawable putih(Context c, float radius, float tebal) {
        KacaDrawable k = new KacaDrawable(c, radius, tebal);
        k.lapis = new int[]{0xFFCDBFD5};
        k.atas = Color.WHITE;
        k.bawah = 0xFFFAF0FE;
        k.pantul = 0xFFFAF0FE;
        k.garisSamping = 0;
        k.garisAtas = Color.WHITE;
        k.warnaBayangan = 0x523A2246;
        k.sigma = 6 * k.dp;
        k.turun = 8 * k.dp;
        k.susut = 4 * k.dp;
        return k;
    }

    void setTekan(float nilai) {
        if (tekan == nilai) return;
        tekan = nilai;
        invalidateSelf();
    }

    /** Seberapa jauh permukaan turun saat ditekan. */
    float geserTekan() {
        return tekan * tebal * 0.7f;
    }

    /** Menggambar panel lebih tinggi/pendek dari ukuran aslinya (untuk animasi). */
    void setTinggiTambahan(float px) {
        tinggiTambahan = px;
        invalidateSelf();
    }

    void setLatar(@Nullable LatarView sumber, float x, float y) {
        if (sumber == null) return;
        if (latar == null) {
            latar = sumber.pewarna();
            catLatar.setShader(latar);
        }
        if (latar == null) return;
        sumber.geser(matriks, x, y);
        latar.setLocalMatrix(matriks);
        invalidateSelf();
    }

    void lepasLatar() {
        latar = null;
        catLatar.setShader(null);
    }

    boolean butuhLatar() {
        return tembusPandang;
    }

    @Override
    public void draw(@NonNull Canvas c) {
        Rect b = getBounds();
        float w = b.width();
        float h = b.height() + tinggiTambahan;
        if (w <= 0 || h <= 0 || alpha == 0) return;

        float r = Math.min(radius, Math.min(w, h) / 2f);
        float p = geserTekan();

        int simpan = c.save();
        c.translate(b.left, b.top);

        gambarBayangan(c, w, h, r, p);

        // Tepi tebal hanya terlihat di bawah, jadi hanya bagian itu digambar.
        int klip = c.save();
        c.clipRect(-dp, h - r, w + dp, h + tebal + dp);
        for (int i = lapis.length; i >= 1; i--) {
            float turunLapis = p + (tebal - p) * i / lapis.length;
            catLapis.setColor(redup(lapis[i - 1]));
            kotak.set(0, Math.min(h - 2 * r, h / 2f) + turunLapis, w, h + turunLapis);
            c.drawRoundRect(kotak, r, r, catLapis);
        }
        c.restoreToCount(klip);

        if (garisLuar != 0) {
            catLapis.setColor(redup(garisLuar));
            kotak.set(-dp, p - dp, w + dp, h + p + dp);
            c.drawRoundRect(kotak, r + dp, r + dp, catLapis);
        }

        c.translate(0, p);
        siapkanShader(h);

        kotak.set(0, 0, w, h);
        if (tembusPandang) {
            if (latar == null) {
                catLatar.setColor(Gaya.DASAR);
            }
            catLatar.setAlpha(alpha);
            c.drawRoundRect(kotak, r, r, catLatar);
        }
        catMuka.setAlpha(alpha);
        c.drawRoundRect(kotak, r, r, catMuka);

        catGaris.setAlpha(alpha);
        catGaris.setStrokeWidth(tebalGaris);
        float s = tebalGaris / 2f;
        kotak.inset(s, s);
        c.drawRoundRect(kotak, r - s, r - s, catGaris);

        c.restoreToCount(simpan);
    }

    private int redup(int warna) {
        return alpha == 255 ? warna
                : (warna & 0x00FFFFFF) | (Color.alpha(warna) * alpha / 255) << 24;
    }

    private void siapkanShader(float h) {
        if (tinggiShader == h) return;
        tinggiShader = h;

        float mulai = Math.max(0.35f, 1f - 14 * dp / h);
        catMuka.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{atas, bawah, pantul}, new float[]{0, mulai, 1}, Shader.TileMode.CLAMP));
        float ujung = Math.min(0.5f, 12 * dp / h);
        catGaris.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{garisAtas, garisSamping, garisSamping},
                new float[]{0, ujung, 1}, Shader.TileMode.CLAMP));
    }

    // =====================================================================
    // Bayangan: gambar kecil yang dibuat sekali lalu direntangkan
    // =====================================================================

    private static final LruCache<String, Bitmap> BAYANGAN = new LruCache<>(24);
    private static final Rect SRC = new Rect();
    private static final RectF DST = new RectF();

    private void gambarBayangan(Canvas c, float w, float h, float r, float p) {
        float bw = w - 2 * susut;
        float bh = h - 2 * susut;
        if (bw <= 0 || bh <= 0) return;

        float br = Math.max(1, Math.min(r - susut / 2f, Math.min(bw, bh) / 2f));
        float tepi = 2.4f * sigma;
        float sudut = br + tepi;

        // Bagian tengah boleh direntangkan hanya jika cukup besar.
        float inti = 2 * dp;
        boolean lebar = bw + 2 * tepi > 2 * sudut + inti;
        boolean tinggi = bh + 2 * tepi > 2 * sudut + inti;
        float gw = lebar ? 2 * br + inti : bw;
        float gh = tinggi ? 2 * br + inti : bh;

        float skala = Math.min(1f, 7f / sigma);
        Bitmap g = bayangan(gw, gh, br, tepi, skala);

        float x0 = susut - tepi;
        float y0 = susut - tepi + turun - p * 0.6f;
        float x3 = x0 + bw + 2 * tepi;
        float y3 = y0 + bh + 2 * tepi;

        float[] x = lebar ? new float[]{x0, x0 + sudut, x3 - sudut, x3} : new float[]{x0, x3};
        float[] y = tinggi ? new float[]{y0, y0 + sudut, y3 - sudut, y3} : new float[]{y0, y3};
        int is = Math.round(sudut * skala);
        int[] sx = lebar ? new int[]{0, is, g.getWidth() - is, g.getWidth()}
                : new int[]{0, g.getWidth()};
        int[] sy = tinggi ? new int[]{0, is, g.getHeight() - is, g.getHeight()}
                : new int[]{0, g.getHeight()};

        catBayangan.setAlpha(Math.round(alpha * (1f - 0.35f * Math.max(0, tekan))));
        for (int j = 0; j < y.length - 1; j++) {
            for (int i = 0; i < x.length - 1; i++) {
                // Tengahnya selalu tertutup panel.
                if (lebar && tinggi && i == 1 && j <= 1) continue;
                SRC.set(sx[i], sy[j], sx[i + 1], sy[j + 1]);
                DST.set(x[i], y[j], x[i + 1], y[j + 1]);
                c.drawBitmap(g, SRC, DST, catBayangan);
            }
        }
    }

    private Bitmap bayangan(float w, float h, float r, float tepi, float skala) {
        String kunci = Math.round(w) + "," + Math.round(h) + "," + Math.round(r) + ","
                + Math.round(sigma) + "," + warnaBayangan;
        Bitmap b = BAYANGAN.get(kunci);
        if (b != null) return b;

        b = Bitmap.createBitmap(Math.max(1, Math.round((w + 2 * tepi) * skala)),
                Math.max(1, Math.round((h + 2 * tepi) * skala)), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(warnaBayangan);
        p.setMaskFilter(new BlurMaskFilter(
                Math.max(1f, (sigma * skala - 0.5f) / 0.57735f), BlurMaskFilter.Blur.NORMAL));
        RectF k = new RectF(tepi * skala, tepi * skala,
                (tepi + w) * skala, (tepi + h) * skala);
        c.drawRoundRect(k, r * skala, r * skala, p);
        BAYANGAN.put(kunci, b);
        return b;
    }

    @Override
    public void setAlpha(int nilai) {
        if (alpha == nilai) return;
        alpha = nilai;
        invalidateSelf();
    }

    @Override
    public int getAlpha() {
        return alpha;
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter filter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
