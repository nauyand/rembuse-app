package com.etdah.rembuseapps.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import com.etdah.rembuseapps.R;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Animasi layar. Semuanya hanya mengubah posisi, skala, dan pudar, yang
 * dikerjakan kartu grafis tanpa mengatur ulang tata letak tiap frame.
 *
 * Jika pengguna mematikan animasi di pengaturan HP, Android membuat semua
 * durasi di sini menjadi nol sehingga layar langsung ke keadaan akhir.
 */
public final class Gerak {

    private Gerak() {
    }

    // =====================================================================
    // Pindah halaman
    // =====================================================================

    /**
     * Halaman lama bergeser keluar, halaman baru masuk dari arah yang dituju.
     *
     * @param arah 1 jika menuju kanan, -1 jika menuju kiri
     */
    public static void gantiHalaman(View keluar, View masuk, int arah) {
        float jauh = Gaya.dp(masuk.getContext(), 56) * arah;

        keluar.animate().cancel();
        masuk.animate().cancel();

        keluar.animate().translationX(-jauh * 0.6f).alpha(0f)
                .setDuration(130).setInterpolator(Gaya.KELUAR).withLayer()
                .setStartDelay(0)
                .withEndAction(() -> {
                    keluar.setVisibility(View.GONE);
                    keluar.setTranslationX(0);
                    keluar.setAlpha(1f);
                }).start();

        masuk.setVisibility(View.VISIBLE);
        masuk.setTranslationX(jauh);
        masuk.setAlpha(0f);
        masuk.animate().translationX(0).alpha(1f)
                .setStartDelay(60)
                .setDuration(320).setInterpolator(Gaya.MASUK).withLayer()
                .withEndAction(null).start();
    }

    /** Layar penuh (Preview, Cara pakai) naik dari bawah. */
    public static void bukaLapisan(View lapisan) {
        lapisan.animate().cancel();
        lapisan.setVisibility(View.VISIBLE);
        lapisan.setAlpha(0f);
        lapisan.setTranslationY(Gaya.dp(lapisan.getContext(), 64));
        lapisan.animate().translationY(0).alpha(1f).setStartDelay(0)
                .setDuration(360).setInterpolator(Gaya.MASUK).withLayer()
                .withEndAction(null).start();
    }

    public static void tutupLapisan(View lapisan, Runnable selesai) {
        lapisan.animate().cancel();
        lapisan.animate().translationY(Gaya.dp(lapisan.getContext(), 48)).alpha(0f)
                .setStartDelay(0).setDuration(180).setInterpolator(Gaya.KELUAR).withLayer()
                .withEndAction(selesai).start();
    }

    /** Menu bawah turun saat papan ketik muncul, dan naik lagi sesudahnya. */
    public static void sembunyikanKeBawah(View v, boolean sembunyi) {
        if (Boolean.valueOf(sembunyi).equals(v.getTag(R.id.navigasiBawah))) return;
        v.setTag(R.id.navigasiBawah, sembunyi);
        v.animate().cancel();
        if (!v.isLaidOut()) {
            v.setVisibility(sembunyi ? View.GONE : View.VISIBLE);
            return;
        }
        v.setVisibility(View.VISIBLE);
        v.animate().translationY(sembunyi ? Gaya.dp(v.getContext(), 120) : 0)
                .alpha(sembunyi ? 0f : 1f).setStartDelay(0)
                .setDuration(sembunyi ? 160 : 320)
                .setInterpolator(sembunyi ? Gaya.KELUAR : Gaya.MASUK)
                .withEndAction(sembunyi ? () -> v.setVisibility(View.GONE) : null).start();
    }

    // =====================================================================
    // Muncul
    // =====================================================================

    /** Isi halaman naik satu per satu. */
    public static void masukBertahap(ViewGroup wadah) {
        int urutan = 0;
        for (int i = 0; i < wadah.getChildCount(); i++) {
            View v = wadah.getChildAt(i);
            if (v.getVisibility() != View.VISIBLE) continue;
            naik(v, 24, 45L * urutan);
            if (urutan < 8) urutan++;
        }
    }

