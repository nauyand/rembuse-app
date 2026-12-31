package com.etdah.rembuseapps;

import android.content.ContentProvider;
import android.content.ContentUris;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;

/**
 * Pengganti penyimpanan HP (MediaStore / aplikasi File) untuk tes.
 * Meniru penamaan Android: nama yang sudah dipakai ditambah " (1)".
 */
public class PenyimpananPalsu extends ContentProvider {

    static class Berkas {
        String nama;
        File isi;
        boolean hanyaBaca;

        /** Jika diisi, file baru bisa dibaca setelah latch ini dibuka. */
        CountDownLatch tunggu;

        /** Jumlah penulisan berikutnya yang gagal setelah file dikosongkan. */
        int gagalTulis;
    }

    final Map<Long, Berkas> daftar = new TreeMap<>();
    private long nomor = 0;

    @Override
    public boolean onCreate() {
        return true;
    }

    synchronized Berkas taruh(String nama) throws Exception {
        Berkas b = new Berkas();
        b.nama = nama;
        b.isi = File.createTempFile("palsu", ".bin");
        daftar.put(++nomor, b);
        return b;
    }

    Uri uri(Berkas dicari) {
        for (Map.Entry<Long, Berkas> e : daftar.entrySet()) {
            if (e.getValue() == dicari) {
                return Uri.parse("content://dokumen/file/" + e.getKey());
            }
        }
        throw new IllegalArgumentException();
    }

    private Berkas cari(Uri uri) throws FileNotFoundException {
        Berkas b = daftar.get(ContentUris.parseId(uri));
        if (b == null) throw new FileNotFoundException(uri.toString());
        return b;
    }

    private boolean namaDipakai(String nama) {
        for (Berkas b : daftar.values()) if (b.nama.equals(nama)) return true;
        return false;
    }

    @Override
    public synchronized Uri insert(Uri uri, ContentValues values) {
        String diminta = values.getAsString(MediaStore.MediaColumns.DISPLAY_NAME);
        String dasar = diminta.replaceAll("\\.xlsx$", "");
        String nama = diminta;
        for (int i = 1; namaDipakai(nama); i++) nama = dasar + " (" + i + ").xlsx";
        try {
            taruh(nama);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return ContentUris.withAppendedId(uri, nomor);
    }

    @Override
    public synchronized Cursor query(Uri uri, String[] projection, String selection,
                                     String[] args, String sort) {
        MatrixCursor cursor = new MatrixCursor(projection);
        boolean satu = uri.getLastPathSegment().matches("\\d+");

        for (Map.Entry<Long, Berkas> e : daftar.entrySet()) {
            boolean cocok = satu
                    ? e.getKey() == ContentUris.parseId(uri)
                    : args != null && e.getValue().nama.equals(args[args.length - 1]);
            if (!cocok) continue;

            MatrixCursor.RowBuilder baris = cursor.newRow();
            for (String kolom : projection) {
                baris.add(kolom.equals("_id") ? e.getKey() : e.getValue().nama);
            }
        }
        return cursor;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        Berkas b = cari(uri);

        if (mode.contains("w")) {
            if (b.hanyaBaca) throw new SecurityException("hanya boleh dibaca");
            if (b.gagalTulis > 0) {
                b.gagalTulis--;
                ParcelFileDescriptor.open(b.isi, ParcelFileDescriptor.parseMode("wt"));
                throw new FileNotFoundException("penyimpanan penuh");
            }
        } else if (b.tunggu != null) {
            try {
                b.tunggu.await();
            } catch (InterruptedException e) {
                throw new FileNotFoundException("terputus");
            }
        }
        return ParcelFileDescriptor.open(b.isi, ParcelFileDescriptor.parseMode(mode));
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] args) {
        return 1;
    }

    @Override
    public synchronized int delete(Uri uri, String selection, String[] args) {
        return daftar.remove(ContentUris.parseId(uri)) == null ? 0 : 1;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }
}
