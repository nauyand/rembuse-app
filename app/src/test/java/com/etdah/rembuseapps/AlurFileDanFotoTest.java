package com.etdah.rembuseapps;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.ProviderInfo;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowDialog;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

/** Alur lengkap lewat tombol di layar: foto bon, buka file, Simpan, Simpan Sebagai. */
@RunWith(RobolectricTestRunner.class)
public class AlurFileDanFotoTest {

    private PenyimpananPalsu media;    // Documents/Rembuse
    private PenyimpananPalsu dokumen;  // galeri & pemilih file
    private ActivityController<MainActivity> kendali;

    @Before
    public void siapkan() {
        media = pasang("media");
        dokumen = pasang("dokumen");
        kendali = Robolectric.buildActivity(MainActivity.class).setup();
        teks(R.id.editProject, "Proyek A");
        teks(R.id.editPIC, "Budi");
        teks(R.id.editReimburseDate, "31/12/2026");
    }

    @After
    public void tutup() throws Exception {
        tungguSelesai();
        kendali.pause().stop().destroy();
    }

    // =====================================================================
    // Foto
    // =====================================================================

    @Test
    public void fotoTetapMasukWalauTambahDitekanSebelumFotoSelesaiDiproses() throws Exception {
        PenyimpananPalsu.Berkas foto = foto();
        foto.tunggu = new CountDownLatch(1);

        pilihDariGaleri(foto);
        isiForm("Semen", "50000");
        klik(R.id.btnTambahTransaksi);

        isiForm("Pasir", "20000");
        foto.tunggu.countDown();
        tungguSelesai();
        klik(R.id.btnTambahTransaksi);

        assertTrue(daftar(), daftar().contains("Semen\nRp50.000   •   bon: 1 foto"));
        assertTrue(daftar(), daftar().contains("Pasir\nRp20.000   •   tanpa bon"));
    }

    @Test
    public void duaJepretanKameraBeruntunMasukSemua() throws Exception {
        PenyimpananPalsu.Berkas penahan = foto();
        penahan.tunggu = new CountDownLatch(1);
        pilihDariGaleri(penahan);   // membuat antrean pemrosesan masih sibuk

        jepret();
        jepret();
        penahan.tunggu.countDown();
        tungguSelesai();

        assertEquals("Foto bon terlampir: 3 foto", isi(R.id.txtFotoForm));
    }

    @Test
    public void fotoTidakHilangSaatLayarDiputarKetikaDiproses() throws Exception {
        PenyimpananPalsu.Berkas foto = foto();
        foto.tunggu = new CountDownLatch(1);

        pilihDariGaleri(foto);
        assertTrue(isi(R.id.txtFotoForm).contains("sedang diproses"));
        kendali.recreate();
        foto.tunggu.countDown();
        tungguSelesai();

        assertEquals("Foto bon terlampir: 1 foto", isi(R.id.txtFotoForm));
    }

    @Test
    public void fotoYangGagalDiberitahukanBesertaTransaksinya() throws Exception {
        PenyimpananPalsu.Berkas rusak = dokumen.taruh("rusak.jpg");
        Files.write(rusak.isi.toPath(), "bukan gambar".getBytes());
        rusak.tunggu = new CountDownLatch(1);

        pilihDariGaleri(rusak);
        isiForm("Semen", "50000");
        klik(R.id.btnTambahTransaksi);
        rusak.tunggu.countDown();
        tungguSelesai();

        assertTrue(pesanDialog(), pesanDialog().contains("Material - Semen"));
        assertTrue(daftar().contains("tanpa bon"));
    }

    @Test
    public void formDanFotoYangSedangDieditBertahanSaatAplikasiDitutup() throws Exception {
        tambah("Semen", "50000", foto());
        ketukTransaksi(0, 0);
        teks(R.id.editUraian, "Semen putih");

        // Ditutup dari recent apps: tidak ada savedInstanceState.
        kendali.pause().stop().destroy();
        kendali = Robolectric.buildActivity(MainActivity.class).setup();

        assertEquals("Semen putih", isi(R.id.editUraian));
        klik(R.id.btnTambahTransaksi);
        assertTrue(daftar(), daftar().startsWith("1 transaksi"));
        assertTrue(daftar(), daftar().contains("Semen putih\nRp50.000   •   bon: 1 foto"));
    }

