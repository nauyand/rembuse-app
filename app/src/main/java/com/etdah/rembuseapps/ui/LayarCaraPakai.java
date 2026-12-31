package com.etdah.rembuseapps.ui;

import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.text.Html;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.graphics.drawable.RoundedBitmapDrawable;
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory;

import com.etdah.rembuseapps.R;

/** Layar Cara pakai: daftar enam langkah, lalu tiap langkah dengan gambar contohnya. */
public class LayarCaraPakai {

    private static class Langkah {
        final String judul;
        final int ikon;
        final int gambar;
        final String[] poin;
        final String catatan;

        Langkah(String judul, int ikon, int gambar, String catatan, String... poin) {
            this.judul = judul;
            this.ikon = ikon;
            this.gambar = gambar;
            this.catatan = catatan;
            this.poin = poin;
        }
    }

    private static final Langkah[] LANGKAH = {
            new Langkah("Isi data kegiatan", R.drawable.ic_dompet, R.layout.contoh_langkah_1,
                    "Cukup sekali di awal laporan.",
                    "Tulis nama proyek atau kegiatan.",
                    "Tulis nama penanggung jawabnya.",
                    "Isi uang kas yang Anda terima."),
            new Langkah("Catat setiap belanja", R.drawable.ic_tulis, R.layout.contoh_langkah_2,
                    "Ulangi untuk setiap belanja.",
                    "Pilih jenisnya: Material, Jasa, atau Operasional.",
                    "Tulis barang dan harganya.",
                    "Tekan Tambah Transaksi."),
            new Langkah("Foto bonnya", R.drawable.ic_kamera, R.layout.contoh_langkah_3,
                    "",
                    "Tekan Kamera. Sudah difoto? Tekan Galeri.",
                    "Pastikan seluruh bon masuk dan terbaca.",
                    "Gambar kecil muncul: foto sudah menempel."),
            new Langkah("Cek sisa kas", R.drawable.ic_rekap, R.layout.contoh_langkah_4,
                    "Salah tulis juga diperbaiki dari sini: ketuk barisnya.",
                    "Buka Rekap. Sisa kas dihitung otomatis.",
                    "Ada tulisan Belum ada bon? Ketuk barisnya, lalu tambahkan foto."),
            new Langkah("Simpan ke Excel", R.drawable.ic_simpan, R.layout.contoh_langkah_5,
                    "",
                    "Lihat dulu isi Excel-nya.",
                    "<b>Simpan</b> memperbarui file yang sama.",
                    "<b>Simpan Sebagai</b> membuat file baru. File lama tetap ada."),
            new Langkah("Lanjutkan laporan lama", R.drawable.ic_buka, R.layout.contoh_langkah_6,
                    "",
                    "Di tab File, tekan Buka file lama.",
                    "Tambah belanja baru seperti biasa.",
                    "Tekan Simpan. Data dan foto lama tetap ada."),
    };

    private final View lapisan;
    private final ScrollView awal;
    private final View halamanLangkah;
    private final ScrollView gulirTeks;
    private final MuatGambar gambar;
    private final PanelKaca kartu;
    private final LayoutInflater pembuat;
    private final Runnable tutup;

    /** 0 = daftar langkah, 1-6 = langkah yang sedang tampil. */
    private int kini;

    public LayarCaraPakai(ViewGroup wadah, Runnable tutup) {
        this.tutup = tutup;
        pembuat = LayoutInflater.from(wadah.getContext());
        lapisan = pembuat.inflate(R.layout.layar_cara_pakai, wadah, false);
        lapisan.setVisibility(View.GONE);
        lapisan.setClickable(true);
        wadah.addView(lapisan);

        awal = lapisan.findViewById(R.id.panduanAwal);
        halamanLangkah = lapisan.findViewById(R.id.panduanLangkah);
        gulirTeks = lapisan.findViewById(R.id.gulirLangkah);
        gambar = lapisan.findViewById(R.id.gambarLangkah);
        kartu = lapisan.findViewById(R.id.kartuLangkah);

        PanelKaca daftar = lapisan.findViewById(R.id.daftarLangkah);
        for (int i = 0; i < LANGKAH.length; i++) {
            int nomor = i + 1;
            View baris = pembuat.inflate(R.layout.baris_langkah, daftar, false);
            ((TombolKaca) baris.findViewById(R.id.ikonLangkah)).setIkon(LANGKAH[i].ikon);
            ((TextView) baris.findViewById(R.id.namaLangkah)).setText(LANGKAH[i].judul);
            baris.setOnClickListener(v -> keLangkah(nomor));
            daftar.addView(baris);

            if (nomor < LANGKAH.length) {
                View garis = new View(wadah.getContext());
                garis.setBackgroundColor(Gaya.GARIS);
                daftar.addView(garis, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        Math.max(1, Math.round(Gaya.dp(wadah.getContext(), 1)))));
            }
        }