    private static void naik(View v, float jarakDp, long tunda) {
        v.animate().cancel();
        v.setAlpha(0f);
        v.setScaleX(1f);
        v.setScaleY(1f);
        v.setTranslationY(Gaya.dp(v.getContext(), jarakDp));
        v.animate().alpha(1f).translationY(0).setStartDelay(tunda)
                .setDuration(380).setInterpolator(Gaya.MASUK).withEndAction(null).start();
    }

    public static void muncul(View v) {
        naik(v, 10, 50);
    }

    /** Membesar kenyal, misalnya foto yang baru masuk. */
    public static void meletup(View v, long tunda) {
        v.animate().cancel();
        v.setAlpha(0f);
        v.setTranslationX(0);
        v.setTranslationY(0);
        v.setScaleX(0.6f);
        v.setScaleY(0.6f);
        v.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(tunda)
                .setDuration(360).setInterpolator(Gaya.KENYAL).withEndAction(null).start();
    }

    /** Bergoyang ke samping: isian ini perlu diperbaiki. */
    public static void goyang(View v) {
        float j = Gaya.dp(v.getContext(), 7);
        ObjectAnimator a = ObjectAnimator.ofFloat(v, View.TRANSLATION_X,
                0, -j, j, -j * 0.6f, j * 0.6f, -j * 0.25f, 0);
        a.setDuration(380);
        a.start();
    }

    // =====================================================================
    // Tata letak berubah
    // =====================================================================

