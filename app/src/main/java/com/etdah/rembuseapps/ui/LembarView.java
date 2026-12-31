package com.etdah.rembuseapps.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import androidx.appcompat.content.res.AppCompatResources;

import com.etdah.rembuseapps.Pratinjau;
import com.etdah.rembuseapps.R;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Menggambar satu sheet Excel.
 *
 * Isinya digambar sekali; geser dan perbesar dikerjakan {@link WadahLembar}
 * dengan memindahkan hasil gambar ini, jadi tetap lancar walau barisnya banyak.
 */
public class LembarView extends View {

    public static final int RESUME = 0;
    public static final int RINCIAN = 1;
    public static final int LAMPIRAN = 2;

    private static final int KIRI = 0;
    private static final int TENGAH = 1;
    private static final int KANAN = 2;

    private static final ExecutorService PEKERJA = Executors.newSingleThreadExecutor();

    /** Potongan gambar yang letaknya sudah dihitung (satuan piksel). */
    private interface Potongan {
        void gambar(Canvas c);
    }

    private final List<Potongan> isi = new ArrayList<>();
    private final StringBuilder bacaan = new StringBuilder();
    private final Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint huruf = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gambar = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF kotak = new RectF();
    private final Typeface semi, tebal, ekstra;
    private final float dp;

    private float lebar, tinggi;

    /** Naik setiap isi diganti, supaya foto dari isi lama tidak ikut tampil. */
    private int versi;

    public LembarView(Context context) {
        super(context);
        dp = getResources().getDisplayMetrics().density;
        semi = Gaya.semi(context);
        tebal = Gaya.tebal(context);
        ekstra = Gaya.ekstra(context);
        huruf.setFontFeatureSettings("tnum");
    }

    /** @param ruang lebar yang tersedia, supaya sheet sempit tetap memenuhi layar */
    void tampilkan(Pratinjau p, int sheet, float ruang) {
        versi++;
        isi.clear();
        bacaan.setLength(0);
        lebar = ruang;
        tinggi = 0;

        if (sheet == RESUME) {
            susunResume(p, ruang);
        } else if (sheet == RINCIAN) {
            susunRincian(p);
        } else {
            susunLampiran(p, ruang);
        }

        setContentDescription(bacaan);
        requestLayout();
        invalidate();
    }

    float lebarIsi() {
        return lebar;
    }

    void kosongkan() {
        versi++;
        isi.clear();
        invalidate();
    }

    @Override
    protected void onMeasure(int lebarSpec, int tinggiSpec) {
        setMeasuredDimension(Math.round(lebar), Math.round(tinggi));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        for (Potongan p : isi) p.gambar(canvas);
    }

    // =====================================================================
    // Susunan tiap sheet
    // =====================================================================

    private float kepala(String judul, float y) {
        Drawable logo = AppCompatResources.getDrawable(getContext(), R.drawable.logo_axius_lengkap);
        float atas = y;
        isi.add(c -> {
            c.save();
            c.translate(14 * dp, atas);
            logo.setBounds(0, 0, Math.round(70 * dp), Math.round(50 * dp));
            logo.draw(c);
            c.restore();
        });

        String[] baris = judul.split("\n");
        float yTeks = atas + (50 * dp - baris.length * 19 * dp) / 2f;
        for (String b : baris) {
            teks(b, 98 * dp, yTeks, 19 * dp, 14, ekstra, Gaya.TINTA, KIRI);
            lebar = Math.max(lebar, 98 * dp + ukur(b, 14, ekstra) + 14 * dp);
            yTeks += 19 * dp;
        }
        bacaan.append(judul.replace('\n', ' ')).append(". ");
        return atas + 66 * dp;
    }

