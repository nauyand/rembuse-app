package com.etdah.rembuseapps.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.View;

import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.graphics.drawable.DrawableCompat;

import com.etdah.rembuseapps.R;

import java.io.File;

/**
 * Satu transaksi di tab Rekap: foto bon, nama barang, jenis, dan harga.
 *
 * Digambar sebagai satu tampilan (bukan susunan banyak tampilan) supaya daftar
 * sampai 99 transaksi tetap ringan.
 */
public class BarisTransaksiView extends View {

    private final TextPaint catJudul = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint catKeterangan = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint catHarga = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint catFoto = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint putus = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF kotak = new RectF();
    private final Matrix matriks = new Matrix();
    private final Drawable kamera;
    private final Tekanan tekanan;

    private String judul = "";
    private String keterangan = "";
    private String harga = "";
    private String judulTampil = "";
    private String keteranganTampil = "";
    private float lebarBelum;
    private boolean adaBon;
    private boolean diedit;
    private boolean garisBawah;
    private String kunciFoto = "";
    private Bitmap foto;
    private float pudar = 1f;
    private float tekan;

    public BarisTransaksiView(Context context) {
        this(context, null);
    }

    public BarisTransaksiView(Context context, AttributeSet attrs) {
        super(context, attrs);

        catJudul.setTypeface(Gaya.tebal(context));
        catJudul.setTextSize(Gaya.sp(context, 15));
        catJudul.setColor(Gaya.TINTA);
        catKeterangan.setTypeface(Gaya.semi(context));
        catKeterangan.setTextSize(Gaya.sp(context, 13));
        catHarga.setTypeface(Gaya.ekstra(context));
        catHarga.setTextSize(Gaya.sp(context, 15));
        catHarga.setColor(Gaya.TINTA);
        catHarga.setTextAlign(Paint.Align.RIGHT);
        catHarga.setFontFeatureSettings("tnum");

        putus.setStyle(Paint.Style.STROKE);
        putus.setStrokeWidth(Gaya.dp(context, 2));
        putus.setColor(Gaya.MERAH);
        putus.setPathEffect(new DashPathEffect(
                new float[]{Gaya.dp(context, 5), Gaya.dp(context, 3.6f)}, 0));

        Drawable d = AppCompatResources.getDrawable(context, R.drawable.ic_kamera);
        kamera = DrawableCompat.wrap(d).mutate();
        DrawableCompat.setTint(kamera, Gaya.MERAH);
        int s = Math.round(Gaya.dp(context, 20));
        kamera.setBounds(0, 0, s, s);

        setClickable(true);
        setFocusable(true);
        tekanan = new Tekanan(nilai -> {
            tekan = nilai;
            invalidate();
        });
    }

    /**
     * @param adaBon      true jika transaksi punya foto bon
     * @param fotoPertama foto bon pertama, atau null jika tidak ada atau masih diproses
     * @param deskripsi   dibacakan untuk pengguna pembaca layar
     */
    public void isi(String judul, String keterangan, String harga, boolean adaBon,
                    File fotoPertama, boolean diedit, boolean garisBawah, String deskripsi) {
        this.judul = judul;
        this.keterangan = keterangan;
        this.harga = harga;
        this.diedit = diedit;
        this.garisBawah = garisBawah;
        this.adaBon = adaBon;
        setContentDescription(deskripsi);
        potongTeks();
        muatFoto(fotoPertama);
        invalidate();
    }