    // =====================================================================
    // Simpan & Simpan Sebagai
    // =====================================================================

    @Test
    public void simpanBerulangKaliTetapSatuFile() throws Exception {
        tambah("Semen", "50000", foto());
        simpanPertama();
        assertEquals(1, media.daftar.size());

        tambah("Pasir", "20000", foto());
        assertTrue(isi(R.id.txtFileAktif).contains("belum disimpan"));
        klik(R.id.btnSimpan);
        tungguSelesai();

        assertEquals(1, media.daftar.size());
        assertTrue(isi(R.id.txtFileAktif).contains("sudah tersimpan"));
        periksaIsi(satuSatunya(), "Semen", "Pasir");
        assertEquals(1, new RiwayatEkspor(kendali.get().getFilesDir()).muat().size());
    }

    @Test
    public void bukaFileLamaTambahDataLaluSimpanKeFileYangSama() throws Exception {
        tambah("Semen", "50000", foto());
        simpanPertama();
        PenyimpananPalsu.Berkas lama = dokumen.taruh("Rembuse Lama.xlsx");
        Files.copy(satuSatunya().toPath(), lama.isi.toPath(),
                StandardCopyOption.REPLACE_EXISTING);

        mulaiBaru();
        buka(lama);
        assertTrue(isi(R.id.txtFileAktif), isi(R.id.txtFileAktif).contains("Rembuse Lama.xlsx"));
        assertTrue(daftar(), daftar().contains("bon: 1 foto"));

        tambah("Pasir", "20000", foto());
        klik(R.id.btnSimpan);
        tungguSelesai();

        assertEquals("tidak ada file baru", 1, media.daftar.size());
        periksaIsi(lama.isi, "Semen", "Pasir");

        // Dibuka lagi: semuanya masih ada.
        mulaiBaru();
        buka(lama);
        assertTrue(daftar(), daftar().contains("Semen\nRp50.000   •   bon: 1 foto"));
        assertTrue(daftar(), daftar().contains("Pasir\nRp20.000   •   bon: 1 foto"));
    }

    @Test
    public void simpanSebagaiMembuatFileBaruDanFileLamaTidakBerubah() throws Exception {
        tambah("Semen", "50000", null);
        simpanPertama();
        File pertama = satuSatunya();
        byte[] sebelum = Files.readAllBytes(pertama.toPath());

        tambah("Pasir", "20000", null);
        klik(R.id.btnSimpanSebagai);
        namaFile("Revisi 2");
        tungguSelesai();
        tutupDialog();

        assertEquals(2, media.daftar.size());
        assertArrayEquals(sebelum, Files.readAllBytes(pertama.toPath()));
        assertTrue(isi(R.id.txtFileAktif).contains("Revisi 2.xlsx"));

        // Simpan berikutnya masuk ke file baru, bukan yang lama.
        tambah("Batu", "30000", null);
        klik(R.id.btnSimpan);
        tungguSelesai();
        assertEquals(2, media.daftar.size());
        assertArrayEquals(sebelum, Files.readAllBytes(pertama.toPath()));
    }

    @Test
    public void namaYangSudahDipakaiDitanyakanDulu() throws Exception {
        tambah("Semen", "50000", null);
        klik(R.id.btnSimpan);
        namaFile("Laporan");
        tungguSelesai();
        tutupDialog();
        mulaiBaru();
        teks(R.id.editProject, "Proyek B");
        teks(R.id.editPIC, "Budi");
        teks(R.id.editReimburseDate, "31/12/2026");
        tambah("Pasir", "20000", null);

        klik(R.id.btnSimpan);
        namaFile("Laporan");
        assertTrue(pesanDialog(), pesanDialog().contains("sudah ada"));
        assertEquals(1, media.daftar.size());

        tombol(AlertDialog.BUTTON_NEUTRAL);  // Timpa
        tungguSelesai();
        assertEquals(1, media.daftar.size());
        periksaIsi(satuSatunya(), "Pasir");
    }

