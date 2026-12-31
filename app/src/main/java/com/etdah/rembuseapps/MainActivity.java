package com.etdah.rembuseapps;

import android.annotation.SuppressLint;
import android.app.DatePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.SystemBarStyle;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.etdah.rembuseapps.ui.AngkaView;
import com.etdah.rembuseapps.ui.BarisTransaksiView;
import com.etdah.rembuseapps.ui.ChipKaca;
import com.etdah.rembuseapps.ui.FotoView;
import com.etdah.rembuseapps.ui.Gaya;
import com.etdah.rembuseapps.ui.Gerak;
import com.etdah.rembuseapps.ui.KepalaView;
import com.etdah.rembuseapps.ui.LayarCaraPakai;
import com.etdah.rembuseapps.ui.LayarCepat;
import com.etdah.rembuseapps.ui.LayarPreview;
import com.etdah.rembuseapps.ui.PengukurFps;
import com.etdah.rembuseapps.ui.PesanView;
import com.etdah.rembuseapps.ui.PilihanGeser;
import com.etdah.rembuseapps.ui.RingkasanView;
import com.etdah.rembuseapps.ui.TombolKaca;
import com.google.android.material.switchmaterial.SwitchMaterial;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "REMBUSE";

    /** File draf agar data tidak hilang saat layar diputar / app ditutup. */
    private static final String DRAFT_FILE = "draft.json";

    /** Folder foto bon yang sudah dikompres (memori internal aplikasi). */
    private static final String FOLDER_FOTO = "foto";

    /** Folder foto versi sebelumnya (untuk migrasi). */
    private static final String FOLDER_FOTO_LAMA = "draft_foto";

    private static final String KEY_TUJUAN_FOTO = "tujuanFoto";
    private static final String KEY_HALAMAN = "halaman";
    private static final String KEY_FILTER = "filter";
    private static final String KEY_AKTIVITAS_TERBUKA = "aktivitasTerbuka";
    private static final String KEY_PREVIEW = "preview";
    private static final String KEY_CARA_PAKAI = "caraPakai";

    private static final String TUJUAN_FORM = "form";
    private static final String TUJUAN_UMUM = "umum";

    /** Keterangan foto di sheet Lampiran, misalnya "Bon Material no. 2 | ...". */
    private static final Pattern POLA_KETERANGAN_BON =
            Pattern.compile("^Bon (Material|Jasa|Operasional) no\\.\\s*(\\d+)");

    /** Urutan menu bawah dan halamannya, dari kiri ke kanan. */
    private static final int[] MENU = {R.id.nav_input, R.id.nav_rekap, R.id.nav_file};
    private static final int[] HALAMAN = {
            R.id.halamanInput, R.id.halamanRekap, R.id.halamanFile
    };
    private static final int[] ISI_HALAMAN = {R.id.isiInput, R.id.isiRekap, R.id.isiFile};

    private static final List<String> JENIS =
            Arrays.asList("Material", "Jasa", "Operasional");

    private static final String[] PILIHAN_URUT = {
            "Urutan input", "Tanggal terbaru", "Tanggal terlama",
            "Nominal terbesar", "Nominal terkecil"
    };

    /**
     * Executor dibuat static supaya tetap satu antrean walau activity
     * dibuat ulang (misalnya saat layar diputar).
     */
    private static final ExecutorService executor =
            Executors.newSingleThreadExecutor();

    // ---------- Jembatan pekerjaan latar belakang -> layar ----------

    /** Sesuatu yang harus dijalankan pada activity yang sedang aktif. */
    private interface AksiLayar {
        void jalankan(MainActivity layar);
    }

    /**
     * Activity yang sedang hidup. Dikosongkan di onDestroy. Hasil pekerjaan
     * latar belakang dikirim ke sini, bukan ke activity yang memulainya,
     * supaya tidak hilang saat layar diputar. Hanya diakses di main thread.
     */
    @SuppressLint("StaticFieldLeak")
    private static MainActivity layarAktif;

    /** Hasil yang datang saat tidak ada activity, menunggu activity berikutnya. */
    private static final List<AksiLayar> antreanLayar = new ArrayList<>();

    /**
     * Foto yang namanya sudah dicatat tetapi filenya masih dibuat (atau belum
     * diserahkan ke layar). Tidak boleh dianggap hilang atau dibersihkan.
     */
    private static final Set<String> fotoDiproses =
            Collections.synchronizedSet(new HashSet<>());

    /** Pekerjaan file yang sedang berjalan, kosong jika tidak ada. */
    private static String pekerjaan = "";

    /** true jika layar harus dikunci selama pekerjaan (saat membuka file). */
    private static boolean pekerjaanMengunci = false;

    private static void diLayar(AksiLayar aksi) {
        new Handler(Looper.getMainLooper()).post(() -> {
            if (layarAktif != null) {
                aksi.jalankan(layarAktif);
            } else {
                antreanLayar.add(aksi);
            }
        });
    }

    private final Locale localeIndonesia = new Locale("id", "ID");

    private final SimpleDateFormat dateFormat =
            new SimpleDateFormat("dd/MM/yyyy", Locale.US);

    // ---------- Komponen layar ----------
    private EditText editProject, editPIC, editKas;
    private EditText editReimburseDate, editPurchaseDate;
    private EditText editUraian, editNominal;
    private Spinner spinnerKategori, spinnerUrut;
    private TextView txtJenisTerpilih, txtFotoForm, labelSaldo;
    private AngkaView txtTotalSemua, txtSaldo;
    private TextView txtDaftarTransaksi, txtStatus, txtJumlahFoto, txtFileAktif;
    private LinearLayout listTransaksi;
    private RingkasanView ringkasanView;
    private FotoView fotoFormView;
    private PilihanGeser navigasiBawah, pilihanJenis;
    private TombolKaca btnTambahTransaksi;
    private View btnBatalEdit;
    private PesanView pesan;
    private LayarPreview preview;
    private LayarCaraPakai caraPakai;
    private OnBackPressedCallback tombolKembali;

    /** Tampilan tiap transaksi disimpan supaya tidak dibuat ulang terus. */
    private final Map<Transaksi, BarisTransaksiView> barisTransaksi = new IdentityHashMap<>();

    /** Saringan daftar di tab Rekap (urutan chip). */
    private int filterAktif;

    /** true jika kolom data kegiatan sedang terbuka untuk diubah. */
    private boolean aktivitasTerbuka;

    /** Permintaan Preview terakhir; hasil dari permintaan lama diabaikan. */
    private int nomorPreview;

    private final Handler penunda = new Handler(Looper.getMainLooper());
    private final Runnable perbaruiFileNanti = this::perbaruiInfoFile;

    // ---------- Data ----------
    private String jenisTerpilih = "Material";
    private final List<Transaksi> transaksiList = new ArrayList<>();

    /** Foto bon untuk transaksi yang sedang diisi / diedit (nama file). */
    private final List<String> fotoForm = new ArrayList<>();

    /** Lampiran lain yang tidak terkait transaksi tertentu (nama file). */
    private final List<String> fotoUmum = new ArrayList<>();

    /** Posisi transaksi yang sedang diedit, -1 jika sedang menambah baru. */
    private int editIndex = -1;

    /** Ke mana foto dari kamera/galeri akan dimasukkan. */
    private String tujuanFoto = TUJUAN_FORM;

    // ---------- File yang sedang dibuka (tujuan tombol Simpan) ----------

    /** Kosong jika data di layar belum pernah disimpan ke file. */
    private String fileAktifUri = "";
    private String fileAktifNama = "";

    /** Sidik isi file saat terakhir dibuka/disimpan dari aplikasi ini. */
    private String fileAktifSidik = "";

    /** Sidik data di layar saat terakhir dibuka/disimpan. */
    private String isiTersimpan = "";

    /** Isi manual di Excel (misalnya No. ref) yang ikut ditulis kembali. */
    private Map<String, Map<String, Object>> selLain = new LinkedHashMap<>();

    /** Isi file aktif yang akan hilang jika ditimpa. */
    private List<String> peringatanFile = new ArrayList<>();

    /** true jika draf gagal dibaca: foto yang ada jangan dibersihkan. */
    private boolean drafRusak = false;

    private AlertDialog dialogPekerjaan;

    private RiwayatEkspor riwayat;
    private Pengaturan pengaturan;

    /** Tab yang sedang tampil (id menu bawah). */
    private int halamanAktif;

    private ActivityResultLauncher<String[]> reopenExcelPicker;
    private ActivityResultLauncher<String[]> galeriPicker;
    private ActivityResultLauncher<Uri> kameraLauncher;

    /** Hanya untuk Android 8-9, yang belum mendukung MediaStore ke Documents. */
    private ActivityResultLauncher<String> buatDokumenLauncher;
    private AksiLayar lanjutanBuatDokumen;

    // =====================================================================
    // Siklus hidup activity
    // =====================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Isi layar sampai ke balik jam HP; tulisan jamnya selalu gelap.
        EdgeToEdge.enable(this,
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT));
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        riwayat = new RiwayatEkspor(getFilesDir());
        pengaturan = new Pengaturan(this);
        halamanAktif = R.id.nav_input;

        if (savedInstanceState != null) {
            tujuanFoto = savedInstanceState.getString(KEY_TUJUAN_FOTO, TUJUAN_FORM);
            halamanAktif = savedInstanceState.getInt(KEY_HALAMAN, R.id.nav_input);
            filterAktif = savedInstanceState.getInt(KEY_FILTER, 0);
        }

        boolean baruDipasang = !new File(getFilesDir(), DRAFT_FILE).exists();

        hubungkanKomponen();
        daftarkanLauncher();
        aturTombol();
        aturPemilihTanggal();
        aturKategori();
        aturFilterDanUrutan();

        // Pulihkan data terakhir (setelah layar diputar / app ditutup).
        muatDraf();

        // Format ribuan otomatis (150000 -> 150.000).
        editNominal.addTextChangedListener(new FormatRibuan(editNominal, null));
        editKas.addTextChangedListener(new FormatRibuan(editKas, this::kasBerubah));

        if (!drafRusak) bersihkanFotoTakTerpakai();

        aturNavigasi();
        aturJarakLayar();
        perbaruiTombolJenis();
        perbaruiFotoForm();
        perbaruiJumlahFoto();
        perbaruiRekap();

        aktivitasTerbuka = savedInstanceState != null
                ? savedInstanceState.getBoolean(KEY_AKTIVITAS_TERBUKA)
                : !aktivitasLengkap();
        tampilkanAktivitas();
        aturLapisan(savedInstanceState, baruDipasang);
    }

    /** Dijalankan setelah isian layar dipulihkan Android. */
    @Override
    protected void onPostCreate(Bundle savedInstanceState) {
        super.onPostCreate(savedInstanceState);

        layarAktif = this;
        perbaruiRingkasanAktivitas();
        tampilkanPekerjaan();
        if (fotoDiproses.isEmpty()) periksaFotoHilang();

        List<AksiLayar> tertunda = new ArrayList<>(antreanLayar);
        antreanLayar.clear();
        for (AksiLayar aksi : tertunda) aksi.jalankan(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Dikerjakan di sini supaya ikut berlaku setelah layar dipindah
        // atau pengaturan layar HP diubah.
        LayarCepat.minta(this);
        ((PengukurFps) findViewById(R.id.pengukurFps)).setAktif(pengaturan.tampilkanFps());
    }

    @Override
    protected void onDestroy() {
        penunda.removeCallbacksAndMessages(null);
        if (layarAktif == this) layarAktif = null;
        if (dialogPekerjaan != null) dialogPekerjaan.dismiss();
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(KEY_TUJUAN_FOTO, tujuanFoto);
        outState.putInt(KEY_HALAMAN, halamanAktif);
        outState.putInt(KEY_FILTER, filterAktif);
        outState.putBoolean(KEY_AKTIVITAS_TERBUKA, aktivitasTerbuka);
        outState.putBoolean(KEY_PREVIEW, preview.terbuka());
        outState.putInt(KEY_CARA_PAKAI, caraPakai.terbuka() ? caraPakai.langkah() : -1);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ((PengukurFps) findViewById(R.id.pengukurFps)).setAktif(false);
        simpanDraf();
    }

    // =====================================================================
    // Inisialisasi
    // =====================================================================

    private void hubungkanKomponen() {
        editProject = findViewById(R.id.editProject);
        editPIC = findViewById(R.id.editPIC);
        editKas = findViewById(R.id.editKas);
        editReimburseDate = findViewById(R.id.editReimburseDate);
        editPurchaseDate = findViewById(R.id.editPurchaseDate);
        editUraian = findViewById(R.id.editUraian);
        editNominal = findViewById(R.id.editNominal);

        spinnerKategori = findViewById(R.id.spinnerKategori);
        spinnerUrut = findViewById(R.id.spinnerUrut);

        txtJenisTerpilih = findViewById(R.id.txtJenisTerpilih);
        txtFotoForm = findViewById(R.id.txtFotoForm);
        txtTotalSemua = findViewById(R.id.txtTotalSemua);
        txtSaldo = findViewById(R.id.txtSaldo);
        txtDaftarTransaksi = findViewById(R.id.txtDaftarTransaksi);
        txtStatus = findViewById(R.id.txtStatus);
        txtJumlahFoto = findViewById(R.id.txtJumlahFoto);
        txtFileAktif = findViewById(R.id.txtFileAktif);
        listTransaksi = findViewById(R.id.listTransaksi);
        ringkasanView = findViewById(R.id.ringkasanView);
        // Teks panjang turun ke baris berikutnya, tetapi Enter pindah ke Harga.
        editUraian.setHorizontallyScrolling(false);
        editUraian.setMaxLines(4);

        labelSaldo = findViewById(R.id.labelSaldo);
        fotoFormView = findViewById(R.id.fotoForm);
        navigasiBawah = findViewById(R.id.navigasiBawah);
        pilihanJenis = findViewById(R.id.pilihanJenis);
        btnTambahTransaksi = findViewById(R.id.btnTambahTransaksi);
        btnBatalEdit = findViewById(R.id.btnBatalEdit);
        pesan = findViewById(R.id.pesan);

        txtSaldo.setFormat(this::formatRupiah);
        txtTotalSemua.setFormat(this::formatRupiah);
    }

    private void daftarkanLauncher() {
        reopenExcelPicker = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(),
                uri -> {
                    if (uri == null) return;
                    simpanIzin(uri);
                    muatFileExcel(uri);
                }
        );

        galeriPicker = registerForActivityResult(
                new ActivityResultContracts.OpenMultipleDocuments(),
                uris -> {
                    if (uris == null || uris.isEmpty()) return;
                    prosesFotoGaleri(uris, tujuanFoto);
                }
        );

        kameraLauncher = registerForActivityResult(
                new ActivityResultContracts.TakePicture(),
                berhasil -> {
                    if (berhasil == null || !berhasil) return;
                    prosesFotoKamera(tujuanFoto);
                }
        );

        buatDokumenLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument(BerkasExcel.MIME_XLSX),
                uri -> {
                    AksiLayar lanjutan = lanjutanBuatDokumen;
                    lanjutanBuatDokumen = null;
                    if (uri == null) return;
                    simpanIzin(uri);

                    PermintaanSimpan p = new PermintaanSimpan();
                    p.tujuan = uri;
                    p.nama = BerkasExcel.nama(getContentResolver(), uri, namaFileBawaan());
                    p.lanjutan = lanjutan;
                    tulisExcel(p);
                }
        );
    }

    /**
     * Menyimpan izin akses file supaya tetap bisa ditimpa setelah aplikasi
     * atau HP dinyalakan ulang.
     */
    private void simpanIzin(Uri uri) {
        int baca = Intent.FLAG_GRANT_READ_URI_PERMISSION;
        int tulis = Intent.FLAG_GRANT_WRITE_URI_PERMISSION;

        try {
            getContentResolver().takePersistableUriPermission(uri, baca | tulis);
        } catch (SecurityException hanyaBaca) {
            try {
                getContentResolver().takePersistableUriPermission(uri, baca);
            } catch (SecurityException ignored) {
                // Tetap coba membaca file.
            }
        }
    }

    private void aturTombol() {
        btnTambahTransaksi.setOnClickListener(v -> simpanTransaksi());
        btnBatalEdit.setOnClickListener(v -> keluarModeEdit(true));

        // Foto bon untuk transaksi (opsional).
        findViewById(R.id.btnFotoKamera).setOnClickListener(v -> bukaKamera(TUJUAN_FORM));
        findViewById(R.id.btnFotoGaleri).setOnClickListener(v -> bukaGaleri(TUJUAN_FORM));
        findViewById(R.id.btnFotoHapusForm).setOnClickListener(v -> lepasFotoForm());

        // Lampiran lain.
        findViewById(R.id.btnKameraLain).setOnClickListener(v -> bukaKamera(TUJUAN_UMUM));
        findViewById(R.id.btnPilihFoto).setOnClickListener(v -> bukaGaleri(TUJUAN_UMUM));
        findViewById(R.id.btnHapusFoto).setOnClickListener(v -> konfirmasiHapusFotoUmum());

        // Data kegiatan.
        findViewById(R.id.btnUbahAktivitas).setOnClickListener(v -> bukaAktivitas(true));
        findViewById(R.id.btnSelesaiAktivitas).setOnClickListener(v -> selesaiIsiAktivitas());

        // File.
        findViewById(R.id.btnPreview).setOnClickListener(v -> bukaPreview());
        findViewById(R.id.txtJumlahFoto).setOnClickListener(v -> bukaLampiranLain());
        findViewById(R.id.btnReopenExcel).setOnClickListener(v ->
                konfirmasiGantiData(layar ->
                        layar.reopenExcelPicker.launch(new String[]{BerkasExcel.MIME_XLSX})));

        findViewById(R.id.btnRiwayat).setOnClickListener(v -> tampilkanRiwayat());
        findViewById(R.id.btnSimpan).setOnClickListener(v -> simpan(null));
        findViewById(R.id.btnSimpanSebagai).setOnClickListener(v -> simpanSebagai(null));
        findViewById(R.id.btnBagikan).setOnClickListener(v -> bagikanFileAktif());

        findViewById(R.id.btnMulaiBaru).setOnClickListener(v -> konfirmasiMulaiBaru());

        for (int id : ISI_HALAMAN) {
            kepala(id).setAksi(this::bukaCaraPakai, this::tampilkanPengaturan);
        }
    }

    private KepalaView kepala(int idIsi) {
        return (KepalaView) ((ViewGroup) findViewById(idIsi)).getChildAt(0);
    }

    /** Pesan singkat di atas menu bawah, pengganti Toast bawaan. */
    private void beriTahu(String teks) {
        pesan.tampilkan(teks, PesanView.INFO, false);
    }

    private void beriTahuBerhasil(String teks) {
        pesan.tampilkan(teks, PesanView.BERHASIL, false);
    }

    private void peringatkan(String teks) {
        pesan.tampilkan(teks, PesanView.PERINGATAN, true);
    }

    private void tutupPapanKetik() {
        View fokus = getCurrentFocus();
        if (fokus == null) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(fokus.getWindowToken(), 0);
        fokus.clearFocus();
    }

    // =====================================================================
    // FITUR 10: Tab Input / Rekap / File
    // =====================================================================

    private void aturNavigasi() {
        navigasiBawah.setSaatPilih(index -> {
            tutupPapanKetik();
            tampilkanHalaman(MENU[index]);
        });

        int index = urutanMenu(halamanAktif);
        halamanAktif = MENU[index];
        navigasiBawah.pilih(index);
        for (int i = 0; i < HALAMAN.length; i++) {
            findViewById(HALAMAN[i]).setVisibility(i == index ? View.VISIBLE : View.GONE);
        }

        // Isi halaman pertama naik satu per satu saat aplikasi dibuka.
        findViewById(R.id.wadahHalaman).post(() -> sambutHalaman(urutanMenu(halamanAktif)));
    }

    private static int urutanMenu(int idMenu) {
        for (int i = 0; i < MENU.length; i++) if (MENU[i] == idMenu) return i;
        return 0;
    }

    private void tampilkanHalaman(int idMenu) {
        int lama = urutanMenu(halamanAktif);
        int baru = urutanMenu(idMenu);

        if (idMenu == R.id.nav_file) perbaruiInfoFile();

        if (lama == baru) {
            // Menu yang sama diketuk lagi: kembali ke atas halaman.
            ((ScrollView) findViewById(HALAMAN[baru])).smoothScrollTo(0, 0);
            return;
        }

        if (lama == 0 && aktivitasTerbuka && aktivitasLengkap()) {
            aktivitasTerbuka = false;
            tampilkanAktivitas();
        }

        halamanAktif = MENU[baru];
        navigasiBawah.pilih(baru);
        ScrollView masuk = findViewById(HALAMAN[baru]);
        masuk.scrollTo(0, 0);
        Gerak.gantiHalaman(findViewById(HALAMAN[lama]), masuk, baru > lama ? 1 : -1);
        sambutHalaman(baru);
    }

    /** Gerak pembuka tiap halaman: panel naik bergantian, angka berhitung. */
    private void sambutHalaman(int index) {
        Gerak.masukBertahap(findViewById(ISI_HALAMAN[index]));
        kepala(ISI_HALAMAN[index]).sapa();
        if (index == 1) {
            txtSaldo.hitungDari(0);
            txtTotalSemua.hitungDari(0);
            ringkasanView.tumbuhDariAwal();
        }
    }

    /** Pindah tab dari kode (misalnya saat mengedit dari halaman Rekap). */
    private void pindahHalaman(int idMenu) {
        tutupLapisan();
        tampilkanHalaman(idMenu);
    }

    /** Angka jumlah transaksi di ikon tab Rekap. */
    private void perbaruiBadgeRekap() {
        ((TombolKaca) findViewById(R.id.nav_rekap)).setLencana(transaksiList.size());
    }

    // =====================================================================
    // Jarak ke tepi layar: jam HP, tombol navigasi, dan papan ketik
    // =====================================================================

    private void aturJarakLayar() {
        View akar = findViewById(R.id.akar);
        pasangJarak(0, 0, 0);
        ViewCompat.setOnApplyWindowInsetsListener(akar, (v, insets) -> {
            Insets tepi = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            Insets ketik = insets.getInsets(WindowInsetsCompat.Type.ime());
            akar.setPadding(tepi.left, 0, tepi.right, 0);
            pasangJarak(tepi.top, tepi.bottom, ketik.bottom > tepi.bottom ? ketik.bottom : 0);
            return insets;
        });
    }

    /** @param ketik tinggi papan ketik, 0 jika tertutup */
    private void pasangJarak(int atas, int bawah, int ketik) {
        int menu = bawah + dp(14);
        for (int id : ISI_HALAMAN) {
            View isi = findViewById(id);
            isi.setPadding(isi.getPaddingLeft(), atas + dp(14), isi.getPaddingRight(),
                    ketik > 0 ? dp(28) : menu + dp(70 + 30));
        }

        // Halaman berhenti di atas papan ketik, jadi kolom yang sedang diisi
        // selalu terlihat.
        jarakBawah(R.id.wadahHalaman, ketik);
        jarakBawah(R.id.navigasiBawah, menu);
        jarakBawah(R.id.pesan, ketik > 0 ? ketik + dp(16) : menu + dp(70 + 22));
        tinggi(R.id.kabutAtas, atas + dp(12));
        tinggi(R.id.kabutBawah, menu + dp(70 + 26));

        ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams)
                findViewById(R.id.pengukurFps).getLayoutParams();
        p.topMargin = atas + dp(2);
        findViewById(R.id.pengukurFps).setLayoutParams(p);

        boolean mengetik = ketik > 0;
        Gerak.sembunyikanKeBawah(navigasiBawah, mengetik);
        findViewById(R.id.kabutBawah).setVisibility(mengetik ? View.GONE : View.VISIBLE);

        jarakAtas = atas;
        jarakBawah = bawah;
        if (preview != null) preview.aturJarak(atas + dp(14), bawah + dp(26));
        if (caraPakai != null) caraPakai.aturJarak(atas + dp(14), bawah + dp(26));
    }

    private int jarakAtas, jarakBawah;

    private void jarakBawah(int id, int jarak) {
        View v = findViewById(id);
        ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
        if (p.bottomMargin == jarak) return;
        p.bottomMargin = jarak;
        v.setLayoutParams(p);
    }

    private void tinggi(int id, int tinggi) {
        View v = findViewById(id);
        ViewGroup.LayoutParams p = v.getLayoutParams();
        if (p.height == tinggi) return;
        p.height = tinggi;
        v.setLayoutParams(p);
    }

    // =====================================================================
    // Lapisan di atas halaman: Preview dan Cara pakai
    // =====================================================================

    private void aturLapisan(Bundle tersimpan, boolean baruDipasang) {
        ViewGroup wadah = findViewById(R.id.wadahLapisan);
        preview = new LayarPreview(wadah, this::tutupLapisan, new LayarPreview.Aksi() {
            @Override
            public void simpan() {
                MainActivity.this.simpan(null);
            }

            @Override
            public void bukaDiExcel() {
                MainActivity.this.bukaDiExcel();
            }
        });
        caraPakai = new LayarCaraPakai(wadah, this::tutupLapisan);
        preview.aturJarak(jarakAtas + dp(14), jarakBawah + dp(26));
        caraPakai.aturJarak(jarakAtas + dp(14), jarakBawah + dp(26));

        tombolKembali = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                if (caraPakai.terbuka()) {
                    caraPakai.mundur();
                } else {
                    tutupLapisan();
                }
            }
        };
        getOnBackPressedDispatcher().addCallback(this, tombolKembali);

        if (tersimpan != null) {
            int langkah = tersimpan.getInt(KEY_CARA_PAKAI, -1);
            if (langkah >= 0) tampilkanCaraPakai(langkah);
            if (tersimpan.getBoolean(KEY_PREVIEW)) bukaPreview();
        } else if (baruDipasang && !pengaturan.sudahLihatCaraPakai()) {
            bukaCaraPakai();
        }
    }

    private void bukaCaraPakai() {
        tampilkanCaraPakai(0);
    }

    private void tampilkanCaraPakai(int langkah) {
        tutupPapanKetik();
        pengaturan.tandaiCaraPakaiDilihat();
        caraPakai.buka(langkah);
        tombolKembali.setEnabled(true);
    }

    private void tutupLapisan() {
        if (preview == null) return;
        if (preview.terbuka()) preview.tutup();
        if (caraPakai.terbuka()) caraPakai.tutup();
        nomorPreview++;
        tombolKembali.setEnabled(false);
    }

    // =====================================================================
    // Data kegiatan: ringkas jika sudah lengkap, terbuka saat diubah
    // =====================================================================

    private boolean aktivitasLengkap() {
        return !kosong(editProject) && !kosong(editPIC) && !kosong(editReimburseDate);
    }

    private static boolean kosong(EditText isian) {
        return isian.getText().toString().trim().isEmpty();
    }

    private void bukaAktivitas(boolean buka) {
        if (aktivitasTerbuka == buka) return;
        aktivitasTerbuka = buka;
        Gerak.tataUlang(findViewById(R.id.isiInput), this::tampilkanAktivitas);
        Gerak.muncul(findViewById(buka ? R.id.aktivitasLengkap : R.id.aktivitasRingkas));
    }

    private void tampilkanAktivitas() {
        findViewById(R.id.aktivitasRingkas)
                .setVisibility(aktivitasTerbuka ? View.GONE : View.VISIBLE);
        findViewById(R.id.aktivitasLengkap)
                .setVisibility(aktivitasTerbuka ? View.VISIBLE : View.GONE);
        perbaruiRingkasanAktivitas();
    }

    private void perbaruiRingkasanAktivitas() {
        ((TextView) findViewById(R.id.txtAktivitasJudul)).setText(
                kosong(editProject) ? "Nama proyek belum diisi"
                        : editProject.getText().toString().trim());
        ((TextView) findViewById(R.id.txtAktivitasKet)).setText(
                (kosong(editPIC) ? "PIC belum diisi" : editPIC.getText().toString().trim())
                        + ", " + (kosong(editReimburseDate) ? "tanggal belum diisi"
                        : editReimburseDate.getText())
                        + "\nKas " + formatRupiah(ambilKas()));
    }

    private void selesaiIsiAktivitas() {
        if (!tandaiAktivitasKosong()) return;
        tutupPapanKetik();
        bukaAktivitas(false);
        simpanDraf();
    }

    /** @return true jika lengkap; jika tidak, kolom pertama yang kosong ditandai. */
    private boolean tandaiAktivitasKosong() {
        if (kosong(editProject)) {
            tandaiSalah(editProject, "Nama proyek wajib diisi");
        } else if (kosong(editPIC)) {
            tandaiSalah(editPIC, "PIC wajib diisi");
        } else if (kosong(editReimburseDate)) {
            tandaiSalah(editReimburseDate, "Tanggal reimburse wajib diisi");
        } else {
            return true;
        }
        return false;
    }

    /** Kolom bergoyang dan diberi keterangan apa yang perlu diperbaiki. */
    private void tandaiSalah(EditText isian, String sebab) {
        isian.setError(sebab);
        isian.requestFocus();
        // Kolom tanggal tidak bisa menerima fokus, jadi digulir sendiri.
        isian.requestRectangleOnScreen(
                new android.graphics.Rect(0, 0, isian.getWidth(), isian.getHeight()));
        Gerak.goyang(isian);
    }

    // =====================================================================
    // FITUR 8: Pengaturan
    // =====================================================================

    private void tampilkanPengaturan() {
        View tampilan = getLayoutInflater().inflate(R.layout.dialog_pengaturan, null);

        EditText editPerusahaan = tampilan.findViewById(R.id.editSetPerusahaan);
        EditText editPicDefault = tampilan.findViewById(R.id.editSetPIC);
        EditText editKasDefault = tampilan.findViewById(R.id.editSetKas);
        EditText editKatMaterial = tampilan.findViewById(R.id.editSetKatMaterial);
        EditText editKatJasa = tampilan.findViewById(R.id.editSetKatJasa);
        EditText editKatOperasional = tampilan.findViewById(R.id.editSetKatOperasional);

        editPerusahaan.setText(pengaturan.namaPerusahaan());
        editPicDefault.setText(pengaturan.picDefault());
        editKasDefault.setText(angkaUntukInput(pengaturan.kasDefault()));
        editKatMaterial.setText(pengaturan.kategoriTeks("Material"));
        editKatJasa.setText(pengaturan.kategoriTeks("Jasa"));
        editKatOperasional.setText(pengaturan.kategoriTeks("Operasional"));

        editKasDefault.addTextChangedListener(new FormatRibuan(editKasDefault, null));

        PengukurFps pengukur = findViewById(R.id.pengukurFps);
        SwitchMaterial tampilkanFps = tampilan.findViewById(R.id.switchFps);
        tampilkanFps.setChecked(pengaturan.tampilkanFps());
        tampilkanFps.setOnCheckedChangeListener((tombol, aktif) -> {
            pengaturan.setTampilkanFps(aktif);
            pengukur.setAktif(aktif);
        });
        ((TextView) tampilan.findViewById(R.id.txtInfoLayar)).setText(
                "Layar HP ini mendukung sampai " + LayarCepat.maksimal(this)
                        + " Hz, sekarang berjalan " + LayarCepat.sekarang(this) + " Hz. "
                        + "Nyalakan untuk melihat FPS sebenarnya saat menggulir.");

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Pengaturan")
                .setView(tampilan)
                .setPositiveButton("Simpan", (d, w) -> {
                    pengaturan.simpan(
                            editPerusahaan.getText().toString(),
                            editPicDefault.getText().toString(),
                            parseAngka(editKasDefault.getText().toString()),
                            editKatMaterial.getText().toString(),
                            editKatJasa.getText().toString(),
                            editKatOperasional.getText().toString());
                    setelahPengaturanBerubah();
                    beriTahuBerhasil("Pengaturan disimpan");
                })
                .setNegativeButton("Batal", null)
                .show();

        tampilan.findViewById(R.id.btnKembalikanBawaan).setOnClickListener(v ->
                new AlertDialog.Builder(this)
                        .setTitle("Kembalikan pengaturan bawaan?")
                        .setMessage("Nama perusahaan, PIC default, kas default, "
                                + "dan kategori kembali seperti semula. "
                                + "Transaksi yang sudah ada tidak berubah.")
                        .setPositiveButton("Kembalikan", (d, w) -> {
                            pengaturan.kembalikanBawaan();
                            setelahPengaturanBerubah();
                            dialog.dismiss();
                            beriTahuBerhasil("Pengaturan kembali seperti semula");
                        })
                        .setNegativeButton("Batal", null)
                        .show());
    }

    private void setelahPengaturanBerubah() {
        // Pertahankan kategori yang sedang dipilih jika masih ada.
        Object terpilih = spinnerKategori.getSelectedItem();
        perbaruiKategori(editIndex >= 0 && terpilih != null ? terpilih.toString() : null);

        if (editPIC.getText().toString().trim().isEmpty()) {
            editPIC.setText(pengaturan.picDefault());
        }
        perbaruiRingkasanAktivitas();
    }

    // =====================================================================
    // Tanggal
    // =====================================================================

    private void aturPemilihTanggal() {
        editReimburseDate.setOnClickListener(v ->
                tampilkanDatePicker(editReimburseDate));

        editPurchaseDate.setOnClickListener(v ->
                tampilkanDatePicker(editPurchaseDate));
    }

    private void tampilkanDatePicker(EditText target) {
        Calendar calendar = Calendar.getInstance();
        Date tanggal = parseTanggal(target.getText().toString());
        if (tanggal != null) calendar.setTime(tanggal);

        new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> {
                    Calendar selected = Calendar.getInstance();
                    selected.set(year, month, dayOfMonth);
                    target.setText(dateFormat.format(selected.getTime()));
                    target.setError(null);
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    private Date parseTanggal(String teks) {
        if (teks == null || teks.trim().isEmpty()) return null;
        try {
            return dateFormat.parse(teks.trim());
        } catch (Exception e) {
            return null;
        }
    }

    // =====================================================================
    // Jenis, kategori & kapasitas (FITUR 9)
    // =====================================================================

    /** Jumlah baris yang disediakan template Excel untuk tiap jenis. */
    private static int kapasitas(String jenis) {
        switch (jenis) {
            case "Material":
                return 29;  // baris 9-37
            case "Jasa":
                return 7;   // baris 43-49
            default:
                return 63;  // baris 55-117
        }
    }

    private int jumlahJenis(String jenis, int kecualiIndex) {
        int jumlah = 0;
        for (int i = 0; i < transaksiList.size(); i++) {
            if (i != kecualiIndex && transaksiList.get(i).jenis.equals(jenis)) jumlah++;
        }
        return jumlah;
    }

    private void aturKategori() {
        pilihanJenis.setSaatPilih(index -> pilihJenis(JENIS.get(index)));
        perbaruiKategori(null);
    }

    private void pilihJenis(String jenis) {
        jenisTerpilih = jenis;
        perbaruiKategori(null);
        perbaruiTombolJenis();
    }

    private List<String> daftarKategori(String jenis) {
        return pengaturan.kategori(jenis);
    }

    /**
     * Mengisi ulang pilihan kategori sesuai jenis.
     *
     * @param pilih kategori yang ingin dipilih (boleh null). Jika kategori
     *              ini tidak ada di daftar (misalnya dari file Excel lama),
     *              kategori tersebut ditambahkan supaya tidak hilang.
     */
    private void perbaruiKategori(String pilih) {
        List<String> kategori = daftarKategori(jenisTerpilih);

        if (pilih != null && !pilih.isEmpty() && !kategori.contains(pilih)) {
            kategori.add(pilih);
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, R.layout.pilihan_isi, kategori);
        adapter.setDropDownViewResource(R.layout.pilihan_baris);

        spinnerKategori.setAdapter(adapter);

        if (pilih != null) {
            int posisi = kategori.indexOf(pilih);
            if (posisi >= 0) spinnerKategori.setSelection(posisi);
        }
    }

    private void perbaruiTombolJenis() {
        pilihanJenis.pilih(Math.max(0, JENIS.indexOf(jenisTerpilih)));
        perbaruiInfoJenis();
    }

    /** Peringatan jika baris Excel untuk jenis terpilih hampir atau sudah habis. */
    private void perbaruiInfoJenis() {
        int sisa = kapasitas(jenisTerpilih) - jumlahJenis(jenisTerpilih, -1);
        txtJenisTerpilih.setText(sisa <= 0
                ? "Baris " + jenisTerpilih + " di Excel sudah penuh."
                : "Sisa " + sisa + " baris " + jenisTerpilih + " di Excel.");
        txtJenisTerpilih.setVisibility(sisa <= 3 ? View.VISIBLE : View.GONE);
    }

    // =====================================================================
    // FITUR 1, 3, 4: Foto bon (kompres, kamera, per transaksi)
    // =====================================================================

    private File folderFoto() {
        File folder = new File(getFilesDir(), FOLDER_FOTO);
        if (!folder.exists()) folder.mkdirs();
        return folder;
    }

    private File fileFoto(String nama) {
        return new File(folderFoto(), nama);
    }

    private File fileKamera() {
        File folder = new File(getCacheDir(), "kamera");
        if (!folder.exists()) folder.mkdirs();
        return new File(folder, "foto_kamera.jpg");
    }

    private void bukaKamera(String tujuan) {
        tujuanFoto = tujuan;

        try {
            File file = fileKamera();
            if (file.exists()) file.delete();

            Uri uri = FileProvider.getUriForFile(
                    this, getPackageName() + ".fileprovider", file);

            kameraLauncher.launch(uri);
        } catch (Exception e) {
            Log.e(TAG, "Kamera tidak bisa dibuka", e);
            peringatkan("Aplikasi kamera tidak tersedia");
        }
    }

    private void bukaGaleri(String tujuan) {
        tujuanFoto = tujuan;

        try {
            galeriPicker.launch(new String[]{"image/*"});
        } catch (Exception e) {
            peringatkan("Galeri tidak bisa dibuka");
        }
    }

    /** Pekerjaan membuat satu file foto, dijalankan di latar belakang. */
    private interface PembuatFoto {
        void buat(File tujuan) throws Exception;
    }

    private void prosesFotoKamera(String tujuan) {
        // Amankan dulu hasil jepretan, karena foto_kamera.jpg dihapus saat
        // kamera dibuka lagi untuk foto berikutnya.
        File kamera = fileKamera();
        File jepretan = new File(kamera.getParentFile(),
                "jepretan_" + UUID.randomUUID() + ".jpg");

        if (!kamera.renameTo(jepretan)) {
            new AlertDialog.Builder(this)
                    .setTitle("Foto tidak masuk")
                    .setMessage("Aplikasi kamera tidak mengirimkan hasil fotonya. "
                            + "Coba ulangi, atau foto dulu lewat aplikasi kamera "
                            + "lalu masukkan dari Galeri.")
                    .setPositiveButton("Mengerti", null)
                    .show();
            return;
        }

        List<PembuatFoto> daftar = new ArrayList<>();
        daftar.add(file -> {
            try {
                FotoHelper.kompresFile(jepretan, file);
            } finally {
                jepretan.delete();
            }
        });
        masukkanFoto(tujuan, daftar);
    }

    private void prosesFotoGaleri(List<Uri> uris, String tujuan) {
        ContentResolver resolver = getApplicationContext().getContentResolver();
        File cache = getCacheDir();

        List<PembuatFoto> daftar = new ArrayList<>();
        for (Uri uri : uris) {
            daftar.add(file -> {
                try (InputStream input = resolver.openInputStream(uri)) {
                    if (input == null) throw new Exception("Foto tidak dapat dibaca.");
                    FotoHelper.simpanTerkompres(input, cache, file);
                }
            });
        }
        masukkanFoto(tujuan, daftar);
    }

    /**
     * Mencatat foto SEKARANG juga, lalu memprosesnya di latar belakang.
     *
     * Karena namanya langsung tercatat, foto tetap ikut ke transaksi yang
     * benar walaupun tombol Tambah ditekan sebelum prosesnya selesai.
     */
    private void masukkanFoto(String tujuan, List<PembuatFoto> daftar) {
        List<String> target = TUJUAN_UMUM.equals(tujuan) ? fotoUmum : fotoForm;

        for (PembuatFoto pembuat : daftar) {
            String nama = FotoHelper.namaBaru();
            File file = fileFoto(nama);

            fotoDiproses.add(nama);
            target.add(nama);

            executor.execute(() -> {
                try {
                    pembuat.buat(file);
                } catch (Throwable t) {
                    // Dilaporkan ke pengguna oleh periksaFotoHilang().
                    Log.w(TAG, "Foto gagal diproses: " + nama, t);
                    file.delete();
                }
                fotoDiproses.remove(nama);
                diLayar(MainActivity::fotoSelesaiDiproses);
            });
        }

        perbaruiFotoForm();
        perbaruiJumlahFoto();
        simpanDraf();

        String kabar = daftar.size() + " foto ditambahkan"
                + (TUJUAN_UMUM.equals(tujuan) ? " ke lampiran lain" : " ke transaksi ini");
        txtStatus.setText(kabar + ".");
        beriTahuBerhasil(kabar);
    }

    private void fotoSelesaiDiproses() {
        perbaruiFotoForm();
        perbaruiJumlahFoto();
        if (fotoDiproses.isEmpty()) periksaFotoHilang();
    }

    /**
     * Mencari foto yang tercatat tetapi filenya tidak ada: gagal diproses,
     * atau aplikasi tertutup sebelum prosesnya selesai. Catatannya dilepas
     * dan pengguna diberi tahu foto mana yang harus dimasukkan ulang.
     */
    private void periksaFotoHilang() {
        List<String> pemilik = new ArrayList<>();
        int jumlah = 0;

        int hilang = lepasFotoHilang(fotoForm);
        jumlah += hilang;
        if (hilang > 0) pemilik.add("Transaksi yang sedang diisi");

        for (Transaksi t : transaksiList) {
            hilang = lepasFotoHilang(t.foto);
            jumlah += hilang;
            if (hilang > 0) pemilik.add(t.jenis + " - " + t.uraian);
        }

        hilang = lepasFotoHilang(fotoUmum);
        jumlah += hilang;
        if (hilang > 0) pemilik.add("Lampiran lain");

        if (jumlah == 0) return;

        perbaruiFotoForm();
        perbaruiJumlahFoto();
        perbaruiRekap();
        simpanDraf();

        StringBuilder pesan = new StringBuilder();
        for (String p : pemilik) pesan.append("•  ").append(p).append("\n");
        pesan.append("\nFotonya tidak bisa dibaca atau prosesnya terputus. ")
                .append("Masukkan ulang foto untuk bagian di atas.");

        txtStatus.setText(jumlah + " foto gagal masuk.");
        new AlertDialog.Builder(this)
                .setTitle(jumlah + " foto gagal masuk")
                .setMessage(pesan)
                .setPositiveButton("Mengerti", null)
                .show();
    }

    private int lepasFotoHilang(List<String> daftar) {
        int jumlah = 0;
        for (Iterator<String> it = daftar.iterator(); it.hasNext(); ) {
            String nama = it.next();
            if (!fotoDiproses.contains(nama) && !fileFoto(nama).exists()) {
                it.remove();
                jumlah++;
            }
        }
        return jumlah;
    }

    /** Misalnya "2 foto" atau "2 foto (1 sedang diproses...)". */
    private String teksJumlahFoto(List<String> daftar) {
        int proses = 0;
        for (String nama : daftar) if (fotoDiproses.contains(nama)) proses++;

        return daftar.size() + " foto"
                + (proses > 0 ? " (" + proses + " sedang diproses...)" : "");
    }

    private void perbaruiFotoForm() {
        boolean ada = !fotoForm.isEmpty();
        txtFotoForm.setText(ada
                ? "Foto bon terlampir: " + teksJumlahFoto(fotoForm)
                : "Foto bon (boleh kosong)");
        findViewById(R.id.btnFotoHapusForm).setVisibility(ada ? View.VISIBLE : View.GONE);

        if (ada) {
            // Foto yang masih diproses belum punya gambar untuk ditampilkan.
            String pertama = null;
            for (String nama : fotoForm) {
                if (!fotoDiproses.contains(nama)) {
                    pertama = nama;
                    break;
                }
            }
            fotoFormView.setFoto(pertama == null ? null : fileFoto(pertama), fotoForm.size());
        }

        boolean tadinyaAda = fotoFormView.getVisibility() == View.VISIBLE;
        if (ada == tadinyaAda) return;

        Gerak.tataUlang(findViewById(R.id.barisFoto), () ->
                fotoFormView.setVisibility(ada ? View.VISIBLE : View.GONE));
        if (ada) Gerak.meletup(fotoFormView, 80);
    }

    private void lepasFotoForm() {
        if (fotoForm.isEmpty()) return;

        fotoForm.clear();
        perbaruiFotoForm();
        simpanDraf();

        beriTahu("Foto dilepas dari transaksi ini");
    }

    private void perbaruiJumlahFoto() {
        txtJumlahFoto.setText("Lampiran lain: " + teksJumlahFoto(fotoUmum));
        perbaruiInfoFile();
    }

    /** Membuka atau menutup tombol foto lampiran lain di tab File. */
    private void bukaLampiranLain() {
        View isi = findViewById(R.id.lampiranLain);
        boolean buka = isi.getVisibility() != View.VISIBLE;
        Gerak.tataUlang(findViewById(R.id.isiFile), () ->
                isi.setVisibility(buka ? View.VISIBLE : View.GONE));
        if (buka) Gerak.muncul(isi);
    }

    private void konfirmasiHapusFotoUmum() {
        if (fotoUmum.isEmpty()) {
            beriTahu("Belum ada lampiran lain");
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Hapus lampiran lain?")
                .setMessage(fotoUmum.size() + " foto akan dilepas dari reimbursement ini. "
                        + "Foto bon pada transaksi dan foto asli di galeri tidak terpengaruh.")
                .setPositiveButton("Hapus", (d, w) -> {
                    fotoUmum.clear();
                    perbaruiJumlahFoto();
                    simpanDraf();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    /**
     * Menghapus file foto yang tidak lagi dipakai transaksi mana pun.
     * Dijalankan di antrean executor agar tidak bentrok dengan proses foto.
     */
    private void bersihkanFotoTakTerpakai() {
        final Set<String> dipakai = new HashSet<>(fotoForm);
        dipakai.addAll(fotoUmum);
        for (Transaksi t : transaksiList) dipakai.addAll(t.foto);

        final File folder = folderFoto();

        // Hanya file yang sudah ada SEBELUM saat ini yang boleh dihapus.
        // File yang dibuat sesudahnya (misalnya foto yang sedang diproses)
        // tetap aman walaupun belum tercatat di daftar.
        final long batasWaktu = System.currentTimeMillis() - 2000;

        executor.execute(() -> {
            File[] isi = folder.listFiles();
            if (isi == null) return;

            for (File f : isi) {
                if (f.isFile()
                        && !dipakai.contains(f.getName())
                        && !fotoDiproses.contains(f.getName())
                        && f.lastModified() < batasWaktu) {
                    f.delete();
                }
            }
        });
    }

    // =====================================================================
    // Tambah, edit, dan hapus transaksi
    // =====================================================================

    /**
     * Dipanggil tombol Tambah / Simpan Perubahan.
     *
     * @return false jika isian belum lengkap sehingga belum masuk daftar.
     */
    private boolean simpanTransaksi() {
        String tanggal = editPurchaseDate.getText().toString().trim();
        String uraian = editUraian.getText().toString().trim();
        double nominal = parseAngka(editNominal.getText().toString());

        if (tanggal.isEmpty()) {
            tandaiSalah(editPurchaseDate, "Tanggal pembelian wajib diisi");
            return false;
        }

        if (uraian.isEmpty()) {
            tandaiSalah(editUraian, "Uraian wajib diisi");
            return false;
        }

        if (!(nominal > 0)) {
            tandaiSalah(editNominal, "Masukkan nominal lebih besar dari nol");
            return false;
        }

        boolean modeEdit = editIndex >= 0 && editIndex < transaksiList.size();

        // FITUR 9: cek kapasitas baris template.
        int kap = kapasitas(jenisTerpilih);
        int terpakai = jumlahJenis(jenisTerpilih, modeEdit ? editIndex : -1);

        if (terpakai >= kap) {
            new AlertDialog.Builder(this)
                    .setTitle("Baris " + jenisTerpilih + " sudah penuh")
                    .setMessage("Template Excel hanya menyediakan " + kap
                            + " baris untuk " + jenisTerpilih + ". "
                            + "Hapus atau gabungkan transaksi " + jenisTerpilih
                            + " yang lain, atau buat reimbursement terpisah.")
                    .setPositiveButton("Mengerti", null)
                    .show();
            return false;
        }

        Object item = spinnerKategori.getSelectedItem();
        String kategori = item == null ? "" : item.toString();

        Transaksi transaksi = new Transaksi(
                jenisTerpilih, tanggal, kategori, uraian, nominal, fotoForm);

        if (modeEdit) {
            // Barisnya di Rekap tetap yang sama, hanya isinya diperbarui.
            BarisTransaksiView baris = barisTransaksi.remove(transaksiList.get(editIndex));
            if (baris != null) barisTransaksi.put(transaksi, baris);
            transaksiList.set(editIndex, transaksi);
        } else {
            transaksiList.add(transaksi);
        }

        keluarModeEdit(false);
        kosongkanFormTransaksi();
        perbaruiRekap();
        simpanDraf();

        String kabar = modeEdit ? "Transaksi diperbarui" : "Transaksi berhasil ditambahkan";
        int sisa = kap - jumlahJenis(jenisTerpilih, -1);
        if (sisa > 0 && sisa <= 3) {
            kabar += ". Sisa " + sisa + " baris " + jenisTerpilih;
        }

        tutupPapanKetik();
        beriTahuBerhasil(kabar);
        Gerak.terbang(findViewById(R.id.layarUtama), btnTambahTransaksi,
                findViewById(R.id.nav_rekap));
        return true;
    }

    private void kosongkanFormTransaksi() {
        editPurchaseDate.setText("");
        editUraian.setText("");
        editNominal.setText("");
        editPurchaseDate.setError(null);
        editUraian.setError(null);
        editNominal.setError(null);

        fotoForm.clear();
        perbaruiFotoForm();
    }

    /** true jika ada isian transaksi yang belum masuk ke daftar. */
    private boolean formTerisi() {
        return editIndex >= 0
                || !fotoForm.isEmpty()
                || !editUraian.getText().toString().trim().isEmpty()
                || !editNominal.getText().toString().trim().isEmpty();
    }

    /** Menu yang muncul saat sebuah transaksi diketuk. */
    private void tampilkanMenuTransaksi(int index) {
        if (index < 0 || index >= transaksiList.size()) return;

        Transaksi t = transaksiList.get(index);

        new AlertDialog.Builder(this)
                .setTitle((index + 1) + ". " + t.uraian)
                .setItems(new String[]{"Edit", "Hapus"}, (dialog, which) -> {
                    if (which == 0) {
                        masukModeEdit(index);
                    } else {
                        konfirmasiHapusTransaksi(index);
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void masukModeEdit(int index) {
        Transaksi t = transaksiList.get(index);
        editIndex = index;

        pindahHalaman(R.id.nav_input);

        jenisTerpilih = t.jenis;
        perbaruiKategori(t.kategori);
        perbaruiTombolJenis();

        editPurchaseDate.setText(t.tanggal);
        editUraian.setText(t.uraian);
        editNominal.setText(angkaUntukInput(t.nominal));

        fotoForm.clear();
        fotoForm.addAll(t.foto);
        perbaruiFotoForm();

        tampilkanModeEdit(true);
        txtStatus.setText("Mengedit transaksi no. " + (index + 1));

        // Fokus ke form agar layar otomatis menggulir ke isian ini.
        editUraian.requestFocus();
        editUraian.setSelection(editUraian.getText().length());

        perbaruiRekap();
    }

    private void tampilkanModeEdit(boolean edit) {
        btnTambahTransaksi.setText(edit ? "Simpan Perubahan" : "Tambah Transaksi");
        btnTambahTransaksi.setIkon(edit ? R.drawable.ic_cek : R.drawable.ic_tambah);
        btnBatalEdit.setVisibility(edit ? View.VISIBLE : View.GONE);
    }

    /** @param kosongkanForm true jika isian form ikut dibersihkan. */
    private void keluarModeEdit(boolean kosongkanForm) {
        boolean tadinyaEdit = editIndex >= 0;
        editIndex = -1;

        tampilkanModeEdit(false);

        if (kosongkanForm && tadinyaEdit) {
            kosongkanFormTransaksi();
            txtStatus.setText("Edit dibatalkan.");
        }

        perbaruiRekap();
    }

    private void konfirmasiHapusTransaksi(int index) {
        Transaksi t = transaksiList.get(index);

        new AlertDialog.Builder(this)
                .setTitle("Hapus transaksi?")
                .setMessage(t.jenis + " - " + t.kategori + "\n"
                        + t.uraian + "\n" + formatRupiah(t.nominal)
                        + (t.foto.isEmpty() ? "" : "\n" + t.foto.size() + " foto bon ikut terhapus"))
                .setPositiveButton("Hapus", (d, w) -> {
                    if (index >= transaksiList.size()) return;

                    transaksiList.remove(index);

                    // Sesuaikan posisi transaksi yang sedang diedit.
                    if (editIndex == index) {
                        keluarModeEdit(true);
                    } else if (editIndex > index) {
                        editIndex--;
                    }

                    perbaruiRekap();
                    simpanDraf();

                    beriTahu("Transaksi dihapus");
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // =====================================================================
    // Rekap, ringkasan visual (FITUR 11), filter & urutan (FITUR 10)
    // =====================================================================

    private void aturFilterDanUrutan() {
        ViewGroup filter = findViewById(R.id.barisFilter);
        for (int i = 0; i < filter.getChildCount(); i++) {
            int index = i;
            ChipKaca chip = (ChipKaca) filter.getChildAt(i);
            chip.setDipilih(i == filterAktif);
            chip.setOnClickListener(v -> pilihFilter(index));
        }

        ArrayAdapter<String> urut = new ArrayAdapter<>(
                this, R.layout.pilihan_urut_isi, PILIHAN_URUT);
        urut.setDropDownViewResource(R.layout.pilihan_baris);
        spinnerUrut.setAdapter(urut);
        spinnerUrut.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                tampilkanDaftarTransaksi();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    private void pilihFilter(int index) {
        filterAktif = index;
        ViewGroup filter = findViewById(R.id.barisFilter);
        for (int i = 0; i < filter.getChildCount(); i++) {
            ((ChipKaca) filter.getChildAt(i)).setDipilih(i == index);
        }
        tampilkanDaftarTransaksi();
    }

    private void perbaruiRekap() {
        perbaruiAngka();
        perbaruiInfoJenis();
        perbaruiBadgeRekap();
        perbaruiInfoFile();
        tampilkanDaftarTransaksi();
    }

    /** Sisa kas, jumlah terpakai, dan batang ringkasan. */
    private void perbaruiAngka() {
        double material = totalDari(transaksiList, "Material");
        double jasa = totalDari(transaksiList, "Jasa");
        double operasional = totalDari(transaksiList, "Operasional");
        double total = material + jasa + operasional;
        double saldo = ambilKas() - total;

        ringkasanView.setData(material, jasa, operasional);
        txtTotalSemua.setNilai(total);
        txtSaldo.setNilai(saldo);
        txtSaldo.setTextColor(getColor(saldo < 0 ? R.color.merah : R.color.tinta));
        labelSaldo.setText(saldo < 0 ? "Kas kurang" : "Sisa kas");
    }

    /**
     * Dipanggil di setiap ketikan pada kolom kas. Hanya angkanya yang
     * diperbarui; daftar transaksi tidak ikut disusun ulang.
     */
    private void kasBerubah() {
        perbaruiAngka();
        penunda.removeCallbacks(perbaruiFileNanti);
        penunda.postDelayed(perbaruiFileNanti, 300);
    }

    private boolean lolosFilter(Transaksi t, int filter) {
        switch (filter) {
            case 1:
                return t.jenis.equals("Material");
            case 2:
                return t.jenis.equals("Jasa");
            case 3:
                return t.jenis.equals("Operasional");
            case 4:
                return !t.foto.isEmpty();
            case 5:
                return t.foto.isEmpty();
            default:
                return true;
        }
    }

    /** Urutan tampilan (indeks asli ke transaksiList). */
    private List<Integer> indeksTampil() {
        int filter = filterAktif;
        int urut = spinnerUrut.getSelectedItemPosition();

        List<Integer> indeks = new ArrayList<>();
        for (int i = 0; i < transaksiList.size(); i++) {
            if (lolosFilter(transaksiList.get(i), filter)) indeks.add(i);
        }

        switch (urut) {
            case 1: // Tanggal terbaru
            case 2: // Tanggal terlama
                final boolean terbaru = urut == 1;
                Collections.sort(indeks, (a, b) -> {
                    Date da = parseTanggal(transaksiList.get(a).tanggal);
                    Date db = parseTanggal(transaksiList.get(b).tanggal);
                    // Tanggal yang tidak terbaca selalu di bawah.
                    if (da == null && db == null) return Integer.compare(a, b);
                    if (da == null) return 1;
                    if (db == null) return -1;
                    int hasil = da.compareTo(db);
                    if (hasil == 0) return Integer.compare(a, b);
                    return terbaru ? -hasil : hasil;
                });
                break;

            case 3: // Nominal terbesar
                Collections.sort(indeks, (a, b) -> Double.compare(
                        transaksiList.get(b).nominal, transaksiList.get(a).nominal));
                break;

            case 4: // Nominal terkecil
                Collections.sort(indeks, (a, b) -> Double.compare(
                        transaksiList.get(a).nominal, transaksiList.get(b).nominal));
                break;

            default:
                break;
        }

        return indeks;
    }

    private void tampilkanDaftarTransaksi() {
        List<Integer> indeks = indeksTampil();

        if (transaksiList.isEmpty()) {
            txtDaftarTransaksi.setText("Belum ada transaksi. Catat di tab Input.");
        } else if (indeks.isEmpty()) {
            txtDaftarTransaksi.setText("Tidak ada yang cocok.");
        } else if (indeks.size() == transaksiList.size()) {
            txtDaftarTransaksi.setText(transaksiList.size() + " transaksi");
        } else {
            txtDaftarTransaksi.setText(indeks.size() + " dari " + transaksiList.size()
                    + " transaksi");
        }
        spinnerUrut.setVisibility(transaksiList.size() > 1 ? View.VISIBLE : View.GONE);

        // Tampilan milik transaksi yang sudah tidak ada dilepas.
        Set<Transaksi> ada = Collections.newSetFromMap(new IdentityHashMap<>());
        ada.addAll(transaksiList);
        barisTransaksi.keySet().retainAll(ada);

        List<View> susunan = new ArrayList<>();
        for (int i = 0; i < indeks.size(); i++) {
            susunan.add(barisUntuk(indeks.get(i), i < indeks.size() - 1));
        }

        boolean sama = susunan.size() == listTransaksi.getChildCount();
        for (int i = 0; sama && i < susunan.size(); i++) {
            sama = susunan.get(i) == listTransaksi.getChildAt(i);
        }
        if (sama) return;

        // Baris bergeser ke tempat barunya, dan panelnya ikut memanjang.
        Gerak.tataUlang(findViewById(R.id.isiRekap), () ->
                Gerak.tataUlang(listTransaksi, () -> {
                    listTransaksi.removeAllViews();
                    for (View v : susunan) {
                        Gerak.siapkan(listTransaksi, v);
                        listTransaksi.addView(v);
                    }
                }));
    }

    private BarisTransaksiView barisUntuk(int index, boolean garisBawah) {
        Transaksi t = transaksiList.get(index);
        BarisTransaksiView baris = barisTransaksi.get(t);
        if (baris == null) {
            baris = new BarisTransaksiView(this);
            barisTransaksi.put(t, baris);
        }

        File foto = null;
        for (String nama : t.foto) {
            if (!fotoDiproses.contains(nama)) {
                foto = fileFoto(nama);
                break;
            }
        }

        baris.isi(t.uraian,
                // Tanpa bon, tempatnya dipakai untuk tulisan "Belum ada bon".
                t.foto.isEmpty() || t.kategori.isEmpty()
                        ? t.jenis : t.jenis + ", " + t.kategori,
                formatRibuan(t.nominal), !t.foto.isEmpty(), foto,
                index == editIndex, garisBawah,
                (index + 1) + ". " + t.jenis + " - " + t.kategori + "\n"
                        + t.tanggal + " | " + t.uraian + "\n"
                        + formatRupiah(t.nominal) + "   •   "
                        + (t.foto.isEmpty() ? "tanpa bon" : "bon: " + t.foto.size() + " foto"));

        // Nomornya bisa berubah, jadi dicari saat diketuk.
        baris.setOnClickListener(v -> tampilkanMenuTransaksi(nomorTransaksi(t)));
        return baris;
    }

    private int nomorTransaksi(Transaksi t) {
        for (int i = 0; i < transaksiList.size(); i++) {
            if (transaksiList.get(i) == t) return i;
        }
        return -1;
    }

    // =====================================================================
    // File yang sedang dibuka
    // =====================================================================

    private boolean adaIsi() {
        return !transaksiList.isEmpty() || !fotoUmum.isEmpty() || formTerisi();
    }

    /** Sidik data di layar, untuk mengetahui apakah ada yang berubah. */
    private String sidikIsi() {
        try {
            return BerkasExcel.sidik(new ByteArrayInputStream(
                    isiKeJson().toString().getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            Log.w(TAG, "Sidik isi gagal dihitung", e);
            return "?";
        }
    }

    /** true jika ada yang belum tersimpan ke file Excel. */
    private boolean adaPerubahan() {
        return formTerisi() || !sidikIsi().equals(isiTersimpan);
    }

    /** Keterangan file aktif dan tombol-tombol di tab File. */
    private void perbaruiInfoFile() {
        penunda.removeCallbacks(perbaruiFileNanti);
        boolean belumAdaFile = fileAktifUri.isEmpty();

        if (belumAdaFile) {
            txtFileAktif.setText("File baru, belum pernah disimpan");
        } else {
            boolean berubah = adaPerubahan();
            SpannableStringBuilder teks = new SpannableStringBuilder(fileAktifNama);
            int akhirNama = teks.length();
            teks.append('\n').append(berubah
                    ? "Ada perubahan yang belum disimpan" : "Semua sudah tersimpan");
            gayaTeks(teks, 0, akhirNama, new AbsoluteSizeSpan(17, true),
                    new StyleSpan(android.graphics.Typeface.BOLD),
                    new ForegroundColorSpan(getColor(R.color.tinta)));
            gayaTeks(teks, akhirNama, teks.length(),
                    new StyleSpan(android.graphics.Typeface.BOLD),
                    new ForegroundColorSpan(getColor(berubah ? R.color.merah : R.color.redup)));
            txtFileAktif.setText(teks);
        }

        int tampil = belumAdaFile ? View.GONE : View.VISIBLE;
        findViewById(R.id.btnBagikan).setVisibility(tampil);
        findViewById(R.id.garisBagikan).setVisibility(tampil);
    }

    private static void gayaTeks(SpannableStringBuilder teks, int awal, int akhir,
                                 Object... gaya) {
        for (Object g : gaya) teks.setSpan(g, awal, akhir, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private void mulaiPekerjaan(String teks, boolean mengunci) {
        pekerjaan = teks;
        pekerjaanMengunci = mengunci;
        txtStatus.setText(teks);
        tampilkanPekerjaan();
    }

    private void selesaiPekerjaan() {
        pekerjaan = "";
        pekerjaanMengunci = false;
        tampilkanPekerjaan();
    }

    /** Menyesuaikan tombol file dan dialog tunggu dengan pekerjaan saat ini. */
    private void tampilkanPekerjaan() {
        boolean bebas = pekerjaan.isEmpty();

        for (int id : new int[]{R.id.btnReopenExcel, R.id.btnRiwayat, R.id.btnPreview,
                R.id.btnSimpanSebagai, R.id.btnBagikan, R.id.btnMulaiBaru}) {
            findViewById(id).setEnabled(bebas);
        }

        // Tombol Simpan tetap terang dengan lingkaran berputar.
        boolean menyimpan = !bebas && !pekerjaanMengunci;
        TombolKaca btnSimpan = findViewById(R.id.btnSimpan);
        btnSimpan.setSibuk(menyimpan);
        btnSimpan.setClickable(bebas);
        btnSimpan.setText(menyimpan ? "Menyimpan…" : "Simpan");
        preview.setSibuk(menyimpan);

        if (dialogPekerjaan != null) {
            dialogPekerjaan.dismiss();
            dialogPekerjaan = null;
        }

        if (!bebas) txtStatus.setText(pekerjaan);

        // Saat file dibuka, isian di layar akan diganti. Kunci dulu supaya
        // tidak ada yang mengetik data yang kemudian tertimpa.
        if (pekerjaanMengunci) {
            ProgressBar putaran = new ProgressBar(this);
            putaran.setPadding(0, dp(12), 0, dp(24));
            dialogPekerjaan = new AlertDialog.Builder(this)
                    .setMessage(pekerjaan)
                    .setView(putaran)
                    .setCancelable(false)
                    .show();
        }
    }

    // =====================================================================
    // Buka file Excel
    // =====================================================================

    /** Tawarkan menyimpan dulu jika data di layar akan diganti. */
    private void konfirmasiGantiData(AksiLayar lanjut) {
        if (!adaIsi() || !adaPerubahan()) {
            lanjut.jalankan(this);
            return;
        }

        String file = fileAktifUri.isEmpty() ? "" : " ke " + fileAktifNama;

        new AlertDialog.Builder(this)
                .setTitle("Simpan perubahan dulu?")
                .setMessage("Data di layar belum disimpan" + file
                        + ". Kalau tidak disimpan, perubahan itu hilang.")
                .setPositiveButton("Simpan", (d, w) -> simpan(lanjut))
                .setNeutralButton("Jangan Simpan", (d, w) -> lanjut.jalankan(this))
                .setNegativeButton("Batal", null)
                .show();
    }

    /** Hasil membaca file Excel, siap ditampilkan di layar. */
    private static class HasilMuat {
        String uri, nama, sidik;
        Map<String, String> resume;
        final List<Transaksi> transaksi = new ArrayList<>();
        final List<String> fotoUmum = new ArrayList<>();
        final List<String> namaFoto = new ArrayList<>();
        int fotoGagal;

        /** Misalnya "Material no. 3": nominalnya kosong atau bukan angka. */
        final List<String> nominalBermasalah = new ArrayList<>();
        Map<String, Map<String, Object>> selLain;
        List<String> peringatan;
    }

    private void muatFileExcel(Uri uri) {
        if (!pekerjaan.isEmpty()) return;
        mulaiPekerjaan("Sedang membuka file...", true);

        executor.execute(() -> {
            File salinan = new File(getCacheDir(), "reopen_tmp.xlsx");
            HasilMuat hasil = new HasilMuat();

            try {
                bacaFileExcel(uri, salinan, hasil);
                diLayar(layar -> layar.tampilkanHasilMuat(hasil));
            } catch (Throwable t) {
                // Throwable (bukan hanya Exception) supaya kehabisan
                // memori pun tidak membuat aplikasi force close.
                Log.e(TAG, "Gagal memuat reimbursement", t);
                fotoDiproses.removeAll(hasil.namaFoto);

                diLayar(layar -> {
                    layar.selesaiPekerjaan();
                    layar.tampilkanError(
                            t instanceof OutOfMemoryError
                                    ? "Memori tidak cukup untuk membuka file ini"
                                    : "Gagal memuat file",
                            t);
                });
            } finally {
                salinan.delete();
            }
        });
    }

    private void bacaFileExcel(Uri uri, File salinan, HasilMuat hasil) throws Exception {
        // Salin dulu ke file sementara, lalu buka SEKALI dari disk.
        BerkasExcel.salin(getContentResolver().openInputStream(uri), salinan);

        hasil.uri = uri.toString();
        hasil.nama = BerkasExcel.nama(getContentResolver(), uri, "file Excel");
        hasil.sidik = BerkasExcel.sidik(salinan);

        ExcelHelper.ReimburseData data;
        try (InputStream template = getAssets().open("TEMPLATE.xlsx")) {
            data = ExcelHelper.readReimbursement(salinan, template);
        }

        hasil.resume = data.resume;
        hasil.selLain = data.selLain;
        hasil.peringatan = data.peringatan;
        hasil.fotoGagal = data.fotoTidakTerbaca;

        // Transaksi per nomor, misalnya "Material 2", untuk mencocokkan foto.
        Map<String, Transaksi> perNomor = new HashMap<>();
        tambahkanTransaksiDariBaris(hasil, data.material, "Material", perNomor);
        tambahkanTransaksiDariBaris(hasil, data.jasa, "Jasa", perNomor);
        tambahkanTransaksiDariBaris(hasil, data.operasional, "Operasional", perNomor);

        // Foto ditempelkan kembali ke transaksinya berdasarkan keterangan
        // "Bon <Jenis> no. <n>".
        File sementara = new File(getCacheDir(), "reopen_foto.tmp");

        for (ExcelHelper.Gambar g : data.photos) {
            String nama = FotoHelper.namaBaru();
            fotoDiproses.add(nama);

            try {
                tulisFile(sementara, g.data);
                FotoHelper.simpanDariFile(sementara, fileFoto(nama));
            } catch (Throwable t) {
                fotoDiproses.remove(nama);
                fileFoto(nama).delete();
                hasil.fotoGagal++;
                Log.w(TAG, "Foto dari Excel dilewati", t);
                continue;
            } finally {
                sementara.delete();
            }

            hasil.namaFoto.add(nama);

            Matcher m = POLA_KETERANGAN_BON.matcher(g.keterangan);
            Transaksi pemilik = m.find()
                    ? perNomor.get(m.group(1) + " " + m.group(2)) : null;

            (pemilik != null ? pemilik.foto : hasil.fotoUmum).add(nama);
        }

        if (hasil.fotoGagal > 0) {
            hasil.peringatan.add(hasil.fotoGagal + " gambar yang tidak bisa dibaca");
        }
    }

    private static void tambahkanTransaksiDariBaris(
            HasilMuat hasil, List<List<String>> baris, String jenis,
            Map<String, Transaksi> perNomor) {

        for (List<String> kolom : baris) {
            String nomor = kolom.get(0);
            double nominal = parseAngka(kolom.get(2));

            // Baris bermasalah tetap dimuat supaya tidak hilang saat disimpan.
            if (!(nominal > 0)) hasil.nominalBermasalah.add(jenis + " no. " + nomor);

            Transaksi t = new Transaksi(jenis, kolom.get(1), kolom.get(3),
                    kolom.get(4), nominal, null);
            hasil.transaksi.add(t);

            String kunci = jenis + " " + nomor;
            if (!perNomor.containsKey(kunci)) perNomor.put(kunci, t);
        }
    }

    private void tampilkanHasilMuat(HasilMuat hasil) {
        keluarModeEdit(false);
        kosongkanFormTransaksi();

        transaksiList.clear();
        transaksiList.addAll(hasil.transaksi);
        fotoUmum.clear();
        fotoUmum.addAll(hasil.fotoUmum);
        fotoDiproses.removeAll(hasil.namaFoto);

        double kas = parseAngka(hasil.resume.get("H20"));
        editProject.setText(teksAman(hasil.resume.get("G10")));
        editReimburseDate.setText(teksAman(hasil.resume.get("G11")));
        editPIC.setText(teksAman(hasil.resume.get("G12")));
        editKas.setText(kas > 0 ? angkaUntukInput(kas) : "");

        // Mulai sekarang tombol Simpan menimpa file ini.
        fileAktifUri = hasil.uri;
        fileAktifNama = hasil.nama;
        fileAktifSidik = hasil.sidik;
        selLain = hasil.selLain;
        peringatanFile = hasil.peringatan;
        isiTersimpan = sidikIsi();

        selesaiPekerjaan();
        aktivitasTerbuka = !aktivitasLengkap();
        tampilkanAktivitas();
        perbaruiJumlahFoto();
        perbaruiRekap();
        simpanDraf();

        int fotoTransaksi = 0;
        for (Transaksi t : transaksiList) fotoTransaksi += t.foto.size();

        String ringkas = transaksiList.size() + " transaksi, "
                + fotoTransaksi + " foto bon, "
                + fotoUmum.size() + " lampiran lain.";
        txtStatus.setText("File berhasil dibuka: " + ringkas);

        StringBuilder catatan = new StringBuilder();

        if (fotoTransaksi == 0 && !fotoUmum.isEmpty()) {
            catatan.append("\n\nFoto di file ini tidak punya keterangan milik transaksi "
                    + "mana (biasanya dari versi aplikasi lama), jadi semuanya masuk ke "
                    + "Lampiran lain di tab File.");
        }

        if (!hasil.nominalBermasalah.isEmpty()) {
            catatan.append("\n\nPeriksa nominal: ")
                    .append(gabung(hasil.nominalBermasalah)).append('.');
        }

        if (!peringatanFile.isEmpty()) {
            catatan.append("\n\nBagian ini tidak bisa dipertahankan aplikasi dan akan "
                    + "hilang jika file ditimpa:\n").append(daftarPeringatan())
                    .append("\n\nPakai Simpan Sebagai supaya file aslinya tetap utuh.");
        }

        if (catatan.length() > 0) {
            new AlertDialog.Builder(this)
                    .setTitle("File berhasil dibuka")
                    .setMessage(ringkas + catatan)
                    .setPositiveButton("Mengerti", null)
                    .show();
        } else {
            beriTahuBerhasil("Berhasil membuka " + transaksiList.size() + " transaksi");
        }
    }

    private String daftarPeringatan() {
        StringBuilder sb = new StringBuilder();
        for (String p : peringatanFile) {
            if (sb.length() > 0) sb.append('\n');
            sb.append("•  ").append(p);
        }
        return sb.toString();
    }

    // =====================================================================
    // Simpan & Simpan Sebagai
    // =====================================================================

    /** Satu permintaan simpan beserta hal yang sudah disetujui pengguna. */
    private static class PermintaanSimpan {
        /** File yang ditimpa, atau null untuk membuat file baru. */
        Uri tujuan;
        String nama;

        /** null = timpa tanpa memeriksa perubahan dari luar aplikasi. */
        String sidikTerakhir;
        boolean tanpaFotoHilang;

        /** Dijalankan setelah berhasil disimpan (boleh null). */
        AksiLayar lanjutan;
    }

    /** Ada foto bon yang filenya tidak bisa dibaca saat menyusun Excel. */
    private static class FotoTidakTerbaca extends Exception {
        final List<String> pemilik;

        FotoTidakTerbaca(List<String> pemilik) {
            super(pemilik.size() + " foto tidak terbaca");
            this.pemilik = pemilik;
        }
    }

    /** Tombol Simpan: menimpa file yang dibuka, atau meminta nama jika belum ada. */
    private void simpan(AksiLayar lanjutan) {
        periksaSebelumSimpan(layar -> {
            if (layar.fileAktifUri.isEmpty()) {
                layar.tanyaNamaFile(lanjutan);
            } else {
                layar.timpaFileAktif(lanjutan);
            }
        });
    }

    /** Tombol Simpan Sebagai: selalu membuat file baru, file lama tidak berubah. */
    private void simpanSebagai(AksiLayar lanjutan) {
        periksaSebelumSimpan(layar -> layar.tanyaNamaFile(lanjutan));
    }

    /** Menjalankan {@code lanjut} jika data sudah lengkap untuk disimpan. */
    private void periksaSebelumSimpan(AksiLayar lanjut) {
        if (!pekerjaan.isEmpty()) return;

        if (!aktivitasLengkap()) {
            // Kolom ini ada di tab Input, jadi pindahkan dulu agar terlihat.
            pindahHalaman(R.id.nav_input);
            bukaAktivitas(true);
            tandaiAktivitasKosong();
            peringatkan("Lengkapi data kegiatan terlebih dahulu");
            return;
        }

        if (editIndex >= 0) {
            pindahHalaman(R.id.nav_input);
            peringatkan("Simpan atau batalkan edit transaksi terlebih dahulu");
            return;
        }

        // Periksa kapasitas (misalnya data dari file lama).
        for (String jenis : new String[]{"Material", "Jasa", "Operasional"}) {
            int jumlah = jumlahJenis(jenis, -1);
            if (jumlah > kapasitas(jenis)) {
                new AlertDialog.Builder(this)
                        .setTitle("Transaksi " + jenis + " terlalu banyak")
                        .setMessage("Ada " + jumlah + " transaksi " + jenis
                                + ", sedangkan template hanya menyediakan "
                                + kapasitas(jenis) + " baris.")
                        .setPositiveButton("Mengerti", null)
                        .show();
                return;
            }
        }

        if (!formTerisi()) {
            lanjut.jalankan(this);
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Ada transaksi yang belum ditambahkan")
                .setMessage("Isian"
                        + (fotoForm.isEmpty() ? "" : " dan " + fotoForm.size() + " foto bon")
                        + " di tab Input belum masuk ke daftar transaksi, "
                        + "jadi belum ikut tersimpan ke Excel.")
                .setPositiveButton("Tambahkan", (d, w) -> {
                    pindahHalaman(R.id.nav_input);
                    if (simpanTransaksi()) lanjut.jalankan(this);
                })
                .setNeutralButton("Simpan Tanpa Ini", (d, w) -> lanjut.jalankan(this))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void timpaFileAktif(AksiLayar lanjutan) {
        PermintaanSimpan p = new PermintaanSimpan();
        p.tujuan = Uri.parse(fileAktifUri);
        p.nama = fileAktifNama;
        p.sidikTerakhir = fileAktifSidik;
        p.lanjutan = lanjutan;

        if (peringatanFile.isEmpty()) {
            tulisExcel(p);
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Timpa " + fileAktifNama + "?")
                .setMessage("Bagian ini akan hilang dari file:\n" + daftarPeringatan())
                .setPositiveButton("Simpan Sebagai", (d, w) -> tanyaNamaFile(lanjutan))
                .setNeutralButton("Timpa", (d, w) -> tulisExcel(p))
                .setNegativeButton("Batal", null)
                .show();
    }

    private String namaFileBawaan() {
        String proyek = editProject.getText().toString().trim().replaceAll("\\s+", "_");
        String tanggal = new SimpleDateFormat("yyMMdd", Locale.US).format(new Date());
        return BerkasExcel.rapikanNama("Reimbursement_" + proyek + "_" + tanggal);
    }

    private void tanyaNamaFile(AksiLayar lanjutan) {
        tanyaNamaFile(fileAktifNama.isEmpty() ? namaFileBawaan() : fileAktifNama, lanjutan);
    }

    private void tanyaNamaFile(String usulan, AksiLayar lanjutan) {
        // Android 8-9: nama dan folder dipilih lewat dialog bawaan sistem.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            lanjutanBuatDokumen = lanjutan;
            buatDokumenLauncher.launch(usulan);
            return;
        }

        EditText isian = new EditText(this);
        isian.setId(R.id.isianNamaFile);
        isian.setSingleLine(true);
        isian.setBackgroundResource(R.drawable.lekuk);
        isian.setPadding(dp(14), dp(12), dp(14), dp(12));
        isian.setText(usulan.replaceAll("(?i)\\.xlsx$", ""));
        isian.setSelection(isian.getText().length());

        LinearLayout wadah = new LinearLayout(this);
        wadah.setPadding(dp(20), dp(8), dp(20), 0);
        wadah.addView(isian, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        new AlertDialog.Builder(this)
                .setTitle("Simpan sebagai")
                .setMessage("Nama file (disimpan di " + BerkasExcel.FOLDER + ")")
                .setView(wadah)
                .setPositiveButton("Simpan", (d, w) -> {
                    String nama = BerkasExcel.rapikanNama(isian.getText().toString());
                    if (nama.isEmpty()) nama = namaFileBawaan();
                    buatAtauTimpa(nama, lanjutan);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void buatAtauTimpa(String nama, AksiLayar lanjutan) {
        PermintaanSimpan p = new PermintaanSimpan();
        p.nama = nama;
        p.lanjutan = lanjutan;

        Uri sudahAda = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                ? BerkasExcel.cari(getContentResolver(), nama) : null;

        if (sudahAda == null) {
            tulisExcel(p);
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Nama sudah dipakai")
                .setMessage(nama + " sudah ada. Timpa file itu, atau pakai nama lain?")
                .setPositiveButton("Ganti Nama", (d, w) -> tanyaNamaFile(nama, lanjutan))
                .setNeutralButton("Timpa", (d, w) -> {
                    p.tujuan = sudahAda;
                    tulisExcel(p);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    /** Menyusun file Excel dari data di layar lalu menulisnya ke tujuan. */
    private void tulisExcel(PermintaanSimpan p) {
        if (!pekerjaan.isEmpty()) return;

        simpanDraf();

        final IsiLaporan laporan = ambilIsiLaporan();
        final String isi = sidikIsi();

        mulaiPekerjaan("Sedang menyimpan file Excel...", false);

        executor.execute(() -> {
            File hasil = new File(getCacheDir(), "simpan_tmp.xlsx");

            try {
                // Susun foto dengan urutan yang sama seperti penomoran Rincian.
                List<ExcelHelper.Gambar> gambar = new ArrayList<>();
                List<String> fotoHilang = new ArrayList<>();
                Map<Transaksi, String> keterangan = susunFoto(laporan, fotoHilang,
                        (nama, ket) -> tambahGambar(gambar, nama, ket));

                if (!fotoHilang.isEmpty() && !p.tanpaFotoHilang) {
                    throw new FotoTidakTerbaca(fotoHilang);
                }

                Map<String, Map<String, Object>> semua = susunSel(laporan, keterangan);

                // Buat dan periksa di memori aplikasi dulu. File tujuan baru
                // disentuh setelah hasilnya pasti benar.
                try (InputStream template = getAssets().open("TEMPLATE.xlsx");
                     OutputStream output = new FileOutputStream(hasil)) {
                    ExcelHelper.writeWorkbook(template, output, semua, gambar);
                }
                gambar.clear();

                try (InputStream periksa = new FileInputStream(hasil)) {
                    String terbaca = ExcelHelper.readCell(periksa, "Resume", "G10");
                    if (!laporan.proyek.equals(terbaca)) {
                        throw new Exception("Verifikasi Resume!G10 gagal: " + terbaca);
                    }
                }

                ContentResolver resolver = getContentResolver();
                Uri uri = p.tujuan;

                if (uri != null) {
                    BerkasExcel.timpa(resolver, uri, hasil,
                            new File(getCacheDir(), "cadangan_tmp.xlsx"), p.sidikTerakhir);
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    uri = BerkasExcel.buat(resolver, p.nama, hasil);
                } else {
                    throw new IllegalStateException("Tujuan file belum dipilih.");
                }

                // Nama bisa berbeda dari yang diminta, misalnya ditambah " (1)".
                String nama = BerkasExcel.nama(resolver, uri, p.nama);
                String sidik = BerkasExcel.sidik(hasil);

                double total = 0;
                for (Transaksi t : laporan.transaksi) total += t.nominal;
                riwayat.tambah(new RiwayatEkspor.Item(
                        nama, uri.toString(), laporan.proyek, laporan.tanggal,
                        total, laporan.transaksi.size(), System.currentTimeMillis()));

                final Uri uriFinal = uri;
                diLayar(layar -> layar.selesaiSimpan(p, uriFinal, nama, sidik, isi));

            } catch (Throwable t) {
                Log.e(TAG, "Gagal menyimpan Excel", t);
                diLayar(layar -> {
                    layar.selesaiPekerjaan();
                    layar.tampilkanGagalSimpan(p, t);
                });
            } finally {
                hasil.delete();
            }
        });
    }

    /** Salinan data di layar, supaya yang disimpan tetap konsisten. */
    private static class IsiLaporan {
        String proyek, pic, tanggal, perusahaan;
        double kas;
        final List<Transaksi> transaksi = new ArrayList<>();
        List<String> fotoUmum;
        Map<String, Map<String, Object>> selLain;
    }

    private IsiLaporan ambilIsiLaporan() {
        IsiLaporan l = new IsiLaporan();
        l.proyek = editProject.getText().toString().trim();
        l.pic = editPIC.getText().toString().trim();
        l.tanggal = editReimburseDate.getText().toString().trim();
        l.perusahaan = pengaturan.namaPerusahaan();
        l.kas = ambilKas();
        for (Transaksi t : transaksiList) l.transaksi.add(t.salin());
        l.fotoUmum = new ArrayList<>(fotoUmum);
        l.selLain = selLain;
        return l;
    }

    /**
     * Isi sel untuk sheet Resume dan Rincian. Dipakai saat menyimpan maupun
     * Preview, jadi isinya pasti sama.
     *
     * Hanya sel input yang diisi. Sel total dan saldo (H15-H18, H22)
     * dibiarkan berupa rumus template.
     */
    private Map<String, Map<String, Object>> susunSel(
            IsiLaporan l, Map<Transaksi, String> keterangan) throws Exception {

        Map<String, Object> resume = new LinkedHashMap<>();
        Map<String, Object> rincian = new LinkedHashMap<>();
        if (l.selLain.containsKey("Resume")) resume.putAll(l.selLain.get("Resume"));
        if (l.selLain.containsKey("Rincian")) rincian.putAll(l.selLain.get("Rincian"));

        resume.put("G10", l.proyek);
        resume.put("G11", l.tanggal);
        resume.put("G12", l.pic);
        resume.put("H20", l.kas);
        rincian.putAll(buatDataRincian(l.transaksi, keterangan));

        // Judul dokumen mengikuti nama perusahaan di Pengaturan.
        if (!l.perusahaan.isEmpty()) {
            resume.put("E3", l.perusahaan + "\nREIMBURSEMENT");
            rincian.put("A2", l.perusahaan + "\nRINCIAN PENGELUARAN");
        }

        Map<String, Map<String, Object>> semua = new LinkedHashMap<>();
        semua.put("Resume", resume);
        semua.put("Rincian", rincian);
        return semua;
    }

    /** Menerima foto satu per satu sesuai urutan di sheet Lampiran. */
    private interface PenerimaFoto {
        /** @return false jika fotonya tidak bisa dibaca */
        boolean terima(String nama, String keterangan);
    }

    /**
     * Mengumpulkan semua foto beserta keterangannya.
     *
     * @return keterangan bon tiap transaksi untuk kolom F sheet Rincian.
     */
    private Map<Transaksi, String> susunFoto(
            IsiLaporan l, List<String> fotoHilang, PenerimaFoto penerima) {

        Map<Transaksi, String> keterangan = new IdentityHashMap<>();
        int nomorLampiran = 0;

        for (String jenis : JENIS) {
            int nomorTransaksi = 0;

            for (Transaksi t : l.transaksi) {
                if (!t.jenis.equals(jenis)) continue;
                nomorTransaksi++;

                List<String> nomor = new ArrayList<>();
                for (String nama : t.foto) {
                    if (penerima.terima(nama, "Bon " + jenis + " no. " + nomorTransaksi
                            + " | " + t.uraian + " | " + formatRupiah(t.nominal))) {
                        nomor.add(String.valueOf(++nomorLampiran));
                    } else {
                        fotoHilang.add(jenis + " - " + t.uraian);
                    }
                }

                keterangan.put(t, nomor.isEmpty()
                        ? "Tanpa bon" : "Bon: lampiran " + gabung(nomor));
            }
        }

        for (String nama : l.fotoUmum) {
            if (!penerima.terima(nama, "Lampiran lain")) fotoHilang.add("Lampiran lain");
        }

        return keterangan;
    }

    private boolean tambahGambar(List<ExcelHelper.Gambar> gambar, String nama, String ket) {
        try {
            File f = fileFoto(nama);
            int[] ukuran = FotoHelper.ukuran(f);
            gambar.add(new ExcelHelper.Gambar(bacaFile(f), ukuran[0], ukuran[1], ket));
            return true;
        } catch (Exception e) {
            Log.w(TAG, "Foto tidak terbaca: " + nama, e);
            return false;
        }
    }

    // =====================================================================
    // Preview isi Excel
    // =====================================================================

    /** Menyusun isi Excel dari data di layar lalu menampilkannya, tanpa menyimpan. */
    private void bukaPreview() {
        tutupPapanKetik();
        preview.buka(fileAktifNama.isEmpty() ? "Belum disimpan" : fileAktifNama);
        tombolKembali.setEnabled(true);
        if (formTerisi()) {
            beriTahu("Isian di tab Input yang belum ditambahkan tidak ikut tampil");
        }

        int nomor = ++nomorPreview;
        IsiLaporan laporan = ambilIsiLaporan();

        executor.execute(() -> {
            try {
                List<Pratinjau.Foto> foto = new ArrayList<>();
                Map<Transaksi, String> keterangan = susunFoto(
                        laporan, new ArrayList<>(), (nama, ket) -> {
                            File f = fileFoto(nama);
                            if (!f.exists()) return false;
                            int[] ukuran = FotoHelper.ukuran(f);
                            foto.add(new Pratinjau.Foto(f, ket, ukuran[0], ukuran[1]));
                            return true;
                        });

                Pratinjau hasil;
                try (InputStream template = getAssets().open("TEMPLATE.xlsx")) {
                    hasil = Pratinjau.susun(template, susunSel(laporan, keterangan), foto);
                }
                diLayar(layar -> {
                    if (nomor == layar.nomorPreview && layar.preview.terbuka()) {
                        layar.preview.tampilkan(hasil);
                    }
                });
            } catch (Throwable t) {
                Log.e(TAG, "Preview gagal", t);
                diLayar(layar -> {
                    if (nomor != layar.nomorPreview) return;
                    layar.tutupLapisan();
                    layar.tampilkanError("Preview tidak bisa ditampilkan", t);
                });
            }
        });
    }

    /** Membuka file di aplikasi Excel; disimpan dulu jika ada yang belum tersimpan. */
    private void bukaDiExcel() {
        if (fileAktifUri.isEmpty() || adaPerubahan()) {
            new AlertDialog.Builder(this)
                    .setTitle("Simpan dulu?")
                    .setMessage("File perlu disimpan supaya isinya sama dengan di layar ini.")
                    .setPositiveButton("Simpan & Buka", (d, w) ->
                            simpan(MainActivity::bukaFileDiExcel))
                    .setNegativeButton("Batal", null)
                    .show();
            return;
        }
        bukaFileDiExcel();
    }

    private void bukaFileDiExcel() {
        Uri uri = Uri.parse(fileAktifUri);
        int baca = Intent.FLAG_GRANT_READ_URI_PERMISSION;
        try {
            Intent buka = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, BerkasExcel.MIME_XLSX);
            try {
                startActivity(buka.addFlags(baca | Intent.FLAG_GRANT_WRITE_URI_PERMISSION));
            } catch (SecurityException hanyaBaca) {
                buka.setFlags(baca);
                startActivity(buka);
            }
        } catch (Exception e) {
            Log.w(TAG, "Tidak ada aplikasi Excel", e);
            new AlertDialog.Builder(this)
                    .setTitle("Belum ada aplikasi Excel")
                    .setMessage("Pasang Microsoft Excel atau Google Spreadsheet dari Play "
                            + "Store untuk membuka file ini. Filenya sudah tersimpan: "
                            + fileAktifNama)
                    .setPositiveButton("Mengerti", null)
                    .show();
        }
    }

    private void selesaiSimpan(PermintaanSimpan p, Uri uri, String nama,
                               String sidik, String isi) {
        fileAktifUri = uri.toString();
        fileAktifNama = nama;
        fileAktifSidik = sidik;
        isiTersimpan = isi;
        peringatanFile = new ArrayList<>();

        selesaiPekerjaan();
        perbaruiInfoFile();
        simpanDraf();
        txtStatus.setText("Tersimpan: " + nama);
        preview.setNama(nama);

        if (p.lanjutan != null) {
            beriTahuBerhasil("Tersimpan: " + nama);
            p.lanjutan.jalankan(this);
        } else if (p.tujuan != null) {
            beriTahuBerhasil("Perubahan disimpan ke " + nama);
        } else {
            // File baru: tawarkan langsung untuk dibagikan.
            new AlertDialog.Builder(this)
                    .setTitle("File tersimpan")
                    .setMessage(BerkasExcel.FOLDER + nama
                            + "\n\nPerubahan berikutnya cukup tekan Simpan, "
                            + "file ini akan diperbarui.")
                    .setPositiveButton("Bagikan", (d, w) -> bagikanFile(uri, nama))
                    .setNegativeButton("Tutup", null)
                    .show();
        }
    }

    private void tampilkanGagalSimpan(PermintaanSimpan p, Throwable t) {
        txtStatus.setText("Belum tersimpan.");

        if (t instanceof BerkasExcel.BerubahDiLuar) {
            new AlertDialog.Builder(this)
                    .setTitle("File sudah berubah")
                    .setMessage(p.nama + " diubah di luar aplikasi (misalnya di Excel) sejak "
                            + "terakhir dibuka di sini. Kalau ditimpa, perubahan itu hilang.")
                    .setPositiveButton("Simpan Sebagai", (d, w) -> tanyaNamaFile(p.lanjutan))
                    .setNeutralButton("Timpa", (d, w) -> {
                        p.sidikTerakhir = null;
                        tulisExcel(p);
                    })
                    .setNegativeButton("Batal", null)
                    .show();

        } else if (t instanceof BerkasExcel.TidakBisaDitimpa) {
            boolean utuh = ((BerkasExcel.TidakBisaDitimpa) t).isiLamaUtuh;
            new AlertDialog.Builder(this)
                    .setTitle("File tidak bisa ditimpa")
                    .setMessage((utuh
                            ? p.nama + " mungkin sudah dihapus, dipindah, atau hanya boleh dibaca."
                            : "Penulisan ke " + p.nama + " terputus dan isinya mungkin rusak.")
                            + "\n\nData di aplikasi masih lengkap. Simpan sebagai file baru?")
                    .setPositiveButton("Simpan Sebagai", (d, w) -> tanyaNamaFile(p.lanjutan))
                    .setNegativeButton("Batal", null)
                    .show();

        } else if (t instanceof FotoTidakTerbaca) {
            StringBuilder daftar = new StringBuilder();
            for (String pemilik : ((FotoTidakTerbaca) t).pemilik) {
                daftar.append("•  ").append(pemilik).append('\n');
            }
            new AlertDialog.Builder(this)
                    .setTitle("Ada foto yang tidak terbaca")
                    .setMessage(daftar + "\nFile belum disimpan. Masukkan ulang fotonya, "
                            + "atau simpan tanpa foto tersebut.")
                    .setPositiveButton("Batal", null)
                    .setNeutralButton("Simpan Tanpa Foto", (d, w) -> {
                        p.tanpaFotoHilang = true;
                        tulisExcel(p);
                    })
                    .show();

        } else {
            tampilkanError(t instanceof OutOfMemoryError
                    ? "Memori tidak cukup untuk membuat file" : "Gagal menyimpan", t);
        }
    }

    /**
     * Mengisi sheet Rincian.
     * A = nomor, B = tanggal, C = nominal, D = kategori, E = uraian,
     * F = keterangan bon.
     *
     * Material    : baris 9-37   (total di C38 tetap rumus template)
     * Jasa        : baris 43-49  (total di C50 tetap rumus template)
     * Operasional : baris 55-117 (total di C118 tetap rumus template)
     */
    private Map<String, Object> buatDataRincian(
            List<Transaksi> data, Map<Transaksi, String> keterangan) throws Exception {

        Map<String, Object> cells = new LinkedHashMap<>();

        int materialRow = 9;
        int jasaRow = 43;
        int operasionalRow = 55;
        int nomorMaterial = 1;
        int nomorJasa = 1;
        int nomorOperasional = 1;

        for (Transaksi t : data) {
            int row;

            switch (t.jenis) {
                case "Material":
                    if (materialRow > 37) {
                        throw new Exception("Transaksi Material maksimal 29 baris.");
                    }
                    row = materialRow++;
                    cells.put("A" + row, nomorMaterial++);
                    break;

                case "Jasa":
                    if (jasaRow > 49) {
                        throw new Exception("Transaksi Jasa maksimal 7 baris.");
                    }
                    row = jasaRow++;
                    cells.put("A" + row, nomorJasa++);
                    break;

                default:
                    if (operasionalRow > 117) {
                        throw new Exception("Transaksi Operasional maksimal 63 baris.");
                    }
                    row = operasionalRow++;
                    cells.put("A" + row, nomorOperasional++);
                    break;
            }

            cells.put("B" + row, t.tanggal);
            cells.put("C" + row, t.nominal);
            cells.put("D" + row, t.kategori);
            cells.put("E" + row, t.uraian);

            String ket = keterangan.get(t);
            if (ket != null) cells.put("F" + row, ket);
        }

        return cells;
    }

    // =====================================================================
    // FITUR 2 & 8: Bagikan dan riwayat ekspor
    // =====================================================================

    private void bagikanFileAktif() {
        if (fileAktifUri.isEmpty()) return;

        if (!adaPerubahan()) {
            bagikanFile(Uri.parse(fileAktifUri), fileAktifNama);
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Simpan dulu sebelum dibagikan?")
                .setMessage("Ada perubahan yang belum masuk ke " + fileAktifNama + ".")
                .setPositiveButton("Simpan & Bagikan", (d, w) ->
                        simpan(MainActivity::bagikanFileAktif))
                .setNeutralButton("Bagikan Versi Lama", (d, w) ->
                        bagikanFile(Uri.parse(fileAktifUri), fileAktifNama))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void bagikanFile(Uri uri, String nama) {
        try {
            Intent kirim = new Intent(Intent.ACTION_SEND);
            kirim.setType(BerkasExcel.MIME_XLSX);
            kirim.putExtra(Intent.EXTRA_STREAM, uri);
            kirim.putExtra(Intent.EXTRA_SUBJECT, nama);
            kirim.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            startActivity(Intent.createChooser(kirim, "Bagikan file reimbursement"));
        } catch (Exception e) {
            Log.e(TAG, "Gagal membagikan", e);
            peringatkan("Tidak ada aplikasi untuk membagikan file");
        }
    }

    private void tampilkanRiwayat() {
        List<RiwayatEkspor.Item> daftar = riwayat.muat();

        if (daftar.isEmpty()) {
            beriTahu("Belum ada riwayat file");
            return;
        }

        SimpleDateFormat formatWaktu =
                new SimpleDateFormat("dd MMM yyyy, HH:mm", localeIndonesia);

        String[] baris = new String[daftar.size()];

        for (int i = 0; i < daftar.size(); i++) {
            RiwayatEkspor.Item item = daftar.get(i);
            baris[i] = item.proyek + "\n"
                    + item.jumlahTransaksi + " transaksi  •  " + formatRupiah(item.total) + "\n"
                    + "Disimpan " + formatWaktu.format(new Date(item.waktu));
        }

        new AlertDialog.Builder(this)
                .setTitle("Riwayat File")
                .setItems(baris, (d, which) -> tampilkanMenuRiwayat(daftar.get(which)))
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void tampilkanMenuRiwayat(RiwayatEkspor.Item item) {
        new AlertDialog.Builder(this)
                .setTitle(item.namaFile)
                .setItems(new String[]{"Buka di aplikasi", "Bagikan", "Hapus dari riwayat"},
                        (d, which) -> {
                            Uri uri = Uri.parse(item.uri);

                            if (which == 0) {
                                konfirmasiGantiData(layar -> layar.muatFileExcel(uri));
                            } else if (which == 1) {
                                bagikanFile(uri, item.namaFile);
                            } else {
                                riwayat.hapus(item.uri);
                                beriTahu("Dihapus dari riwayat (file Excel tetap ada)");
                            }
                        })
                .setNegativeButton("Tutup", null)
                .show();
    }

    // =====================================================================
    // Draf otomatis (tidak hilang saat layar diputar / app ditutup)
    // =====================================================================

    private void simpanDraf() {
        try {
            JSONObject root = isiKeJson();
            root.put("versi", 3);
            root.put("jenis", jenisTerpilih);
            root.put("fotoForm", keJson(fotoForm));

            // Isian form yang belum ditambahkan ke daftar.
            Object kategori = spinnerKategori.getSelectedItem();
            JSONObject form = new JSONObject();
            form.put("tanggal", editPurchaseDate.getText().toString());
            form.put("uraian", editUraian.getText().toString());
            form.put("nominal", editNominal.getText().toString());
            form.put("kategori", kategori == null ? "" : kategori.toString());
            form.put("editIndex", editIndex);
            root.put("form", form);

            // File yang sedang dibuka.
            JSONObject file = new JSONObject();
            file.put("uri", fileAktifUri);
            file.put("nama", fileAktifNama);
            file.put("sidik", fileAktifSidik);
            file.put("isiTersimpan", isiTersimpan);
            file.put("peringatan", keJson(peringatanFile));
            JSONObject sel = new JSONObject();
            for (Map.Entry<String, Map<String, Object>> e : selLain.entrySet()) {
                sel.put(e.getKey(), new JSONObject(e.getValue()));
            }
            file.put("selLain", sel);
            root.put("file", file);

            byte[] isi = root.toString().getBytes(StandardCharsets.UTF_8);

            // Tulis ke file sementara dulu, baru diganti, agar draf
            // tidak rusak jika aplikasi tertutup saat menyimpan.
            File tujuan = new File(getFilesDir(), DRAFT_FILE);
            File sementara = new File(getFilesDir(), DRAFT_FILE + ".tmp");
            tulisFile(sementara, isi);

            if (!sementara.renameTo(tujuan)) {
                tulisFile(tujuan, isi);
                sementara.delete();
            }
        } catch (Exception e) {
            Log.w(TAG, "Gagal menyimpan draf", e);
        }
    }

    /** Data reimbursement di layar: yang masuk ke file Excel saat disimpan. */
    private JSONObject isiKeJson() throws Exception {
        JSONObject root = new JSONObject();
        root.put("proyek", editProject.getText().toString().trim());
        root.put("pic", editPIC.getText().toString().trim());
        root.put("tanggalReimburse", editReimburseDate.getText().toString());
        root.put("kas", editKas.getText().toString());

        JSONArray daftar = new JSONArray();
        for (Transaksi t : transaksiList) {
            JSONObject o = new JSONObject();
            o.put("jenis", t.jenis);
            o.put("tanggal", t.tanggal);
            o.put("kategori", t.kategori);
            o.put("uraian", t.uraian);
            o.put("nominal", t.nominal);
            o.put("foto", keJson(t.foto));
            daftar.put(o);
        }
        root.put("transaksi", daftar);
        root.put("fotoUmum", keJson(fotoUmum));
        return root;
    }

    private void muatDraf() {
        File file = new File(getFilesDir(), DRAFT_FILE);

        if (!file.exists()) {
            // Pertama kali dipakai: isi dari pengaturan.
            editKas.setText(angkaUntukInput(pengaturan.kasDefault()));
            editPIC.setText(pengaturan.picDefault());
            return;
        }

        try {
            JSONObject root = new JSONObject(
                    new String(bacaFile(file), StandardCharsets.UTF_8));

            editProject.setText(root.optString("proyek"));
            editPIC.setText(root.optString("pic"));
            editReimburseDate.setText(root.optString("tanggalReimburse"));

            double kas = parseAngka(root.optString("kas"));
            editKas.setText(kas > 0 ? angkaUntukInput(kas) : "");

            JSONObject form = root.optJSONObject("form");
            if (form == null) form = new JSONObject();

            jenisTerpilih = root.optString("jenis", "Material");
            perbaruiKategori(form.optString("kategori"));

            JSONObject fileAktif = root.optJSONObject("file");
            if (fileAktif != null) {
                fileAktifUri = fileAktif.optString("uri");
                fileAktifNama = fileAktif.optString("nama");
                fileAktifSidik = fileAktif.optString("sidik");
                isiTersimpan = fileAktif.optString("isiTersimpan");
                peringatanFile = dariJson(fileAktif.optJSONArray("peringatan"));
                selLain = selDariJson(fileAktif.optJSONObject("selLain"));
            }

            transaksiList.clear();
            JSONArray daftar = root.optJSONArray("transaksi");
            if (daftar != null) {
                for (int i = 0; i < daftar.length(); i++) {
                    JSONObject o = daftar.getJSONObject(i);
                    transaksiList.add(new Transaksi(
                            o.optString("jenis"),
                            o.optString("tanggal"),
                            o.optString("kategori"),
                            o.optString("uraian"),
                            o.optDouble("nominal", 0),
                            dariJson(o.optJSONArray("foto"))));
                }
            }

            fotoUmum.clear();
            fotoUmum.addAll(dariJson(root.optJSONArray("fotoUmum")));

            fotoForm.clear();
            fotoForm.addAll(dariJson(root.optJSONArray("fotoForm")));

            // Lanjutkan form yang belum sempat ditambahkan, termasuk jika
            // sedang mengedit. Tanpa ini fotonya terbawa ke transaksi lain.
            editPurchaseDate.setText(form.optString("tanggal"));
            editUraian.setText(form.optString("uraian"));
            editNominal.setText(form.optString("nominal"));

            int index = form.optInt("editIndex", -1);
            if (index >= 0 && index < transaksiList.size()) {
                editIndex = index;
                tampilkanModeEdit(true);
            }

            migrasiFotoVersiLama(root);
        } catch (Exception e) {
            Log.w(TAG, "Draf rusak, mulai dari kosong", e);
            drafRusak = true;
            if (!file.renameTo(new File(getFilesDir(), "draft_rusak.json"))) {
                Log.w(TAG, "Draf rusak tidak bisa dipisahkan");
            }
            editKas.setText(angkaUntukInput(pengaturan.kasDefault()));
        }
    }

    /**
     * Draf dari versi sebelumnya menyimpan foto sebagai URI galeri
     * ("fotoUris") dan file di folder lama ("fotoLama"). Keduanya
     * dikompres dan dipindahkan ke lampiran lain.
     */
    private void migrasiFotoVersiLama(JSONObject root) throws Exception {
        final List<String> uris = dariJson(root.optJSONArray("fotoUris"));
        final List<String> lama = dariJson(root.optJSONArray("fotoLama"));

        if (uris.isEmpty() && lama.isEmpty()) return;

        final File folderLama = new File(getFilesDir(), FOLDER_FOTO_LAMA);

        executor.execute(() -> {
            List<String> hasil = new ArrayList<>();

            for (String namaLama : lama) {
                String nama = FotoHelper.namaBaru();
                fotoDiproses.add(nama);
                try {
                    FotoHelper.kompresFile(new File(folderLama, namaLama), fileFoto(nama));
                    hasil.add(nama);
                } catch (Throwable t) {
                    Log.w(TAG, "Migrasi foto lama dilewati: " + namaLama, t);
                    fotoDiproses.remove(nama);
                }
            }

            for (String uri : uris) {
                String nama = FotoHelper.namaBaru();
                fotoDiproses.add(nama);
                try (InputStream input = getContentResolver().openInputStream(Uri.parse(uri))) {
                    if (input == null) throw new Exception("Foto tidak dapat dibaca.");
                    FotoHelper.simpanTerkompres(input, getCacheDir(), fileFoto(nama));
                    hasil.add(nama);
                } catch (Throwable t) {
                    Log.w(TAG, "Migrasi foto galeri dilewati: " + uri, t);
                    fotoDiproses.remove(nama);
                }
            }

            File[] sisa = folderLama.listFiles();
            if (sisa != null) for (File f : sisa) f.delete();
            folderLama.delete();

            diLayar(layar -> {
                layar.fotoUmum.addAll(hasil);
                fotoDiproses.removeAll(hasil);
                layar.perbaruiJumlahFoto();
                layar.simpanDraf();
            });
        });
    }

    private void konfirmasiMulaiBaru() {
        if (adaIsi() && adaPerubahan()) {
            konfirmasiGantiData(MainActivity::mulaiBaru);
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Mulai reimbursement baru?")
                .setMessage("Layar akan dikosongkan. File Excel yang sudah disimpan "
                        + "dan riwayat file tidak terpengaruh.")
                .setPositiveButton("Mulai Baru", (d, w) -> mulaiBaru())
                .setNegativeButton("Batal", null)
                .show();
    }

    private void mulaiBaru() {
        keluarModeEdit(true);
        kosongkanFormTransaksi();

        editProject.setText("");
        editPIC.setText(pengaturan.picDefault());
        editReimburseDate.setText("");
        editKas.setText(angkaUntukInput(pengaturan.kasDefault()));

        transaksiList.clear();
        fotoUmum.clear();
        pilihJenis("Material");

        fileAktifUri = "";
        fileAktifNama = "";
        fileAktifSidik = "";
        isiTersimpan = "";
        selLain = new LinkedHashMap<>();
        peringatanFile = new ArrayList<>();

        perbaruiJumlahFoto();
        perbaruiRekap();
        simpanDraf();

        // Semua foto sekarang tidak terpakai, jadi dihapus.
        bersihkanFotoTakTerpakai();

        txtStatus.setText("Siap digunakan.");
        aktivitasTerbuka = true;
        tampilkanAktivitas();
    }

    // =====================================================================
    // FITUR 5: Format ribuan otomatis
    // =====================================================================

    /** Menambahkan titik ribuan saat mengetik, mis. 1500000 -> 1.500.000. */
    private static class FormatRibuan implements TextWatcher {
        private final EditText target;
        private final Runnable setelahBerubah;
        private boolean sibuk = false;

        FormatRibuan(EditText target, Runnable setelahBerubah) {
            this.target = target;
            this.setelahBerubah = setelahBerubah;
        }

        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
        }

        @Override
        public void afterTextChanged(Editable s) {
            if (sibuk) return;

            String asli = s.toString();
            String baru = formatRibuanDariTeks(asli);

            if (!baru.equals(asli)) {
                int kursor = target.getSelectionEnd();
                if (kursor < 0 || kursor > asli.length()) kursor = asli.length();

                // Jaga posisi kursor relatif terhadap digit di sebelah kanannya.
                int digitDiKanan = 0;
                for (int i = kursor; i < asli.length(); i++) {
                    if (Character.isDigit(asli.charAt(i))) digitDiKanan++;
                }

                sibuk = true;
                target.setText(baru);

                int posisi = baru.length();
                int dihitung = 0;
                while (posisi > 0 && dihitung < digitDiKanan) {
                    posisi--;
                    if (Character.isDigit(baru.charAt(posisi))) dihitung++;
                }

                target.setSelection(posisi);
                sibuk = false;
            }

            if (setelahBerubah != null) setelahBerubah.run();
        }
    }

    /** "1500000" atau "1.5000.00" -> "1.500.000". */
    static String formatRibuanDariTeks(String teks) {
        String digit = teks.replaceAll("[^0-9]", "").replaceFirst("^0+(?=\\d)", "");

        if (digit.length() > 15) digit = digit.substring(0, 15);
        if (digit.isEmpty()) return "";

        StringBuilder hasil = new StringBuilder();
        int awal = digit.length() % 3;
        if (awal == 0) awal = 3;

        hasil.append(digit, 0, awal);
        for (int i = awal; i < digit.length(); i += 3) {
            hasil.append('.').append(digit, i, i + 3);
        }

        return hasil.toString();
    }

    // =====================================================================
    // Utilitas
    // =====================================================================

    /**
     * Menampilkan pesan error beserta detailnya. Detail bisa disalin
     * supaya mudah dilaporkan tanpa perlu membuka Logcat.
     */
    private void tampilkanError(String judul, Throwable t) {
        String ringkas = t.getClass().getSimpleName()
                + (t.getMessage() != null ? ": " + t.getMessage() : "");

        txtStatus.setText(judul + "\n" + ringkas);

        StringBuilder detail = new StringBuilder(t.toString());
        StackTraceElement[] jejak = t.getStackTrace();
        for (int i = 0; i < Math.min(jejak.length, 12); i++) {
            detail.append("\n  at ").append(jejak[i]);
        }

        Throwable sebab = t.getCause();
        if (sebab != null && sebab != t) {
            detail.append("\nCaused by: ").append(sebab);
            StackTraceElement[] jejakSebab = sebab.getStackTrace();
            for (int i = 0; i < Math.min(jejakSebab.length, 6); i++) {
                detail.append("\n  at ").append(jejakSebab[i]);
            }
        }

        final String teksDetail = detail.toString();

        new AlertDialog.Builder(this)
                .setTitle(judul)
                .setMessage(teksDetail)
                .setPositiveButton("Salin Detail", (d, w) -> {
                    ClipboardManager clipboard =
                            (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(
                                ClipData.newPlainText("Error Rembuse", teksDetail));
                        beriTahuBerhasil("Detail error disalin");
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    private double ambilKas() {
        double kas = parseAngka(editKas.getText().toString());
        return kas > 0 ? kas : 0;
    }

    /**
     * Mengubah teks angka menjadi double.
     * Contoh: "150000", "150.000", "150000,5", "Rp150.000", " 3,000,000 ".
     * Mengembalikan 0 jika tidak bisa dibaca.
     */
    static double parseAngka(String teks) {
        if (teks == null) return 0;

        String s = teks.trim().replaceAll("[^0-9.,-]", "");
        if (s.isEmpty() || s.equals("-")) return 0;

        int titik = s.lastIndexOf('.');
        int koma = s.lastIndexOf(',');

        if (titik >= 0 && koma >= 0) {
            // Pemisah yang muncul terakhir adalah desimal.
            if (koma > titik) {
                s = s.replace(".", "").replace(',', '.');
            } else {
                s = s.replace(",", "");
            }
        } else if (titik >= 0 || koma >= 0) {
            char sep = titik >= 0 ? '.' : ',';
            String[] bagian = s.split(sep == '.' ? "\\." : ",", -1);

            // Satu pemisah dengan tepat 3 digit di belakang (150.000)
            // atau lebih dari satu pemisah = pemisah ribuan.
            boolean ribuan = bagian.length > 2
                    || (bagian.length == 2 && bagian[1].length() == 3);

            s = ribuan
                    ? s.replace(String.valueOf(sep), "")
                    : s.replace(sep, '.');
        }

        try {
            double hasil = Double.parseDouble(s);
            return Double.isFinite(hasil) ? hasil : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Angka untuk kolom input, dengan titik ribuan (dibulatkan ke rupiah). */
    private static String angkaUntukInput(double angka) {
        return formatRibuanDariTeks(String.valueOf(Math.round(angka)));
    }

    private String formatRupiah(double angka) {
        NumberFormat rupiah = NumberFormat.getCurrencyInstance(localeIndonesia);
        rupiah.setMaximumFractionDigits(0);
        return rupiah.format(angka);
    }

    private String formatRibuan(double angka) {
        return NumberFormat.getIntegerInstance(localeIndonesia).format(angka);
    }

    private double totalDari(List<Transaksi> data, String jenis) {
        double total = 0;
        for (Transaksi t : data) {
            if (t.jenis.equals(jenis)) total += t.nominal;
        }
        return total;
    }

    private int dp(int nilai) {
        return Math.round(nilai * getResources().getDisplayMetrics().density);
    }

    private static String teksAman(String s) {
        return s == null ? "" : s;
    }

    private static String gabung(List<String> daftar) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < daftar.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(daftar.get(i));
        }
        return sb.toString();
    }

    private static JSONArray keJson(List<String> daftar) {
        JSONArray array = new JSONArray();
        for (String s : daftar) array.put(s);
        return array;
    }

    private static List<String> dariJson(JSONArray array) throws Exception {
        List<String> hasil = new ArrayList<>();
        if (array == null) return hasil;
        for (int i = 0; i < array.length(); i++) hasil.add(array.getString(i));
        return hasil;
    }

    private static Map<String, Map<String, Object>> selDariJson(JSONObject json)
            throws Exception {
        Map<String, Map<String, Object>> hasil = new LinkedHashMap<>();
        if (json == null) return hasil;

        for (Iterator<String> sheet = json.keys(); sheet.hasNext(); ) {
            String nama = sheet.next();
            JSONObject isi = json.getJSONObject(nama);
            Map<String, Object> sel = new LinkedHashMap<>();
            for (Iterator<String> it = isi.keys(); it.hasNext(); ) {
                String alamat = it.next();
                sel.put(alamat, isi.get(alamat));
            }
            hasil.put(nama, sel);
        }
        return hasil;
    }

    private static byte[] bacaFile(File file) throws Exception {
        try (InputStream input = new FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int jumlah;
            while ((jumlah = input.read(buffer)) != -1) {
                output.write(buffer, 0, jumlah);
            }
            return output.toByteArray();
        }
    }

    private static void tulisFile(File file, byte[] data) throws Exception {
        try (OutputStream output = new FileOutputStream(file)) {
            output.write(data);
        }
    }

    // =====================================================================
    // Model data
    // =====================================================================

    private static class Transaksi {
        final String jenis;
        final String tanggal;
        final String kategori;
        final String uraian;
        final double nominal;

        /** Nama file foto bon (boleh kosong: transaksi tanpa bon). */
        final List<String> foto = new ArrayList<>();

        Transaksi(String jenis, String tanggal, String kategori,
                  String uraian, double nominal, List<String> foto) {
            this.jenis = jenis;
            this.tanggal = tanggal;
            this.kategori = kategori;
            this.uraian = uraian;
            this.nominal = nominal;
            if (foto != null) this.foto.addAll(foto);
        }

        Transaksi salin() {
            return new Transaksi(jenis, tanggal, kategori, uraian, nominal, foto);
        }
    }
}