    /** Untuk gambar contoh di Cara pakai: foto dari gambar bawaan aplikasi. */
    void pasangContohFoto(Bitmap b) {
        adaBon = true;
        foto = b;
        catFoto.setShader(new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        potongTeks();
        invalidate();
    }

    private void muatFoto(File file) {
        String kunci = file == null ? "" : file.getName();
        if (kunci.equals(kunciFoto) && (file == null || foto != null)) return;
        kunciFoto = kunci;
        foto = null;
        if (file == null) return;

        boolean langsung = GambarKecil.yangSudahAda(file) != null;
        GambarKecil.muat(file, b -> {
            if (!file.getName().equals(kunciFoto)) return;
            foto = b;
            catFoto.setShader(new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            if (langsung) {
                pudar = 1f;
                invalidate();
                return;
            }
            ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
            a.setDuration(200);
            a.addUpdateListener(x -> {
                pudar = (float) x.getAnimatedValue();
                invalidate();
            });
            a.start();
        });
    }

    private float dp(float n) {
        return Gaya.dp(getContext(), n);
    }

    private void potongTeks() {
        float ruang = getWidth() - dp(44) - dp(12) - dp(12) - catHarga.measureText(harga);
        if (ruang <= 0) return;
        judulTampil = TextUtils.ellipsize(judul, catJudul, ruang,
                TextUtils.TruncateAt.END).toString();
        lebarBelum = 0;
        if (!adaBon) {
            catKeterangan.setTypeface(Gaya.tebal(getContext()));
            lebarBelum = catKeterangan.measureText(TEKS_BELUM);
            catKeterangan.setTypeface(Gaya.semi(getContext()));
        }
        String isi = adaBon || keterangan.isEmpty() ? keterangan : "  •  " + keterangan;
        // Di samping "Belum ada bon", jenisnya hanya ditulis kalau muat utuh.
        keteranganTampil = !adaBon && catKeterangan.measureText(isi) > ruang - lebarBelum ? ""
                : TextUtils.ellipsize(isi, catKeterangan, ruang - lebarBelum,
                        TextUtils.TruncateAt.END).toString();
    }

    private static final String TEKS_BELUM = "Belum ada bon";

    private float tinggiTeks() {
        return catJudul.descent() - catJudul.ascent() + dp(1)
                + catKeterangan.descent() - catKeterangan.ascent();
    }

    @Override
    protected void onMeasure(int lebarSpec, int tinggiSpec) {
        setMeasuredDimension(MeasureSpec.getSize(lebarSpec),
                Math.round(Math.max(dp(44), tinggiTeks()) + dp(18)));
    }

    @Override
    protected void onSizeChanged(int w, int h, int lamaW, int lamaH) {
        super.onSizeChanged(w, h, lamaW, lamaH);
        potongTeks();
    }

    @Override
    public void setPressed(boolean pressed) {
        super.setPressed(pressed);
        if (tekanan != null) tekanan.ubah(pressed);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();

        float sorot = Math.max(0, Math.min(1, diedit ? 1f : tekan));
        if (sorot > 0) {
            cat.setColor(Gaya.campurWarna(0x00730D89, diedit ? 0x24730D89 : 0x14730D89, sorot));
            kotak.set(-dp(8), dp(3), w + dp(8), h - dp(3));
            canvas.drawRoundRect(kotak, dp(16), dp(16), cat);
        }

        float s = dp(44);
        float y = (h - s) / 2f;
        kotak.set(0, y, s, y + s);
        if (adaBon) {
            cat.setColor(0xFFD3CDD3);
            canvas.drawRoundRect(kotak, dp(10), dp(10), cat);
            if (foto != null) {
                float skala = s / foto.getWidth();
                matriks.setScale(skala, skala);
                matriks.postTranslate(0, y);
                catFoto.getShader().setLocalMatrix(matriks);
                catFoto.setAlpha(Math.round(255 * pudar));
                canvas.drawRoundRect(kotak, dp(10), dp(10), catFoto);
            }
        } else {
            kotak.inset(dp(1), dp(1));
            canvas.drawRoundRect(kotak, dp(12), dp(12), putus);
            canvas.save();
            canvas.translate((s - dp(20)) / 2f, (h - dp(20)) / 2f);
            kamera.draw(canvas);
            canvas.restore();
        }

        float x = s + dp(12);
        float atas = (h - tinggiTeks()) / 2f;
        float yJudul = atas - catJudul.ascent();
        canvas.drawText(judulTampil, x, yJudul, catJudul);

        float yKet = yJudul + catJudul.descent() + dp(1) - catKeterangan.ascent();
        if (!adaBon) {
            catKeterangan.setTypeface(Gaya.tebal(getContext()));
            catKeterangan.setColor(Gaya.MERAH);
            canvas.drawText(TEKS_BELUM, x, yKet, catKeterangan);
            catKeterangan.setTypeface(Gaya.semi(getContext()));
        }
        catKeterangan.setColor(Gaya.REDUP);
        canvas.drawText(keteranganTampil, x + lebarBelum, yKet, catKeterangan);

        canvas.drawText(harga, w, h / 2f - (catHarga.ascent() + catHarga.descent()) / 2f,
                catHarga);

        if (garisBawah) {
            cat.setColor(Gaya.GARIS);
            canvas.drawRect(0, h - Math.max(1, dp(1)), w, h, cat);
        }
    }

    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }
}