    @Test
    public void fileYangDiubahDiExcelTidakDitimpaDiamDiam() throws Exception {
        tambah("Semen", "50000", null);
        simpanPertama();
        ubahDiExcel(satuSatunya(), w -> w.getSheet("Rincian").getRow(8).getCell(4)
                .setCellValue("Diubah di Excel"));

        tambah("Pasir", "20000", null);
        klik(R.id.btnSimpan);
        tungguSelesai();

        assertTrue(pesanDialog(), pesanDialog().contains("diubah di luar aplikasi"));
        periksaIsi(satuSatunya(), "Diubah di Excel");
    }

    @Test
    public void fileHanyaBacaDitawariSimpanSebagai() throws Exception {
        tambah("Semen", "50000", null);
        simpanPertama();
        PenyimpananPalsu.Berkas kiriman = dokumen.taruh("Dari WA.xlsx");
        Files.copy(satuSatunya().toPath(), kiriman.isi.toPath(),
                StandardCopyOption.REPLACE_EXISTING);
        kiriman.hanyaBaca = true;
        mulaiBaru();
        buka(kiriman);
        tambah("Pasir", "20000", null);

        klik(R.id.btnSimpan);
        tungguSelesai();
        assertTrue(pesanDialog(), pesanDialog().contains("hanya boleh dibaca"));

        tombol(AlertDialog.BUTTON_POSITIVE);  // Simpan Sebagai
        namaFile("Salinan");
        tungguSelesai();
        tutupDialog();
        periksaIsi(kiriman.isi, "Semen");
        assertEquals(2, media.daftar.size());
    }

    @Test
    public void isiLamaDikembalikanJikaPenulisanGagal() throws Exception {
        tambah("Semen", "50000", foto());
        simpanPertama();
        media.daftar.values().iterator().next().gagalTulis = 1;

        tambah("Pasir", "20000", null);
        klik(R.id.btnSimpan);
        tungguSelesai();

        assertTrue(pesanDialog(), pesanDialog().contains("Data di aplikasi masih lengkap"));
        periksaIsi(satuSatunya(), "Semen");
        assertTrue(isi(R.id.txtFileAktif).contains("belum disimpan"));
    }

    @Test
    public void isianYangBelumDitambahkanDitanyakanSaatSimpan() throws Exception {
        tambah("Semen", "50000", null);
        simpanPertama();

        pilihDariGaleri(foto());
        tungguSelesai();
        isiForm("Pasir", "20000");
        klik(R.id.btnSimpan);
        assertTrue(pesanDialog(), pesanDialog().contains("1 foto bon"));

        tombol(AlertDialog.BUTTON_POSITIVE);  // Tambahkan
        tungguSelesai();
        periksaIsi(satuSatunya(), "Semen", "Pasir");
        assertEquals(1, jumlahFotoLampiran(satuSatunya()));
    }

    // =====================================================================
    // Buka file
    // =====================================================================

    @Test
    public void hasilBukaFileTidakHilangSaatLayarDiputar() throws Exception {
        tambah("Semen", "50000", foto());
        simpanPertama();
        PenyimpananPalsu.Berkas lama = dokumen.taruh("Lama.xlsx");
        Files.copy(satuSatunya().toPath(), lama.isi.toPath(),
                StandardCopyOption.REPLACE_EXISTING);
        lama.tunggu = new CountDownLatch(1);
        mulaiBaru();

        mintaBuka(lama);
        kendali.recreate();
        lama.tunggu.countDown();
        tungguSelesai();

        assertEquals("Proyek A", isi(R.id.editProject));
        assertTrue(daftar(), daftar().contains("Semen\nRp50.000   •   bon: 1 foto"));
        assertTrue(isi(R.id.txtFileAktif).contains("Lama.xlsx"));
    }

