# Rembuse Apps

Aplikasi Android untuk mencatat **reimbursement** (penggantian biaya) proyek: catat transaksi, foto bon, lihat rekap, lalu ekspor ke **file Excel** siap kirim berdasarkan template perusahaan.

## Fitur

- **Input transaksi** dengan tiga jenis pengeluaran: **Material**, **Jasa**, dan **Operasional**, beserta kategori, tanggal, uraian, dan nominal (format ribuan otomatis, mis. `150000` → `150.000`).
- **Foto bon** per transaksi dari kamera atau galeri, dikompres otomatis (sisi terpanjang 1600 px, JPEG kualitas 80) agar file Excel tetap kecil. Ada juga slot **lampiran lain** yang tidak terkait transaksi tertentu.
- **Rekap**: daftar transaksi dengan filter & urutan, ringkasan visual porsi tiap jenis, dan pemakaian kas.
- **Edit / hapus** transaksi.
- **Ekspor Excel** dari `TEMPLATE.xlsx`: sheet *Resume*, *Rincian*, dan foto bon di sheet *Lampiran*. File disimpan di `Documents/Rembuse/` dan bisa langsung dibagikan.
- **Buka ulang file Excel** hasil ekspor untuk melanjutkan atau merevisi data (foto ikut dipulihkan).
- **Riwayat ekspor** (50 file terakhir).
- **Pengaturan**: nama perusahaan, PIC default, kas default, dan daftar kategori.
- **Draf otomatis**: data tidak hilang saat layar diputar atau aplikasi ditutup.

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

## Struktur Kode

```
app/src/main/
├── assets/TEMPLATE.xlsx          # Template Excel reimbursement
├── java/com/etdah/rembuseapps/
│   ├── MainActivity.java         # Layar utama: tab Input, Rekap, File
│   ├── ExcelHelper.java          # Baca & tulis Excel (Apache POI)
│   ├── FotoHelper.java           # Kompres & perbaiki rotasi foto bon
│   ├── Pengaturan.java           # Pengaturan (SharedPreferences)
│   ├── RiwayatEkspor.java        # Riwayat file yang diekspor
│   └── RingkasanView.java        # Grafik batang ringkasan
└── res/                          # Layout, menu, drawable, tema
```

## Library

- AndroidX AppCompat, Core, ConstraintLayout
- Material Components
- [Apache POI](https://poi.apache.org/) `poi-ooxml` 5.4.1 — untuk membaca/menulis `.xlsx`

## Mengganti Template

Template ada di `app/src/main/assets/TEMPLATE.xlsx`. Jika tata letak sel diubah, sesuaikan juga alamat sel yang diisi di `MainActivity.java` (bagian ekspor Excel) dan kapasitas baris di fungsi `kapasitas()`.
