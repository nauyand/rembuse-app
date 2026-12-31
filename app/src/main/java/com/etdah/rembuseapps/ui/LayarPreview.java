package com.etdah.rembuseapps.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.etdah.rembuseapps.Pratinjau;
import com.etdah.rembuseapps.R;

/** Layar Preview: isi Excel per sheet sebelum disimpan. */
public class LayarPreview {

    public interface Aksi {
        void simpan();

        void bukaDiExcel();
    }

    private final View lapisan;
    private final PilihanGeser tab;
    private final WadahLembar kertas;
    private final View tunggu;
    private final TextView namaFile;
    private Pratinjau data;

    public LayarPreview(ViewGroup wadah, Runnable tutup, Aksi aksi) {
        lapisan = LayoutInflater.from(wadah.getContext())
                .inflate(R.layout.layar_preview, wadah, false);
        lapisan.setVisibility(View.GONE);
        // Sentuhan tidak boleh tembus ke halaman di belakangnya.
        lapisan.setClickable(true);
        wadah.addView(lapisan);

        tab = lapisan.findViewById(R.id.tabSheet);
        kertas = lapisan.findViewById(R.id.kertas);
        tunggu = lapisan.findViewById(R.id.previewTunggu);
        namaFile = lapisan.findViewById(R.id.previewNamaFile);

        lapisan.findViewById(R.id.btnPreviewTutup).setOnClickListener(v -> tutup.run());
        lapisan.findViewById(R.id.btnPerkecil).setOnClickListener(v -> kertas.zoom(1 / 1.35f));
        lapisan.findViewById(R.id.btnPerbesar).setOnClickListener(v -> kertas.zoom(1.35f));
        lapisan.findViewById(R.id.btnPreviewSimpan).setOnClickListener(v -> aksi.simpan());
        lapisan.findViewById(R.id.btnBukaExcel).setOnClickListener(v -> aksi.bukaDiExcel());
        tab.setSaatPilih(this::pilihSheet);
    }

    public boolean terbuka() {
        return lapisan.getVisibility() == View.VISIBLE;
    }

    public void aturJarak(int atas, int bawah) {
        View isi = lapisan.findViewById(R.id.isiPreview);
        isi.setPadding(isi.getPaddingLeft(), atas, isi.getPaddingRight(), bawah);
    }

    public void buka(String nama) {
        data = null;
        namaFile.setText(nama);
        kertas.lembar().setVisibility(View.INVISIBLE);
        tunggu.setVisibility(View.VISIBLE);
        tab.pilih(0);
        Gerak.bukaLapisan(lapisan);
    }

    public void setNama(String nama) {
        namaFile.setText(nama);
    }

    public void setSibuk(boolean sibuk) {
        TombolKaca simpan = lapisan.findViewById(R.id.btnPreviewSimpan);
        simpan.setSibuk(sibuk);
        simpan.setClickable(!sibuk);
        lapisan.findViewById(R.id.btnBukaExcel).setEnabled(!sibuk);
    }

    public void tampilkan(Pratinjau p) {
        data = p;
        tunggu.setVisibility(View.GONE);
        kertas.lembar().setVisibility(View.VISIBLE);
        kertas.tampilkan(p, tab.aktif());
        Gerak.muncul(kertas);
    }

    private void pilihSheet(int index) {
        int lama = tab.aktif();
        if (index == lama) return;
        tab.pilih(index);
        if (data == null) return;

        float jauh = Gaya.dp(kertas.getContext(), 36) * (index > lama ? 1 : -1);
        kertas.animate().cancel();
        kertas.animate().alpha(0f).translationX(-jauh).setStartDelay(0)
                .setDuration(110).setInterpolator(Gaya.KELUAR)
                .withEndAction(() -> {
                    kertas.tampilkan(data, index);
                    kertas.setTranslationX(jauh);
                    kertas.animate().alpha(1f).translationX(0)
                            .setDuration(260).setInterpolator(Gaya.MASUK)
                            .withEndAction(null).start();
                }).start();
    }

    public void tutup() {
        Gerak.tutupLapisan(lapisan, () -> {
            lapisan.setVisibility(View.GONE);
            // Lepaskan foto berukuran besar dari memori.
            data = null;
            kertas.kosongkan();
        });
    }
}