    @Test
    public void barisYangDihapusDiExcelTidakMenggeserFoto() throws Exception {
        tambah("Semen", "50000", foto());
        tambah("Pasir", "20000", foto());
        tambah("Batu", "30000", null);
        simpanPertama();
        PenyimpananPalsu.Berkas lama = dokumen.taruh("Lama.xlsx");
        Files.copy(satuSatunya().toPath(), lama.isi.toPath(),
                StandardCopyOption.REPLACE_EXISTING);
        ubahDiExcel(lama.isi, w -> {
            Row baris = w.getSheet("Rincian").getRow(8);
            for (int c = 0; c < 6; c++) baris.getCell(c).setBlank();
        });

        mulaiBaru();
        buka(lama);

        assertTrue(daftar(), daftar().contains("Pasir\nRp20.000   •   bon: 1 foto"));
        assertTrue(daftar(), daftar().contains("Batu\nRp30.000   •   tanpa bon"));
        assertEquals("Lampiran lain: 1 foto", isi(R.id.txtJumlahFoto));
    }

    @Test
    public void fotoFileVersiLamaMasukLampiranLainDanDijelaskan() throws Exception {
        tambah("Semen", "50000", foto());
        simpanPertama();
        PenyimpananPalsu.Berkas lama = dokumen.taruh("Versi lama.xlsx");
        Files.copy(satuSatunya().toPath(), lama.isi.toPath(),
                StandardCopyOption.REPLACE_EXISTING);
        // Versi lama tidak menulis keterangan di atas foto.
        ubahDiExcel(lama.isi, w -> w.getSheet("Lampiran").getRow(0).getCell(0).setBlank());

        mulaiBaru();
        buka(lama);

        assertEquals("Lampiran lain: 1 foto", isi(R.id.txtJumlahFoto));
        assertTrue(pesanDialog(), pesanDialog().contains("Lampiran lain di tab File"));
        assertFalse(pesanDialog(), pesanDialog().contains("akan hilang"));
    }

    @Test
    public void isiManualDiExcelIkutTersimpanDanYangTidakBisaDiperingatkan() throws Exception {
        tambah("Semen", "50000", null);
        simpanPertama();
        PenyimpananPalsu.Berkas lama = dokumen.taruh("Lama.xlsx");
        Files.copy(satuSatunya().toPath(), lama.isi.toPath(),
                StandardCopyOption.REPLACE_EXISTING);
        ubahDiExcel(lama.isi, w ->
                w.getSheet("Resume").getRow(7).createCell(6).setCellValue("REF-77"));

        mulaiBaru();
        buka(lama);
        tambah("Pasir", "20000", null);
        klik(R.id.btnSimpan);
        tungguSelesai();
        try (InputStream in = new FileInputStream(lama.isi)) {
            assertEquals("REF-77", ExcelHelper.readCell(in, "Resume", "G8"));
        }

        // Sheet tambahan tidak bisa dipertahankan: harus ada persetujuan.
        ubahDiExcel(lama.isi, w ->
                w.createSheet("Catatan").createRow(0).createCell(0).setCellValue("x"));
        buka(lama);
        assertTrue(pesanDialog(), pesanDialog().contains("Catatan"));
        tutupDialog();
        byte[] sebelum = Files.readAllBytes(lama.isi.toPath());
        tambah("Batu", "30000", null);
        klik(R.id.btnSimpan);
        tungguSelesai();
        assertTrue(pesanDialog(), pesanDialog().contains("akan hilang"));
        assertArrayEquals(sebelum, Files.readAllBytes(lama.isi.toPath()));
    }

