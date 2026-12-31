# Rembuse Apps

Aplikasi Android untuk mencatat **reimbursement** (penggantian biaya) proyek: catat transaksi, foto bon, lihat rekap, lalu ekspor ke **file Excel** siap kirim berdasarkan template perusahaan.

## Fitur

- **Input transaksi** dengan tiga jenis pengeluaran: **Material**, **Jasa**, dan **Operasional**, beserta kategori, tanggal, uraian, dan nominal (format ribuan otomatis, mis. `150000` → `150.000`).
- **Foto bon** per transaksi dari kamera atau galeri, dikompres otomatis (sisi terpanjang 1600 px, JPEG kualitas 80) agar file Excel tetap kecil. Ada juga slot **lampiran lain** yang tidak terkait transaksi tertentu.
- **Rekap**: daftar transaksi dengan filter & urutan, ringkasan visual porsi tiap jenis, dan pemakaian kas.
- **Edit / hapus** transaksi.
- **Simpan ke Excel** dari `TEMPLATE.xlsx`: sheet *Resume*, *Rincian*, dan foto bon di sheet *Lampiran*. File bisa langsung dibagikan.
  - **Simpan** memperbarui file yang sedang dibuka, tanpa membuat file baru.
  - **Simpan Sebagai File Baru** membuat file lain di `Documents/Rembuse/`; file lama tidak berubah.
- **Buka file Excel** yang pernah disimpan untuk menambah atau merevisi data, lalu **Simpan** ke file yang sama (foto ikut dipulihkan).
- **Preview** isi Excel per sheet (*Resume*, *Rincian*, *Lampiran*) sebelum disimpan.
- **Cara pakai**: panduan enam langkah bergambar, muncul sekali saat baru dipasang dan bisa dibuka lagi lewat tombol tanda tanya.
- **Riwayat file** (50 file terakhir).
- **Pengaturan**: nama perusahaan, PIC default, kas default, dan daftar kategori.
- **Draf otomatis**: data tidak hilang saat layar diputar atau aplikasi ditutup.

## Menimpa File dengan Aman

Saat **Simpan** ditekan, aplikasi:

- memberi tahu dulu jika file sudah diubah di luar aplikasi (misalnya di Excel) sejak terakhir dibuka;
- mengembalikan isi lama jika penulisan gagal di tengah jalan;
- menawarkan **Simpan Sebagai** jika file sudah dihapus atau hanya boleh dibaca.

File selalu disusun ulang dari template. Isi sel yang diketik manual di Excel di luar baris transaksi (misalnya *No. ref*) ikut dipertahankan. Yang tidak bisa dipertahankan, seperti sheet tambahan, rumus sendiri, atau catatan di kolom Keterangan, ditampilkan dulu dan baru hilang jika Anda memilih **Timpa**.

## Kelancaran Layar

- Aplikasi meminta kecepatan layar tertinggi yang didukung HP (90/120/144 Hz). Mode hemat baterai dan pengaturan HP tetap bisa membatasinya.
- Efek kacanya digambar sekali lalu dipakai ulang, jadi tidak ada blur yang dihitung saat menggulir.
- Kecepatan sebenarnya bisa dilihat lewat **Pengaturan → Tampilkan angka FPS**.

## Kapasitas Template

Jumlah baris yang tersedia di template Excel untuk tiap jenis:

| Jenis | Kapasitas | Baris di sheet Rincian |
|---|---|---|
| Material | 29 | 9–37 |
| Jasa | 7 | 43–49 |
| Operasional | 63 | 55–117 |

Aplikasi akan memberi peringatan jika jumlah transaksi melebihi kapasitas.

## Persyaratan

- Android **8.0 (API 26)** atau lebih baru
- Android Studio versi terbaru (proyek memakai AGP 9.x, `compileSdk`/`targetSdk` 37)
- JDK 17 atau lebih baru untuk menjalankan Gradle

## Build

```bash
git clone https://github.com/nauyand/rembuseapps.git
```

```bash
cd rembuseapps
```

```bash
./gradlew assembleDebug
```

APK hasil build ada di `app/build/outputs/apk/debug/`. Bisa juga dibuka langsung di Android Studio lalu jalankan ke perangkat/emulator.

## Tes

```bash
./gradlew testDebugUnitTest
```

Tes di `app/src/test` menjalankan alur lengkap lewat tombol di layar (foto bon, buka file, Simpan, Simpan Sebagai) dengan Robolectric, tanpa perlu HP atau emulator.

## Struktur Kode

```
app/src/main/
├── assets/TEMPLATE.xlsx          # Template Excel reimbursement
├── java/com/etdah/rembuseapps/
│   ├── MainActivity.java         # Layar utama: tab Input, Rekap, File
│   ├── ExcelHelper.java          # Baca & tulis Excel (Apache POI)
│   ├── BerkasExcel.java          # Simpan / timpa file di penyimpanan HP
│   ├── FotoHelper.java           # Kompres & perbaiki rotasi foto bon
│   ├── Pengaturan.java           # Pengaturan (SharedPreferences)
│   ├── RiwayatEkspor.java        # Riwayat file yang disimpan
│   ├── Pratinjau.java            # Isi sheet untuk layar Preview
│   ├── ui/                       # Komponen kaca, animasi, Preview, Cara pakai
└── res/                          # Layout, menu, drawable, tema
```

## Library

- AndroidX AppCompat, Core, ConstraintLayout
- Material Components
- Huruf [Plus Jakarta Sans](https://github.com/tokotype/PlusJakartaSans) (lisensi OFL, ada di `assets/lisensi/`)
- [Apache POI](https://poi.apache.org/) `poi-ooxml` 5.4.1 — untuk membaca/menulis `.xlsx`

## Mengganti Template

Template ada di `app/src/main/assets/TEMPLATE.xlsx`. Jika tata letak sel diubah, sesuaikan juga alamat sel yang diisi di `MainActivity.java` (`susunSel()` dan `buatDataRincian()`), kapasitas baris di `kapasitas()`, dan alamat sel yang dibaca di `ExcelHelper.java` dan `Pratinjau.java`.
