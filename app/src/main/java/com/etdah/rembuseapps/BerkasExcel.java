package com.etdah.rembuseapps;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.util.Log;

import androidx.annotation.RequiresApi;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;

/**
 * Menulis file Excel ke penyimpanan HP: membuat file baru (Simpan Sebagai)
 * atau menimpa file yang sudah ada (Simpan) tanpa berisiko merusaknya.
 */
public final class BerkasExcel {

    private static final String TAG = "REMBUSE";

    /** Folder hasil simpan di memori HP. */
    public static final String FOLDER = "Documents/Rembuse/";

    public static final String MIME_XLSX =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    /** File tujuan sudah diubah aplikasi lain sejak terakhir dibuka/disimpan. */
    public static class BerubahDiLuar extends Exception {
        BerubahDiLuar() {
            super("File sudah diubah di luar aplikasi.");
        }
    }

    /** File tujuan sudah dihapus, dipindah, atau hanya boleh dibaca. */
    public static class TidakBisaDitimpa extends Exception {
        /** false jika isi lama terlanjur berubah dan gagal dikembalikan. */
        public final boolean isiLamaUtuh;

        TidakBisaDitimpa(Throwable sebab, boolean isiLamaUtuh) {
            super("File tidak bisa ditimpa.", sebab);
            this.isiLamaUtuh = isiLamaUtuh;
        }
    }

    private BerkasExcel() {
    }

    // =====================================================================
    // Simpan: menimpa file yang sudah ada
    // =====================================================================

    /**
     * Mengganti isi file di {@code tujuan} dengan {@code baru}.
     *
     * Isi lama dicadangkan dulu. Jika penulisan gagal di tengah jalan,
     * isi lama dikembalikan.
     *
     * @param sidikTerakhir sidik isi file saat terakhir dibuka/disimpan, atau
     *                      null untuk menimpa tanpa memeriksa perubahan.
     */
    public static void timpa(ContentResolver resolver, Uri tujuan, File baru,
                             File cadangan, String sidikTerakhir) throws Exception {
        try {
            try {
                salin(resolver.openInputStream(tujuan), cadangan);
            } catch (Exception e) {
                throw new TidakBisaDitimpa(e, true);
            }

            if (sidikTerakhir != null && !sidikTerakhir.equals(sidik(cadangan))) {
                throw new BerubahDiLuar();
            }

            try {
                tulisKe(resolver, tujuan, baru);
            } catch (Exception e) {
                throw new TidakBisaDitimpa(e, kembalikan(resolver, tujuan, cadangan));
            }
        } finally {
            cadangan.delete();
        }
    }

    private static boolean kembalikan(ContentResolver resolver, Uri tujuan, File cadangan) {
        try {
            // Izin ditolak sebelum apa pun tertulis: isi lama masih utuh.
            if (sidik(resolver.openInputStream(tujuan)).equals(sidik(cadangan))) return true;
            tulisKe(resolver, tujuan, cadangan);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Isi lama tidak bisa dikembalikan", e);
            return false;
        }
    }

    /** Menulis lalu membaca ulang untuk memastikan isinya benar-benar masuk. */
    public static void tulisKe(ContentResolver resolver, Uri tujuan, File sumber)
            throws Exception {

        // "wt" = kosongkan dulu. Mode "w" saja menyisakan ekor file lama
        // (Android 10+) kalau isi barunya lebih pendek, dan file jadi rusak.
        try (InputStream input = new FileInputStream(sumber);
             OutputStream output = resolver.openOutputStream(tujuan, "wt")) {
            if (output == null) throw new Exception("File tujuan tidak bisa ditulis.");
            alirkan(input, output);
        }

        if (!sidik(sumber).equals(sidik(resolver.openInputStream(tujuan)))) {
            throw new Exception("Isi file tidak sama setelah ditulis.");
        }
    }

    // =====================================================================
    // Simpan Sebagai: membuat file baru di Documents/Rembuse
    // =====================================================================