    @Test
    public void satuGambarBermasalahTidakMenggagalkanSeluruhFile() throws Exception {
        tambah("Semen", "50000", foto());
        tambah("Pasir", "20000", foto());
        simpanPertama();
        PenyimpananPalsu.Berkas lama = dokumen.taruh("Lama.xlsx");
        Files.copy(satuSatunya().toPath(), lama.isi.toPath(),
                StandardCopyOption.REPLACE_EXISTING);
        ubahDiExcel(lama.isi, w -> ((org.apache.poi.xssf.usermodel.XSSFPicture)
                ((XSSFWorkbook) w).getSheet("Lampiran").getDrawingPatriarch()
                        .getShapes().get(0)).getCTPicture().getBlipFill().getBlip().setEmbed(""));

        mulaiBaru();
        buka(lama);

        assertTrue(daftar(), daftar().startsWith("2 transaksi"));
        assertTrue(daftar(), daftar().contains("Pasir\nRp20.000   •   bon: 1 foto"));
    }

    // =====================================================================
    // Alat bantu
    // =====================================================================

    private static PenyimpananPalsu pasang(String authority) {
        ProviderInfo info = new ProviderInfo();
        info.authority = authority;
        info.grantUriPermissions = true;
        return Robolectric.buildContentProvider(PenyimpananPalsu.class).create(info).get();
    }

    private <T extends View> T cari(int id) {
        return kendali.get().findViewById(id);
    }

    private void klik(int id) {
        View v = cari(id);
        assertTrue("tombol harus aktif", v.isEnabled());
        v.performClick();
        shadowOf(Looper.getMainLooper()).idle();
    }

    private void teks(int id, String nilai) {
        ((TextView) cari(id)).setText(nilai);
    }

    private String isi(int id) {
        return ((TextView) cari(id)).getText().toString();
    }

    private void isiForm(String uraian, String nominal) {
        teks(R.id.editPurchaseDate, "30/12/2026");
        teks(R.id.editUraian, uraian);
        teks(R.id.editNominal, nominal);
    }

    private void tambah(String uraian, String nominal, PenyimpananPalsu.Berkas foto)
            throws Exception {
        if (foto != null) {
            pilihDariGaleri(foto);
            tungguSelesai();
        }
        isiForm(uraian, nominal);
        klik(R.id.btnTambahTransaksi);
    }

