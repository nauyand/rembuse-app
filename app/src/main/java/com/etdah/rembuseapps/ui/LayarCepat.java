package com.etdah.rembuseapps.ui;

import android.app.Activity;
import android.os.Build;
import android.view.Display;
import android.view.Window;
import android.view.WindowManager;

/**
 * Meminta layar berjalan di kecepatan tertingginya (90/120/144 Hz).
 *
 * Tanpa permintaan ini banyak HP menahan aplikasi di 60 Hz walaupun layarnya
 * mampu lebih. Mode hemat baterai dan pengaturan HP tetap bisa membatasinya.
 */
public final class LayarCepat {

    private LayarCepat() {
    }

    @SuppressWarnings("deprecation")
    private static Display layar(Activity a) {
        return a.getWindowManager().getDefaultDisplay();
    }

    /** Mode tercepat dengan resolusi yang sama seperti sekarang. */
    static Display.Mode tercepat(Display.Mode kini, Display.Mode[] semua) {
        Display.Mode terbaik = kini;
        for (Display.Mode m : semua) {
            if (m.getPhysicalWidth() == kini.getPhysicalWidth()
                    && m.getPhysicalHeight() == kini.getPhysicalHeight()
                    && m.getRefreshRate() > terbaik.getRefreshRate() + 0.5f) {
                terbaik = m;
            }
        }
        return terbaik;
    }

    public static void minta(Activity a) {
        Display layar = layar(a);
        if (layar == null) return;

        Window w = a.getWindow();
        Display.Mode mode = tercepat(layar.getMode(), layar.getSupportedModes());
        WindowManager.LayoutParams p = w.getAttributes();
        if (p.preferredDisplayModeId != mode.getModeId()) {
            p.preferredDisplayModeId = mode.getModeId();
            w.setAttributes(p);
        }

        if (Build.VERSION.SDK_INT >= 35) {
            // Android 15+: jangan turunkan kecepatan demi baterai saat bergerak.
            w.setFrameRateBoostOnTouchEnabled(true);
            w.setFrameRatePowerSavingsBalanced(false);
        }
    }

    /** Kecepatan layar saat ini, dalam Hz. */
    public static int sekarang(Activity a) {
        Display layar = layar(a);
        return layar == null ? 60 : Math.round(layar.getRefreshRate());
    }

    /** Kecepatan tertinggi yang didukung layar, dalam Hz. */
    public static int maksimal(Activity a) {
        Display layar = layar(a);
        return layar == null ? 60 : Math.round(
                tercepat(layar.getMode(), layar.getSupportedModes()).getRefreshRate());
    }
}