    private void susunResume(Pratinjau p, float ruang) {
        float tepi = 14 * dp;
        float y = kepala(p.judulResume, 16 * dp);
        lebar = Math.max(ruang, lebar);

        float kolomIsi = tepi + (lebar - 2 * tepi) * 0.42f;
        for (String[] b : p.info) {
            teks(b[0], tepi, y, 26 * dp, 13, semi, Gaya.TINTA, KIRI);
            teks(b[1], kolomIsi, y, 26 * dp, 13, semi, Gaya.TINTA, KIRI);
            lebar = Math.max(lebar, kolomIsi + ukur(b[1], 13, semi) + tepi);
            bacaan.append(b[0]).append(' ').append(b[1]).append(". ");
            y += 26 * dp;
        }
        y += 12 * dp;

        float h = 35 * dp;
        float[] k = {tepi, tepi + 40 * dp, 0, lebar - tepi};
        k[2] = k[1] + (k[3] - k[1]) * 0.56f;

        baris(k, y, h, p.kepalaItem, new int[]{TENGAH, KIRI, KANAN}, 0xFF8EA9DB, Gaya.TINTA, ekstra);
        y += h;
        for (String[] b : p.item) {
            baris(k, y, h, b, new int[]{TENGAH, KIRI, KANAN}, 0, Gaya.TINTA, semi);
            bacaan.append(b[1]).append(' ').append(b[2]).append(". ");
            y += h;
        }
        baris(k, y, h, new String[]{"", "Total", p.total}, new int[]{KIRI, KIRI, KANAN},
                0xFFFFE699, Gaya.TINTA, ekstra);
        y += h;
        baris(k, y, h, new String[]{"", "Kas", p.kas}, new int[]{KIRI, KIRI, KANAN},
                0xFF92D050, Gaya.TINTA, ekstra);
        y += h;
        baris(k, y, h, new String[]{"", "Saldo", p.saldo}, new int[]{KIRI, KIRI, KANAN},
                0xFF92D050, Gaya.TINTA, ekstra);
        bacaan.append("Total ").append(p.total).append(". Kas ").append(p.kas)
                .append(". Saldo ").append(p.saldo).append('.');
        tinggi = y + h + 20 * dp;
    }

    private void susunRincian(Pratinjau p) {
        float tepi = 14 * dp;
        int[] rata = {KIRI, KIRI, KANAN, KIRI, KIRI, KIRI};

        // Lebar kolom mengikuti isi terpanjang di ketiga kelompok.
        float[] k = new float[7];
        float[] lebarKolom = new float[6];
        for (Pratinjau.Bagian b : p.bagian) {
            for (int i = 0; i < 6; i++) {
                lebarKolom[i] = Math.max(lebarKolom[i], ukur(b.kepala[i], 13, ekstra));
                for (String[] baris : b.baris) {
                    lebarKolom[i] = Math.max(lebarKolom[i], ukur(baris[i], 13, semi));
                }
            }
            lebarKolom[2] = Math.max(lebarKolom[2], ukur(b.total, 13, ekstra));
        }
        k[0] = tepi;
        for (int i = 0; i < 6; i++) k[i + 1] = k[i] + lebarKolom[i] + 20 * dp;
        lebar = Math.max(lebar, k[6] + tepi);

        float y = kepala(p.judulRincian, 16 * dp);
        float h = 35 * dp;
        for (Pratinjau.Bagian b : p.bagian) {
            teks(b.nama, tepi, y, 28 * dp, 15, ekstra, Gaya.TINTA, KIRI);
            y += 30 * dp;
            baris(k, y, h, b.kepala, rata, 0xFF808080, 0xFFFFFFFF, ekstra);
            y += h;
            bacaan.append(b.nama).append(", ").append(b.baris.size()).append(" baris. ");
            for (String[] baris : b.baris) {
                baris(k, y, h, baris, rata, 0, Gaya.TINTA, semi);
                bacaan.append(baris[4]).append(' ').append(baris[2]).append(". ");
                y += h;
            }
            baris(k, y, h, new String[]{"", "Total", b.total, "", "", ""}, rata,
                    0xFFFFFF00, Gaya.TINTA, ekstra);
            y += h + 18 * dp;
        }
        teks("Baris kosong di Excel tidak ditampilkan di sini.", tepi, y - 6 * dp, 22 * dp,
                12, semi, Gaya.REDUP, KIRI);
        tinggi = y + 26 * dp;
    }

    private void susunLampiran(Pratinjau p, float ruang) {
        float tepi = 14 * dp;
        float lebarFoto = ruang - 2 * tepi;
        float y = 12 * dp;

        if (p.foto.isEmpty()) {
            teks("Belum ada foto bon di laporan ini.", ruang / 2f, y + 60 * dp, 24 * dp,
                    15, tebal, Gaya.REDUP, TENGAH);
            bacaan.append("Belum ada foto bon di laporan ini.");
            tinggi = 220 * dp;
            return;
        }

        int ini = versi;
        int ukuran = p.foto.size() > 24 ? 360 : 640;
        for (Pratinjau.Foto f : p.foto) {
            float w = lebarFoto;
            float h = f.lebar > 0 && f.tinggi > 0 ? w * f.tinggi / f.lebar : w;
            if (h > w * 1.5f) {
                h = w * 1.5f;
                w = f.tinggi > 0 ? h * f.lebar / f.tinggi : w;
            }

            for (String baris : lipat(f.keterangan, lebarFoto)) {
                teks(baris, tepi, y, 20 * dp, 14, tebal, Gaya.TINTA, KIRI);
                y += 20 * dp;
            }
            y += 6 * dp;

            Bitmap[] foto = new Bitmap[1];
            float yFoto = y;
            float wFoto = w;
            float hFoto = h;
            isi.add(c -> {
                kotak.set(tepi, yFoto, tepi + wFoto, yFoto + hFoto);
                if (foto[0] == null) {
                    cat.setColor(0xFFE9E2ED);
                    c.drawRect(kotak, cat);
                } else {
                    c.drawBitmap(foto[0], null, kotak, gambar);
                }
            });
            bacaan.append(f.keterangan).append(". ");
            muat(f, ukuran, ini, foto);
            y += h + 22 * dp;
        }
        tinggi = y;
    }

