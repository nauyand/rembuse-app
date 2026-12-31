package com.etdah.rembuseapps;

import android.annotation.SuppressLint;
import android.app.DatePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;

import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.bottomnavigation.BottomNavigationView;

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

    private static final String TUJUAN_FORM = "form";
    private static final String TUJUAN_UMUM = "umum";

    /** Keterangan foto di sheet Lampiran, misalnya "Bon Material no. 2 | ...". */
    private static final Pattern POLA_KETERANGAN_BON =
            Pattern.compile("^Bon (Material|Jasa|Operasional) no\\.\\s*(\\d+)");

    private static final String[] PILIHAN_FILTER = {
            "Semua jenis", "Material", "Jasa", "Operasional", "Ada bon", "Tanpa bon"
    };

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
    private Spinner spinnerKategori, spinnerFilter, spinnerUrut;
    private TextView txtJenisTerpilih, txtFotoForm;
    private TextView txtTotalSemua, txtSaldo;
    private TextView txtDaftarTransaksi, txtStatus, txtJumlahFoto, txtFileAktif;
    private LinearLayout listTransaksi;
    private RingkasanView ringkasanView;
    private TextView txtNamaPerusahaan;
    private ScrollView scrollUtama;
    private BottomNavigationView navigasiBawah;
    private View halamanInput, halamanRekap, halamanFile;
    private Button btnMaterial, btnJasa, btnOperasional;
    private Button btnTambahTransaksi, btnBatalEdit, btnBagikan;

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

    /** Tab yang sedang tampil (id item menu navigasi). */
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
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        riwayat = new RiwayatEkspor(getFilesDir());
        pengaturan = new Pengaturan(this);
        halamanAktif = R.id.nav_input;

        if (savedInstanceState != null) {
            tujuanFoto = savedInstanceState.getString(KEY_TUJUAN_FOTO, TUJUAN_FORM);
            halamanAktif = savedInstanceState.getInt(KEY_HALAMAN, R.id.nav_input);
        }

        hubungkanKomponen();
        aturNavigasi();
        terapkanNamaPerusahaan();
        daftarkanLauncher();
        aturTombol();
        aturPemilihTanggal();
        aturKategori();
        aturFilterDanUrutan();

        // Pulihkan data terakhir (setelah layar diputar / app ditutup).
        muatDraf();

        // Format ribuan otomatis (150000 -> 150.000).
        editNominal.addTextChangedListener(new FormatRibuan(editNominal, null));
        editKas.addTextChangedListener(new FormatRibuan(editKas, this::perbaruiRekap));

        if (!drafRusak) bersihkanFotoTakTerpakai();

        perbaruiTombolJenis();
        perbaruiFotoForm();
        perbaruiJumlahFoto();
        perbaruiRekap();
    }

    /** Dijalankan setelah isian layar dipulihkan Android. */
    @Override
    protected void onPostCreate(Bundle savedInstanceState) {
        super.onPostCreate(savedInstanceState);

        layarAktif = this;
        tampilkanPekerjaan();
        if (fotoDiproses.isEmpty()) periksaFotoHilang();

        List<AksiLayar> tertunda = new ArrayList<>(antreanLayar);
        antreanLayar.clear();
        for (AksiLayar aksi : tertunda) aksi.jalankan(this);
    }

    @Override
    protected void onDestroy() {
        if (layarAktif == this) layarAktif = null;
        if (dialogPekerjaan != null) dialogPekerjaan.dismiss();
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(KEY_TUJUAN_FOTO, tujuanFoto);
        outState.putInt(KEY_HALAMAN, halamanAktif);
    }

    @Override
    protected void onPause() {
        super.onPause();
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
        spinnerFilter = findViewById(R.id.spinnerFilter);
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
        txtNamaPerusahaan = findViewById(R.id.txtNamaPerusahaan);
        scrollUtama = findViewById(R.id.scrollUtama);
        navigasiBawah = findViewById(R.id.navigasiBawah);
        halamanInput = findViewById(R.id.halamanInput);
        halamanRekap = findViewById(R.id.halamanRekap);
        halamanFile = findViewById(R.id.halamanFile);

        btnMaterial = findViewById(R.id.btnMaterial);
        btnJasa = findViewById(R.id.btnJasa);
        btnOperasional = findViewById(R.id.btnOperasional);
        btnTambahTransaksi = findViewById(R.id.btnTambahTransaksi);
        btnBatalEdit = findViewById(R.id.btnBatalEdit);
        btnBagikan = findViewById(R.id.btnBagikan);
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

        // File.
        findViewById(R.id.btnReopenExcel).setOnClickListener(v ->
                konfirmasiGantiData(layar ->
                        layar.reopenExcelPicker.launch(new String[]{BerkasExcel.MIME_XLSX})));

        findViewById(R.id.btnRiwayat).setOnClickListener(v -> tampilkanRiwayat());
        findViewById(R.id.btnSimpan).setOnClickListener(v -> simpan(null));
        findViewById(R.id.btnSimpanSebagai).setOnClickListener(v -> simpanSebagai(null));
        btnBagikan.setOnClickListener(v -> bagikanFileAktif());

        findViewById(R.id.btnMulaiBaru).setOnClickListener(v -> konfirmasiMulaiBaru());
        findViewById(R.id.btnPengaturan).setOnClickListener(v -> tampilkanPengaturan());
    }

    // =====================================================================
    // FITUR 10: Tab Input / Rekap / File
    // =====================================================================

    private void aturNavigasi() {
        navigasiBawah.setOnItemSelectedListener(item -> {
            tampilkanHalaman(item.getItemId());
            return true;
        });

        navigasiBawah.setSelectedItemId(halamanAktif);
        tampilkanHalaman(halamanAktif);
    }

    private void tampilkanHalaman(int idMenu) {
        // Catatan: id resource tidak boleh dipakai di switch (AGP 8+),
        // jadi memakai if-else.
        if (idMenu != R.id.nav_rekap && idMenu != R.id.nav_file) {
            idMenu = R.id.nav_input;
        }

        boolean berubah = idMenu != halamanAktif;
        halamanAktif = idMenu;

        halamanInput.setVisibility(idMenu == R.id.nav_input ? View.VISIBLE : View.GONE);
        halamanRekap.setVisibility(idMenu == R.id.nav_rekap ? View.VISIBLE : View.GONE);
        halamanFile.setVisibility(idMenu == R.id.nav_file ? View.VISIBLE : View.GONE);

        if (idMenu == R.id.nav_file) perbaruiInfoFile();
        if (berubah) scrollUtama.scrollTo(0, 0);
    }

    /** Pindah tab dari kode (misalnya saat mengedit dari halaman Rekap). */
    private void pindahHalaman(int idMenu) {
        if (navigasiBawah.getSelectedItemId() != idMenu) {
            navigasiBawah.setSelectedItemId(idMenu);
        } else {
            tampilkanHalaman(idMenu);
        }
    }

    /** Angka jumlah transaksi di ikon tab Rekap. */
    private void perbaruiBadgeRekap() {
        BadgeDrawable badge = navigasiBawah.getOrCreateBadge(R.id.nav_rekap);
        badge.setVisible(!transaksiList.isEmpty());
        badge.setNumber(transaksiList.size());
        badge.setBackgroundColor(Color.parseColor("#6741A5"));
    }

    // =====================================================================
    // FITUR 8: Pengaturan
    // =====================================================================

    private void terapkanNamaPerusahaan() {
        String nama = pengaturan.namaPerusahaan();
        txtNamaPerusahaan.setText(
                (nama.isEmpty() ? "REMBUSE" : nama.toUpperCase(localeIndonesia))
                        + "  •  REIMBURSEMENT");
    }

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

        new AlertDialog.Builder(this)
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
                    Toast.makeText(this, "Pengaturan disimpan", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Kembalikan Bawaan", (d, w) ->
                        new AlertDialog.Builder(this)
                                .setTitle("Kembalikan pengaturan bawaan?")
                                .setMessage("Nama perusahaan, PIC default, kas default, "
                                        + "dan kategori kembali seperti semula. "
                                        + "Transaksi yang sudah ada tidak berubah.")
                                .setPositiveButton("Kembalikan", (d2, w2) -> {
                                    pengaturan.kembalikanBawaan();
                                    setelahPengaturanBerubah();
                                })
                                .setNegativeButton("Batal", null)
                                .show())
                .setNegativeButton("Batal", null)
                .show();
    }

    private void setelahPengaturanBerubah() {
        terapkanNamaPerusahaan();

        // Pertahankan kategori yang sedang dipilih jika masih ada.
        Object terpilih = spinnerKategori.getSelectedItem();
        perbaruiKategori(editIndex >= 0 && terpilih != null ? terpilih.toString() : null);

        if (editPIC.getText().toString().trim().isEmpty()) {
            editPIC.setText(pengaturan.picDefault());
        }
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
        btnMaterial.setOnClickListener(v -> pilihJenis("Material"));
        btnJasa.setOnClickListener(v -> pilihJenis("Jasa"));
        btnOperasional.setOnClickListener(v -> pilihJenis("Operasional"));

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
                this, android.R.layout.simple_spinner_item, kategori);

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);

        spinnerKategori.setAdapter(adapter);

        if (pilih != null) {
            int posisi = kategori.indexOf(pilih);
            if (posisi >= 0) spinnerKategori.setSelection(posisi);
        }
    }

    private void perbaruiTombolJenis() {
        btnMaterial.setAlpha("Material".equals(jenisTerpilih) ? 1.0f : 0.5f);
        btnJasa.setAlpha("Jasa".equals(jenisTerpilih) ? 1.0f : 0.5f);
        btnOperasional.setAlpha("Operasional".equals(jenisTerpilih) ? 1.0f : 0.5f);
        perbaruiInfoJenis();
    }

    /** Menampilkan jenis terpilih beserta sisa kapasitas barisnya. */
    private void perbaruiInfoJenis() {
        int kap = kapasitas(jenisTerpilih);
        int terpakai = jumlahJenis(jenisTerpilih, -1);
        int sisa = kap - terpakai;

        String teks = "Jenis: " + jenisTerpilih + "   •   " + terpakai + "/" + kap + " baris";
        int warna;

        if (sisa <= 0) {
            teks += "  (penuh)";
            warna = Color.parseColor("#B3261E");
        } else if (sisa <= 3) {
            teks += "  (sisa " + sisa + ")";
            warna = Color.parseColor("#B26A00");
        } else {
            warna = Color.parseColor("#6741A5");
        }

        txtJenisTerpilih.setText(teks);
        txtJenisTerpilih.setTextColor(warna);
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
            Toast.makeText(this, "Aplikasi kamera tidak tersedia",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void bukaGaleri(String tujuan) {
        tujuanFoto = tujuan;

        try {
            galeriPicker.launch(new String[]{"image/*"});
        } catch (Exception e) {
            Toast.makeText(this, "Galeri tidak bisa dibuka",
                    Toast.LENGTH_LONG).show();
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

        String pesan = daftar.size() + " foto ditambahkan"
                + (TUJUAN_UMUM.equals(tujuan) ? " ke lampiran lain" : " ke transaksi ini");
        txtStatus.setText(pesan + ".");
        Toast.makeText(this, pesan, Toast.LENGTH_SHORT).show();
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
        if (fotoForm.isEmpty()) {
            txtFotoForm.setText("Foto bon (opsional): belum ada\n"
                    + "Transaksi tanpa bon tetap bisa disimpan.");
        } else {
            txtFotoForm.setText("Foto bon terlampir: " + teksJumlahFoto(fotoForm));
        }

        findViewById(R.id.btnFotoHapusForm).setEnabled(!fotoForm.isEmpty());
    }

    private void lepasFotoForm() {
        if (fotoForm.isEmpty()) return;

        fotoForm.clear();
        perbaruiFotoForm();
        simpanDraf();

        Toast.makeText(this, "Foto dilepas dari transaksi ini",
                Toast.LENGTH_SHORT).show();
    }

    private void perbaruiJumlahFoto() {
        txtJumlahFoto.setText("Lampiran lain: " + teksJumlahFoto(fotoUmum));
        perbaruiInfoFile();
    }

    private void konfirmasiHapusFotoUmum() {
        if (fotoUmum.isEmpty()) {
            Toast.makeText(this, "Belum ada lampiran lain", Toast.LENGTH_SHORT).show();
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
            editPurchaseDate.setError("Tanggal pembelian wajib diisi");
            return false;
        }

        if (uraian.isEmpty()) {
            editUraian.setError("Uraian wajib diisi");
            return false;
        }

        if (!(nominal > 0)) {
            editNominal.setError("Masukkan nominal lebih besar dari nol");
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
            transaksiList.set(editIndex, transaksi);
        } else {
            transaksiList.add(transaksi);
        }

        keluarModeEdit(false);
        kosongkanFormTransaksi();
        perbaruiRekap();
        simpanDraf();

        String pesan = modeEdit ? "Transaksi diperbarui" : "Transaksi berhasil ditambahkan";
        int sisa = kap - jumlahJenis(jenisTerpilih, -1);
        if (sisa > 0 && sisa <= 3) {
            pesan += ". Sisa " + sisa + " baris " + jenisTerpilih;
        }

        Toast.makeText(this, pesan, Toast.LENGTH_SHORT).show();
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

        btnTambahTransaksi.setText("✓  Simpan Perubahan");
        btnBatalEdit.setVisibility(View.VISIBLE);
        txtStatus.setText("Mengedit transaksi no. " + (index + 1));

        // Fokus ke form agar layar otomatis menggulir ke atas.
        editUraian.requestFocus();
        editUraian.setSelection(editUraian.getText().length());

        perbaruiRekap();
    }

    /** @param kosongkanForm true jika isian form ikut dibersihkan. */
    private void keluarModeEdit(boolean kosongkanForm) {
        boolean tadinyaEdit = editIndex >= 0;
        editIndex = -1;

        btnTambahTransaksi.setText("＋  Tambah Transaksi");
        btnBatalEdit.setVisibility(View.GONE);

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

                    Toast.makeText(this, "Transaksi dihapus",
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // =====================================================================
    // Rekap, ringkasan visual (FITUR 11), filter & urutan (FITUR 10)
    // =====================================================================

    private void aturFilterDanUrutan() {
        ArrayAdapter<String> filter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, PILIHAN_FILTER);
        filter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerFilter.setAdapter(filter);

        ArrayAdapter<String> urut = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, PILIHAN_URUT);
        urut.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerUrut.setAdapter(urut);

        AdapterView.OnItemSelectedListener listener = new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                tampilkanDaftarTransaksi();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        };

        spinnerFilter.setOnItemSelectedListener(listener);
        spinnerUrut.setOnItemSelectedListener(listener);
    }

    private void perbaruiRekap() {
        double totalMaterial = totalDari(transaksiList, "Material");
        double totalJasa = totalDari(transaksiList, "Jasa");
        double totalOperasional = totalDari(transaksiList, "Operasional");
        double total = totalMaterial + totalJasa + totalOperasional;

        double kas = ambilKas();
        double saldo = kas - total;

        ringkasanView.setData(totalMaterial, totalJasa, totalOperasional, kas);
        txtTotalSemua.setText("TOTAL: " + formatRupiah(total));

        txtSaldo.setText("Kas: " + formatRupiah(kas)
                + "\nSaldo: " + formatRupiah(saldo)
                + (saldo < 0 ? "  (kurang)" : ""));
        txtSaldo.setTextColor(saldo < 0
                ? Color.parseColor("#B3261E")
                : Color.parseColor("#6741A5"));

        perbaruiInfoJenis();
        perbaruiBadgeRekap();
        perbaruiInfoFile();
        tampilkanDaftarTransaksi();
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
        int filter = spinnerFilter.getSelectedItemPosition();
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
        // Anak pertama adalah txtDaftarTransaksi (keterangan),
        // sisanya baris transaksi yang dibuat ulang setiap kali.
        int jumlahAnak = listTransaksi.getChildCount();
        if (jumlahAnak > 1) {
            listTransaksi.removeViews(1, jumlahAnak - 1);
        }

        if (transaksiList.isEmpty()) {
            txtDaftarTransaksi.setText("Belum ada transaksi.");
            return;
        }

        List<Integer> indeks = indeksTampil();

        if (indeks.isEmpty()) {
            txtDaftarTransaksi.setText("Tidak ada transaksi yang cocok dengan filter.");
            return;
        }

        String jumlah = indeks.size() == transaksiList.size()
                ? transaksiList.size() + " transaksi"
                : "Menampilkan " + indeks.size() + " dari " + transaksiList.size();

        txtDaftarTransaksi.setText(jumlah + "  •  ketuk untuk edit/hapus");

        TypedValue ripple = new TypedValue();
        getTheme().resolveAttribute(
                android.R.attr.selectableItemBackground, ripple, true);

        int padding = dp(8);

        for (int index : indeks) {
            Transaksi t = transaksiList.get(index);

            View garis = new View(this);
            garis.setBackgroundColor(Color.parseColor("#E8E2EF"));
            listTransaksi.addView(garis, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

            String bon = t.foto.isEmpty() ? "tanpa bon" : "bon: " + t.foto.size() + " foto";

            TextView baris = new TextView(this);
            baris.setText((index + 1) + ". " + t.jenis + " - " + t.kategori + "\n"
                    + t.tanggal + " | " + t.uraian + "\n"
                    + formatRupiah(t.nominal) + "   •   " + bon);
            baris.setTextColor(Color.parseColor("#6640A4"));
            baris.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            baris.setLineSpacing(dp(3), 1f);
            baris.setPadding(padding, padding, padding, padding);
            baris.setBackgroundResource(ripple.resourceId);
            baris.setClickable(true);
            baris.setFocusable(true);
            baris.setOnClickListener(v -> tampilkanMenuTransaksi(index));

            // Tandai baris yang sedang diedit.
            if (index == editIndex) {
                baris.setBackgroundColor(Color.parseColor("#F0EAFB"));
                baris.setTypeface(baris.getTypeface(), Typeface.BOLD);
            }

            listTransaksi.addView(baris, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
        }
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
        boolean belumAdaFile = fileAktifUri.isEmpty();

        if (belumAdaFile) {
            txtFileAktif.setText("File baru, belum pernah disimpan");
        } else {
            txtFileAktif.setText("File dibuka: " + fileAktifNama + "\n"
                    + (adaPerubahan()
                    ? "●  Ada perubahan yang belum disimpan"
                    : "✓  Semua perubahan sudah tersimpan"));
        }

        btnBagikan.setVisibility(belumAdaFile ? View.GONE : View.VISIBLE);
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

        for (int id : new int[]{R.id.btnReopenExcel, R.id.btnRiwayat, R.id.btnSimpan,
                R.id.btnSimpanSebagai, R.id.btnBagikan, R.id.btnMulaiBaru}) {
            findViewById(id).setEnabled(bebas);
        }

        if (dialogPekerjaan != null) {
            dialogPekerjaan.dismiss();
            dialogPekerjaan = null;
        }

        if (!bebas) txtStatus.setText(pekerjaan);

        // Saat file dibuka, isian di layar akan diganti. Kunci dulu supaya
        // tidak ada yang mengetik data yang kemudian tertimpa.
        if (pekerjaanMengunci) {
            dialogPekerjaan = new AlertDialog.Builder(this)
                    .setMessage(pekerjaan)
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
            Toast.makeText(this, "Berhasil membuka " + transaksiList.size() + " transaksi",
                    Toast.LENGTH_LONG).show();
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

        boolean proyekKosong = editProject.getText().toString().trim().isEmpty();
        boolean picKosong = editPIC.getText().toString().trim().isEmpty();
        boolean tanggalKosong = editReimburseDate.getText().toString().trim().isEmpty();

        if (proyekKosong || picKosong || tanggalKosong) {
            // Kolom ini ada di tab Input, jadi pindahkan dulu agar terlihat.
            pindahHalaman(R.id.nav_input);

            if (proyekKosong) {
                editProject.setError("Nama proyek wajib diisi");
                editProject.requestFocus();
            } else if (picKosong) {
                editPIC.setError("PIC wajib diisi");
                editPIC.requestFocus();
            } else {
                editReimburseDate.setError("Tanggal reimburse wajib diisi");
            }

            Toast.makeText(this, "Lengkapi data aktivitas terlebih dahulu",
                    Toast.LENGTH_LONG).show();
            return;
        }

        if (editIndex >= 0) {
            pindahHalaman(R.id.nav_input);
            Toast.makeText(this,
                    "Simpan atau batalkan edit transaksi terlebih dahulu",
                    Toast.LENGTH_LONG).show();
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

        // Snapshot agar data yang disimpan konsisten.
        final String proyek = editProject.getText().toString().trim();
        final String pic = editPIC.getText().toString().trim();
        final String tanggal = editReimburseDate.getText().toString().trim();
        final double kas = ambilKas();
        final List<Transaksi> transaksi = new ArrayList<>();
        for (Transaksi t : transaksiList) transaksi.add(t.salin());
        final List<String> umum = new ArrayList<>(fotoUmum);
        final Map<String, Map<String, Object>> sel = selLain;
        final String isi = sidikIsi();
        final String perusahaan = pengaturan.namaPerusahaan();

        mulaiPekerjaan("Sedang menyimpan file Excel...", false);

        executor.execute(() -> {
            File hasil = new File(getCacheDir(), "simpan_tmp.xlsx");

            try {
                // Susun foto dengan urutan yang sama seperti penomoran Rincian.
                List<ExcelHelper.Gambar> gambar = new ArrayList<>();
                List<String> fotoHilang = new ArrayList<>();
                Map<Transaksi, String> keterangan =
                        susunFoto(transaksi, umum, gambar, fotoHilang);

                if (!fotoHilang.isEmpty() && !p.tanpaFotoHilang) {
                    throw new FotoTidakTerbaca(fotoHilang);
                }

                // Hanya isi sel input. Sel total & saldo (H15-H18, H22)
                // dibiarkan berupa rumus template.
                Map<String, Object> resume = new LinkedHashMap<>();
                Map<String, Object> rincian = new LinkedHashMap<>();
                if (sel.containsKey("Resume")) resume.putAll(sel.get("Resume"));
                if (sel.containsKey("Rincian")) rincian.putAll(sel.get("Rincian"));

                resume.put("G10", proyek);
                resume.put("G11", tanggal);
                resume.put("G12", pic);
                resume.put("H20", kas);
                rincian.putAll(buatDataRincian(transaksi, keterangan));

                // Judul dokumen mengikuti nama perusahaan di Pengaturan.
                if (!perusahaan.isEmpty()) {
                    resume.put("E3", perusahaan + "\nREIMBURSEMENT");
                    rincian.put("A2", perusahaan + "\nRINCIAN PENGELUARAN");
                }

                Map<String, Map<String, Object>> semua = new LinkedHashMap<>();
                semua.put("Resume", resume);
                semua.put("Rincian", rincian);

                // Buat dan periksa di memori aplikasi dulu. File tujuan baru
                // disentuh setelah hasilnya pasti benar.
                try (InputStream template = getAssets().open("TEMPLATE.xlsx");
                     OutputStream output = new FileOutputStream(hasil)) {
                    ExcelHelper.writeWorkbook(template, output, semua, gambar);
                }
                gambar.clear();

                try (InputStream periksa = new FileInputStream(hasil)) {
                    String terbaca = ExcelHelper.readCell(periksa, "Resume", "G10");
                    if (!proyek.equals(terbaca)) {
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
                for (Transaksi t : transaksi) total += t.nominal;
                riwayat.tambah(new RiwayatEkspor.Item(
                        nama, uri.toString(), proyek, tanggal,
                        total, transaksi.size(), System.currentTimeMillis()));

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

    /**
     * Mengumpulkan semua foto beserta keterangannya.
     *
     * @return keterangan bon tiap transaksi untuk kolom F sheet Rincian.
     */
    private Map<Transaksi, String> susunFoto(
            List<Transaksi> transaksi, List<String> umum,
            List<ExcelHelper.Gambar> gambar, List<String> fotoHilang) {

        Map<Transaksi, String> keterangan = new IdentityHashMap<>();

        for (String jenis : new String[]{"Material", "Jasa", "Operasional"}) {
            int nomorTransaksi = 0;

            for (Transaksi t : transaksi) {
                if (!t.jenis.equals(jenis)) continue;
                nomorTransaksi++;

                List<String> nomor = new ArrayList<>();
                for (String nama : t.foto) {
                    if (tambahGambar(gambar, nama, "Bon " + jenis + " no. " + nomorTransaksi
                            + " | " + t.uraian + " | " + formatRupiah(t.nominal))) {
                        nomor.add(String.valueOf(gambar.size()));
                    } else {
                        fotoHilang.add(jenis + " - " + t.uraian);
                    }
                }

                keterangan.put(t, nomor.isEmpty()
                        ? "Tanpa bon" : "Bon: lampiran " + gabung(nomor));
            }
        }

        for (String nama : umum) {
            if (!tambahGambar(gambar, nama, "Lampiran lain")) fotoHilang.add("Lampiran lain");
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

        if (p.lanjutan != null) {
            Toast.makeText(this, "Tersimpan: " + nama, Toast.LENGTH_SHORT).show();
            p.lanjutan.jalankan(this);
        } else if (p.tujuan != null) {
            Toast.makeText(this, "Perubahan disimpan ke " + nama, Toast.LENGTH_LONG).show();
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
            Toast.makeText(this, "Tidak ada aplikasi untuk membagikan file",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void tampilkanRiwayat() {
        List<RiwayatEkspor.Item> daftar = riwayat.muat();

        if (daftar.isEmpty()) {
            Toast.makeText(this, "Belum ada riwayat file", Toast.LENGTH_SHORT).show();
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
                                Toast.makeText(this,
                                        "Dihapus dari riwayat (file Excel tetap ada)",
                                        Toast.LENGTH_SHORT).show();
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
                btnTambahTransaksi.setText("✓  Simpan Perubahan");
                btnBatalEdit.setVisibility(View.VISIBLE);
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
                        Toast.makeText(this, "Detail error disalin",
                                Toast.LENGTH_SHORT).show();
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