        lapisan.findViewById(R.id.btnPanduanTutup).setOnClickListener(v -> tutup.run());
        lapisan.findViewById(R.id.btnLangkahTutup).setOnClickListener(v -> tutup.run());
        lapisan.findViewById(R.id.btnPanduanMulai).setOnClickListener(v -> keLangkah(1));
        lapisan.findViewById(R.id.btnLangkahKembali).setOnClickListener(v -> mundur());
        lapisan.findViewById(R.id.btnLangkahLanjut).setOnClickListener(v -> {
            if (kini < LANGKAH.length) {
                keLangkah(kini + 1);
            } else {
                tutup.run();
            }
        });
    }

    public boolean terbuka() {
        return lapisan.getVisibility() == View.VISIBLE;
    }

    public int langkah() {
        return kini;
    }

    public void aturJarak(int atas, int bawah) {
        for (int id : new int[]{R.id.isiPanduanAwal, R.id.panduanLangkah}) {
            View isi = lapisan.findViewById(id);
            isi.setPadding(isi.getPaddingLeft(), atas, isi.getPaddingRight(), bawah);
        }
    }

    public void buka(int langkah) {
        kini = 0;
        awal.setVisibility(View.VISIBLE);
        awal.scrollTo(0, 0);
        halamanLangkah.setVisibility(View.GONE);
        Gerak.bukaLapisan(lapisan);
        Gerak.masukBertahap(lapisan.findViewById(R.id.isiPanduanAwal));
        if (langkah > 0) keLangkah(langkah);
    }

    public void tutup() {
        Gerak.tutupLapisan(lapisan, () -> {
            lapisan.setVisibility(View.GONE);
            gambar.removeAllViews();
        });
    }

    /** Tombol kembali HP: mundur satu langkah, atau menutup dari halaman awal. */
    public void mundur() {
        if (kini == 0) {
            tutup.run();
        } else if (kini == 1) {
            kini = 0;
            Gerak.gantiHalaman(halamanLangkah, awal, -1);
        } else {
            keLangkah(kini - 1);
        }
    }

    private void keLangkah(int nomor) {
        int lama = kini;
        kini = nomor;

        gulirTeks.scrollTo(0, 0);
        if (lama == 0) {
            isiGambar(nomor, 0);
            isiTeks(nomor);
            Gerak.gantiHalaman(awal, halamanLangkah, 1);
            return;
        }

        int arah = nomor > lama ? 1 : -1;
        isiGambar(nomor, arah);
        Gerak.tataUlang((ViewGroup) kartu.getParent(), () -> isiTeks(nomor));
    }

    private void isiTeks(int nomor) {
        Langkah l = LANGKAH[nomor - 1];
        ((TextView) lapisan.findViewById(R.id.txtLangkah))
                .setText("Langkah " + nomor + " dari " + LANGKAH.length);
        ((JejakLangkah) lapisan.findViewById(R.id.jejakLangkah)).setLangkah(nomor);
        ((TextView) lapisan.findViewById(R.id.judulLangkah)).setText(l.judul);

        LinearLayout poin = lapisan.findViewById(R.id.poinLangkah);
        poin.removeAllViews();
        for (int i = 0; i < l.poin.length; i++) {
            View baris = pembuat.inflate(R.layout.poin_langkah, poin, false);
            ((TextView) baris.findViewById(R.id.nomorPoin)).setText(String.valueOf(i + 1));
            ((TextView) baris.findViewById(R.id.teksPoin))
                    .setText(HurufSpan.tebalkan(baris.getContext(),
                            Html.fromHtml(l.poin[i], Html.FROM_HTML_MODE_COMPACT)));
            poin.addView(baris);
        }

        TextView catatan = lapisan.findViewById(R.id.catatanLangkah);
        catatan.setText(l.catatan);
        catatan.setVisibility(l.catatan.isEmpty() ? View.GONE : View.VISIBLE);

        ((TextView) lapisan.findViewById(R.id.btnLangkahLanjut))
                .setText(nomor == LANGKAH.length ? "Mulai pakai" : "Lanjut");

        Gerak.masukBertahap(poin);
        Gerak.muncul(lapisan.findViewById(R.id.judulLangkah));
        if (!l.catatan.isEmpty()) Gerak.muncul(catatan);
    }

    private void isiGambar(int nomor, int arah) {
        float jauh = Gaya.dp(gambar.getContext(), 120) * arah;

        // Yang masih bergerak keluar dari langkah sebelumnya langsung dilepas.
        while (gambar.getChildCount() > 1) gambar.removeViewAt(0);
        View lama = gambar.getChildAt(0);
        if (lama != null) {
            if (arah == 0) {
                gambar.removeView(lama);
            } else {
                lama.animate().cancel();
                lama.animate().translationX(-jauh).alpha(0f).setStartDelay(0)
                        .setDuration(170).setInterpolator(Gaya.KELUAR)
                        .withEndAction(() -> gambar.removeView(lama)).start();
            }
        }

        ViewGroup baru = (ViewGroup) pembuat.inflate(
                LANGKAH[nomor - 1].gambar, gambar, false);
        isiContoh(baru);
        gambar.addView(baru);
        baru.setAlpha(0f);
        baru.setTranslationX(jauh);
        baru.animate().translationX(0).alpha(1f)
                .setStartDelay(arah == 0 ? 60 : 90).setDuration(380)
                .setInterpolator(Gaya.MASUK).start();

        // Nomor penunjuk muncul satu per satu, sesuai urutan langkahnya.
        long tunda = 380;
        for (int i = 0; i < baru.getChildCount(); i++) {
            View v = baru.getChildAt(i);
            if ("tanda".equals(v.getTag())) {
                Gerak.meletup(v, tunda);
                tunda += 160;
            }
        }
    }

    private void isiContoh(View contoh) {
        bulatkanFoto(contoh);

        BarisTransaksiView satu = contoh.findViewById(R.id.contohBaris1);
        if (satu == null) return;

        satu.isi("Pasir urug 1 pikap", "Material, Utama", "450.000", true, null,
                false, true, "");
        satu.pasangContohFoto(jadiBitmap(R.drawable.contoh_bon));
        BarisTransaksiView dua = contoh.findViewById(R.id.contohBaris2);
        dua.isi("Bensin survei", "Operasional", "150.000", false, null,
                false, false, "");

        // Batang terisi dari kiri.
        View batang = contoh.findViewById(R.id.contohBatang);
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        batang.setPivotX(0);
        ViewGroup isi = (ViewGroup) batang;
        for (int i = 0; i < isi.getChildCount(); i++) {
            View bagian = isi.getChildAt(i);
            bagian.setPivotX(0);
            bagian.setScaleX(0f);
            bagian.animate().scaleX(1f).setStartDelay(360 + 140L * i)
                    .setDuration(320).setInterpolator(Gaya.HALUS).start();
        }
    }

    /** Foto contoh bertanda "bulat:N" diberi sudut membulat N dp. */
    private void bulatkanFoto(View v) {
        if (v instanceof ViewGroup) {
            ViewGroup grup = (ViewGroup) v;
            for (int i = 0; i < grup.getChildCount(); i++) bulatkanFoto(grup.getChildAt(i));
        }
        if (!(v instanceof ImageView) || !(v.getTag() instanceof String)) return;

        String[] tanda = ((String) v.getTag()).split(":");
        if (!tanda[0].equals("bulat")) return;
        ImageView foto = (ImageView) v;
        RoundedBitmapDrawable bulat = RoundedBitmapDrawableFactory.create(
                v.getResources(), jadiBitmap(foto.getDrawable(), foto.getLayoutParams().width));
        bulat.setCornerRadius(Gaya.dp(v.getContext(), Integer.parseInt(tanda[1])));
        bulat.setAntiAlias(true);
        foto.setImageDrawable(bulat);
    }

    private Bitmap jadiBitmap(int id) {
        return jadiBitmap(AppCompatResources.getDrawable(lapisan.getContext(), id),
                Math.round(Gaya.dp(lapisan.getContext(), 60)));
    }

    private static Bitmap jadiBitmap(Drawable d, int s) {
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, s, s);
        d.draw(new Canvas(b));
        return b;
    }
}
