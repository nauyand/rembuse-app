package com.etdah.rembuseapps.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.util.LruCache;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Memuat foto bon berukuran kecil di latar belakang, supaya gulir tetap lancar. */
public final class GambarKecil {

    public interface Penerima {
        void gambar(Bitmap b);
    }

    private static final int UKURAN = 192;

    private static final LruCache<String, Bitmap> SIMPANAN =
            new LruCache<String, Bitmap>(12 * 1024 * 1024) {
                @Override
                protected int sizeOf(String key, Bitmap value) {
                    return value.getByteCount();
                }
            };

    private static final ExecutorService PEKERJA = Executors.newSingleThreadExecutor(r ->
            new Thread(() -> {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                r.run();
            }, "gambar-kecil"));

    private static final Handler LAYAR = new Handler(Looper.getMainLooper());

    private GambarKecil() {
    }

    static Bitmap yangSudahAda(File file) {
        return SIMPANAN.get(file.getName());
    }

    /** Hasilnya dikirim ke main thread; tidak ada jawaban jika file gagal dibaca. */
    public static void muat(File file, Penerima penerima) {
        Bitmap ada = yangSudahAda(file);
        if (ada != null) {
            penerima.gambar(ada);
            return;
        }
        PEKERJA.execute(() -> {
            Bitmap b = SIMPANAN.get(file.getName());
            if (b == null) b = baca(file);
            if (b == null) return;
            SIMPANAN.put(file.getName(), b);
            Bitmap hasil = b;
            LAYAR.post(() -> penerima.gambar(hasil));
        });
    }

    private static Bitmap baca(File file) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), o);
            if (o.outWidth <= 0 || o.outHeight <= 0) return null;

            int sisi = Math.min(o.outWidth, o.outHeight);
            o.inJustDecodeBounds = false;
            o.inSampleSize = 1;
            while (sisi / (o.inSampleSize * 2) >= UKURAN) o.inSampleSize *= 2;

            Bitmap b = BitmapFactory.decodeFile(file.getPath(), o);
            if (b == null) return null;

            // Potong jadi persegi di bagian tengah.
            int s = Math.min(b.getWidth(), b.getHeight());
            Bitmap kotak = Bitmap.createBitmap(b,
                    (b.getWidth() - s) / 2, (b.getHeight() - s) / 2, s, s);
            if (s <= UKURAN) return kotak;
            return Bitmap.createScaledBitmap(kotak, UKURAN, UKURAN, true);
        } catch (Throwable t) {
            return null;
        }
    }
}