    private void muat(Pratinjau.Foto f, int ukuran, int ini, Bitmap[] tujuan) {
        PEKERJA.execute(() -> {
            if (ini != versi) return;
            try {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inPreferredConfig = Bitmap.Config.RGB_565;
                o.inSampleSize = 1;
                while (Math.max(f.lebar, f.tinggi) / (o.inSampleSize * 2) >= ukuran) {
                    o.inSampleSize *= 2;
                }
                Bitmap b = BitmapFactory.decodeFile(f.file.getPath(), o);
                new Handler(Looper.getMainLooper()).post(() -> {
                    if (ini != versi) return;
                    tujuan[0] = b;
                    invalidate();
                });
            } catch (Throwable ignored) {
                // Kotak abu-abu tetap tampil di tempat foto.
            }
        });
    }

    // =====================================================================
    // Alat gambar
    // =====================================================================

    private float ukur(String teks, float ukuran, Typeface jenis) {
        huruf.setTypeface(jenis);
        huruf.setTextSize(ukuran * dp);
        return huruf.measureText(teks);
    }

    private List<String> lipat(String teks, float ruang) {
        List<String> hasil = new ArrayList<>();
        StringBuilder baris = new StringBuilder();
        for (String kata : teks.split(" ")) {
            String coba = baris.length() == 0 ? kata : baris + " " + kata;
            if (baris.length() > 0 && ukur(coba, 14, tebal) > ruang) {
                hasil.add(baris.toString());
                baris.setLength(0);
                baris.append(kata);
            } else {
                baris.setLength(0);
                baris.append(coba);
            }
        }
        if (baris.length() > 0) hasil.add(baris.toString());
        return hasil;
    }

    private void teks(String teks, float x, float y, float tinggiBaris, float ukuran,
                      Typeface jenis, int warna, int rata) {
        if (teks.isEmpty()) return;
        isi.add(c -> {
            huruf.setTypeface(jenis);
            huruf.setTextSize(ukuran * dp);
            huruf.setColor(warna);
            huruf.setTextAlign(rata == KANAN ? Paint.Align.RIGHT
                    : rata == TENGAH ? Paint.Align.CENTER : Paint.Align.LEFT);
            c.drawText(teks, x,
                    y + tinggiBaris / 2f - (huruf.ascent() + huruf.descent()) / 2f, huruf);
        });
    }

    /** Satu baris tabel bergaris. {@code k} berisi tepi kiri tiap kolom dan tepi kanan. */
    private void baris(float[] k, float y, float h, String[] nilai, int[] rata,
                       int latar, int warna, Typeface jenis) {
        float[] kolom = k.clone();
        isi.add(c -> {
            if (latar != 0) {
                cat.setStyle(Paint.Style.FILL);
                cat.setColor(latar);
                c.drawRect(kolom[0], y, kolom[kolom.length - 1], y + h, cat);
            }
            cat.setStyle(Paint.Style.STROKE);
            cat.setStrokeWidth(dp);
            cat.setColor(0xFFB9B2C2);
            c.drawRect(kolom[0], y, kolom[kolom.length - 1], y + h, cat);
            for (int i = 1; i < kolom.length - 1; i++) {
                c.drawLine(kolom[i], y, kolom[i], y + h, cat);
            }
            cat.setStyle(Paint.Style.FILL);
        });
        for (int i = 0; i < nilai.length; i++) {
            float x = rata[i] == KANAN ? kolom[i + 1] - 10 * dp
                    : rata[i] == TENGAH ? (kolom[i] + kolom[i + 1]) / 2f : kolom[i] + 10 * dp;
            teks(nilai[i], x, y, h, 13, jenis, warna, rata[i]);
        }
    }
}