    /**
     * Membuat file baru. Android bisa menambah " (1)" jika namanya sudah
     * dipakai, jadi nama sebenarnya harus dibaca dengan {@link #nama}.
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    public static Uri buat(ContentResolver resolver, String namaFile, File isi)
            throws Exception {

        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, namaFile);
        values.put(MediaStore.MediaColumns.MIME_TYPE, MIME_XLSX);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, FOLDER);
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);

        Uri uri = resolver.insert(koleksi(), values);
        if (uri == null) throw new Exception("Gagal membuat file Excel.");

        try {
            tulisKe(resolver, uri, isi);

            ContentValues terbit = new ContentValues();
            terbit.put(MediaStore.MediaColumns.IS_PENDING, 0);
            resolver.update(uri, terbit, null, null);
            return uri;
        } catch (Exception e) {
            try {
                resolver.delete(uri, null, null);
            } catch (Exception ignored) {
                // Abaikan.
            }
            throw e;
        }
    }

    /** File buatan aplikasi di Documents/Rembuse dengan nama ini, atau null. */
    @RequiresApi(Build.VERSION_CODES.Q)
    public static Uri cari(ContentResolver resolver, String namaFile) {
        try (Cursor cursor = resolver.query(
                koleksi(),
                new String[]{MediaStore.MediaColumns._ID},
                MediaStore.MediaColumns.RELATIVE_PATH + "=? AND "
                        + MediaStore.MediaColumns.DISPLAY_NAME + "=?",
                new String[]{FOLDER, namaFile},
                null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return ContentUris.withAppendedId(koleksi(), cursor.getLong(0));
            }
        } catch (Exception e) {
            Log.w(TAG, "Gagal mencari file " + namaFile, e);
        }
        return null;
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private static Uri koleksi() {
        return MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
    }

    /** Nama file yang sebenarnya dipakai, atau {@code cadangan} jika tidak diketahui. */
    public static String nama(ContentResolver resolver, Uri uri, String cadangan) {
        try (Cursor cursor = resolver.query(
                uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                String nama = cursor.getString(0);
                if (nama != null && !nama.isEmpty()) return nama;
            }
        } catch (Exception e) {
            Log.w(TAG, "Nama file tidak terbaca: " + uri, e);
        }
        return cadangan;
    }

    /** Membersihkan nama ketikan pengguna dan memastikan berakhiran .xlsx. */
    public static String rapikanNama(String nama) {
        String bersih = nama.trim()
                .replaceAll("(?i)\\.xlsx$", "")
                .replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_")
                .replaceAll("^[. ]+|[. ]+$", "");
        if (bersih.length() > 100) bersih = bersih.substring(0, 100).trim();
        return bersih.isEmpty() ? "" : bersih + ".xlsx";
    }

    // =====================================================================
    // Sidik isi file (SHA-256)
    // =====================================================================

    public static String sidik(File file) throws Exception {
        return sidik(new FileInputStream(file));
    }

    /** Stream ditutup setelah dibaca. */
    public static String sidik(InputStream sumber) throws Exception {
        if (sumber == null) throw new Exception("File tidak bisa dibaca.");

        try (InputStream input = sumber) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            int jumlah;
            while ((jumlah = input.read(buffer)) != -1) digest.update(buffer, 0, jumlah);

            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16))
                        .append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        }
    }

    /** Menyalin stream ke file. Stream ditutup setelah disalin. */
    public static void salin(InputStream sumber, File tujuan) throws Exception {
        if (sumber == null) throw new Exception("File tidak bisa dibaca.");

        try (InputStream input = sumber;
             OutputStream output = new FileOutputStream(tujuan)) {
            alirkan(input, output);
        }
    }

    private static void alirkan(InputStream input, OutputStream output) throws Exception {
        byte[] buffer = new byte[8192];
        int jumlah;
        while ((jumlah = input.read(buffer)) != -1) output.write(buffer, 0, jumlah);
        output.flush();
    }
}