    /** Teks daftar transaksi di tab Rekap (spasi "Rp 50.000" dirapikan). */
    private String daftar() {
        ViewGroup grup = cari(R.id.listTransaksi);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < grup.getChildCount(); i++) {
            if (grup.getChildAt(i) instanceof TextView) {
                sb.append(((TextView) grup.getChildAt(i)).getText()).append('\n');
            }
        }
        return sb.toString().replaceAll("Rp[\\s\\u00a0]*", "Rp");
    }

    private void ketukTransaksi(int index, int pilihan) {
        ViewGroup grup = cari(R.id.listTransaksi);
        grup.getChildAt(2 + index * 2).performClick();
        AlertDialog menu = dialog();
        menu.getListView().performItemClick(null, pilihan, pilihan);
        shadowOf(Looper.getMainLooper()).idle();
    }

    private PenyimpananPalsu.Berkas foto() throws Exception {
        PenyimpananPalsu.Berkas b = dokumen.taruh("foto.jpg");
        tulisJpeg(b.isi);
        return b;
    }

    private static void tulisJpeg(File file) throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(90, 160, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(0xFF336699);
        try (OutputStream out = new FileOutputStream(file)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out));
        }
    }

    private Intent intentTerakhir() {
        Intent intent = shadowOf(kendali.get()).getNextStartedActivityForResult().intent;
        assertNotNull(intent);
        return intent;
    }

    private void terimaHasil(Intent permintaan, Intent data) {
        shadowOf(kendali.get()).receiveResult(permintaan, Activity.RESULT_OK, data);
    }

    private void pilihDariGaleri(PenyimpananPalsu.Berkas foto) {
        klik(R.id.btnFotoGaleri);
        Intent data = new Intent();
        data.setClipData(ClipData.newRawUri("", dokumen.uri(foto)));
        terimaHasil(intentTerakhir(), data);
    }

    private void jepret() throws Exception {
        klik(R.id.btnFotoKamera);
        Intent permintaan = intentTerakhir();
        tulisJpeg(new File(kendali.get().getCacheDir(), "kamera/foto_kamera.jpg"));
        terimaHasil(permintaan, null);
    }

    private void mintaBuka(PenyimpananPalsu.Berkas berkas) {
        klik(R.id.btnReopenExcel);
        terimaHasil(intentTerakhir(), new Intent().setData(dokumen.uri(berkas)));
    }

    private void buka(PenyimpananPalsu.Berkas berkas) throws Exception {
        mintaBuka(berkas);
        tungguSelesai();
        assertTrue(isi(R.id.txtStatus), isi(R.id.txtStatus).startsWith("File berhasil dibuka"));
    }

    private void simpanPertama() throws Exception {
        klik(R.id.btnSimpan);
        tombol(AlertDialog.BUTTON_POSITIVE);
        tungguSelesai();
        assertTrue(isi(R.id.txtStatus), isi(R.id.txtStatus).startsWith("Tersimpan"));
        tutupDialog();
    }

    private void namaFile(String nama) {
        ((EditText) dialog().findViewById(R.id.isianNamaFile)).setText(nama);
        tombol(AlertDialog.BUTTON_POSITIVE);
    }

    private void mulaiBaru() {
        klik(R.id.btnMulaiBaru);
        tombol(AlertDialog.BUTTON_POSITIVE);
        assertTrue(daftar().startsWith("Belum ada transaksi"));
        assertEquals("File baru, belum pernah disimpan", isi(R.id.txtFileAktif));
    }

    private static AlertDialog dialog() {
        shadowOf(Looper.getMainLooper()).idle();
        Dialog d = ShadowDialog.getLatestDialog();
        assertNotNull("harus ada dialog", d);
        assertTrue("dialog harus tampil", d.isShowing());
        return (AlertDialog) d;
    }

    private static String pesanDialog() {
        return ((TextView) dialog().findViewById(android.R.id.message)).getText().toString();
    }

    private static void tombol(int tombol) {
        dialog().getButton(tombol).performClick();
        shadowOf(Looper.getMainLooper()).idle();
    }

    private static void tutupDialog() {
        dialog().dismiss();
        shadowOf(Looper.getMainLooper()).idle();
    }

    /** Menunggu antrean latar belakang kosong dan hasilnya sampai ke layar. */
    private void tungguSelesai() throws Exception {
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("executor");
        f.setAccessible(true);
        for (int i = 0; i < 3; i++) {
            ((ExecutorService) f.get(null))
                    .submit((Callable<Void>) () -> null)
                    .get(60, TimeUnit.SECONDS);
            shadowOf(Looper.getMainLooper()).idle();
        }
    }

    private File satuSatunya() {
        assertEquals(1, media.daftar.size());
        return media.daftar.values().iterator().next().isi;
    }

    private interface Suntingan {
        void ubah(Workbook workbook);
    }

    private static void ubahDiExcel(File file, Suntingan suntingan) throws Exception {
        ByteArrayOutputStream hasil = new ByteArrayOutputStream();
        try (InputStream in = new FileInputStream(file);
             Workbook workbook = new XSSFWorkbook(in)) {
            suntingan.ubah(workbook);
            workbook.write(hasil);
        }
        Files.write(file.toPath(), hasil.toByteArray());
    }

    private static ExcelHelper.ReimburseData baca(File file) throws Exception {
        try (InputStream template = RuntimeEnvironment.getApplication()
                .getAssets().open("TEMPLATE.xlsx")) {
            return ExcelHelper.readReimbursement(file, template);
        }
    }

    private static void periksaIsi(File file, String... uraian) throws Exception {
        List<String> ada = new ArrayList<>();
        for (List<String> baris : baca(file).material) ada.add(baris.get(4));
        assertEquals(Arrays.asList(uraian), ada);
    }

    private static int jumlahFotoLampiran(File file) throws Exception {
        return baca(file).photos.size();
    }
}