    /**
     * Menjalankan perubahan tata letak, lalu menggeser tiap anak dari tempat
     * lamanya ke tempat baru. Yang dihapus memudar, yang baru muncul.
     */
    public static void tataUlang(ViewGroup wadah, Runnable perubahan) {
        if (!wadah.isLaidOut() || !wadah.isShown() || !ValueAnimator.areAnimatorsEnabled()) {
            perubahan.run();
            return;
        }

        Rect layar = new Rect();
        if (!wadah.getLocalVisibleRect(layar)) {
            perubahan.run();
            return;
        }

        Map<View, float[]> lama = new IdentityHashMap<>();
        List<View> sebelum = new ArrayList<>();
        for (int i = 0; i < wadah.getChildCount(); i++) {
            View v = wadah.getChildAt(i);
            if (v.getVisibility() == View.GONE) continue;
            lama.put(v, new float[]{v.getTop() + v.getTranslationY(), v.getHeight(),
                    v.getLeft() + v.getTranslationX()});
            sebelum.add(v);
        }

        perubahan.run();

        for (View v : sebelum) {
            if (v.getParent() == null && terlihat(v.getTop(), v.getHeight(), layar)) {
                pudarkan(wadah, v);
            }
        }

        wadah.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                wadah.getViewTreeObserver().removeOnPreDrawListener(this);
                int baru = 0;

                for (int i = 0; i < wadah.getChildCount(); i++) {
                    View v = wadah.getChildAt(i);
                    if (v.getVisibility() == View.GONE) continue;
                    float[] asal = lama.get(v);

                    if (asal == null) {
                        // Alpha 0: sudah punya gerak masuknya sendiri.
                        if (v.getAlpha() > 0 && terlihat(v.getTop(), v.getHeight(), layar)) {
                            naik(v, 14, 40L * Math.min(baru++, 6));
                        }
                        continue;
                    }

                    float dy = asal[0] - v.getTop();
                    float dx = asal[2] - v.getLeft();
                    if ((dy != 0 || dx != 0) && (terlihat(asal[0], asal[1], layar)
                            || terlihat(v.getTop(), v.getHeight(), layar))) {
                        v.animate().cancel();
                        v.setAlpha(1f);
                        v.setTranslationX(dx);
                        v.setTranslationY(dy);
                        v.animate().translationX(0).translationY(0).setStartDelay(0).setDuration(340)
                                .setInterpolator(Gaya.HALUS).withEndAction(null).start();
                    }
                    if (v instanceof PanelKaca && asal[1] != v.getHeight()) {
                        ubahTinggi((PanelKaca) v, asal[1] - v.getHeight());
                    }
                }
                return true;
            }
        });
    }

    private static boolean terlihat(float atas, float tinggi, Rect layar) {
        return atas < layar.bottom && atas + tinggi > layar.top;
    }

    /** Baris yang dihapus tetap digambar sebentar sambil bergeser dan memudar. */
    private static void pudarkan(ViewGroup wadah, View v) {
        wadah.getOverlay().add(v);
        v.animate().cancel();
        v.animate().alpha(0f).translationX(-Gaya.dp(v.getContext(), 40))
                .setStartDelay(0).setDuration(200).setInterpolator(Gaya.KELUAR)
                .withEndAction(() -> wadah.getOverlay().remove(v)).start();
    }

    /** Mengembalikan baris ke keadaan biasa sebelum dipasang (lagi) di daftar. */
    public static void siapkan(ViewGroup wadah, View v) {
        v.animate().cancel();
        if (v.getParent() != null) wadah.getOverlay().remove(v);
        v.setAlpha(1f);
        v.setTranslationX(0);
        v.setTranslationY(0);
    }

    /** Titik ungu melompat dari satu tombol ke tombol lain, lalu tujuannya berdenyut. */
    public static void terbang(ViewGroup layar, View dari, View ke) {
        if (!dari.isShown() || !ke.isShown() || !ValueAnimator.areAnimatorsEnabled()) return;

        int[] nol = new int[2];
        int[] a = new int[2];
        int[] b = new int[2];
        layar.getLocationInWindow(nol);
        dari.getLocationInWindow(a);
        ke.getLocationInWindow(b);

        float s = Gaya.dp(layar.getContext(), 20);
        float x0 = a[0] - nol[0] + dari.getWidth() / 2f - s / 2;
        float y0 = a[1] - nol[1] - s / 2;
        float x1 = b[0] - nol[0] + ke.getWidth() / 2f - s / 2;
        float y1 = b[1] - nol[1] + ke.getHeight() / 2f - s / 2;

        GradientDrawable bulat = new GradientDrawable();
        bulat.setShape(GradientDrawable.OVAL);
        bulat.setColor(Gaya.AXIUS);
        View titik = new View(layar.getContext());
        titik.setBackground(bulat);
        titik.layout(0, 0, Math.round(s), Math.round(s));

        Path jalur = new Path();
        jalur.moveTo(x0, y0);
        jalur.quadTo((x0 + x1) / 2f, Math.min(y0, y1) - Gaya.dp(layar.getContext(), 90), x1, y1);
        layar.getOverlay().add(titik);

        ObjectAnimator lompat = ObjectAnimator.ofFloat(
                titik, View.TRANSLATION_X, View.TRANSLATION_Y, jalur);
        lompat.setDuration(460);
        lompat.setInterpolator(Gaya.HALUS);
        lompat.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                layar.getOverlay().remove(titik);
                denyut(ke);
            }
        });
        titik.animate().scaleX(0.5f).scaleY(0.5f).setDuration(460).start();
        lompat.start();
    }

    private static void denyut(View v) {
        v.setScaleX(1.14f);
        v.setScaleY(1.14f);
        v.animate().scaleX(1f).scaleY(1f).setStartDelay(0).setDuration(320)
                .setInterpolator(Gaya.KENYAL).start();
    }

    private static void ubahTinggi(PanelKaca panel, float beda) {
        ValueAnimator a = ValueAnimator.ofFloat(beda, 0f);
        a.setDuration(340);
        a.setInterpolator(Gaya.HALUS);
        a.addUpdateListener(x -> panel.kaca().setTinggiTambahan((float) x.getAnimatedValue()));
        panel.kaca().setTinggiTambahan(beda);
        a.start();
    }
}
