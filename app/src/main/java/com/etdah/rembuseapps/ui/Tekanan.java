package com.etdah.rembuseapps.ui;

import android.animation.ValueAnimator;

/** Gerak tombol: turun cepat saat ditekan, naik kenyal saat dilepas. */
class Tekanan {

    interface Penerima {
        void tekan(float nilai);
    }

    private final Penerima penerima;
    private ValueAnimator animator;
    private float nilai;
    private boolean ditekan;

    Tekanan(Penerima penerima) {
        this.penerima = penerima;
    }

    void ubah(boolean tekan) {
        if (ditekan == tekan) return;
        ditekan = tekan;

        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(nilai, tekan ? 1f : 0f);
        animator.setDuration(tekan ? 80 : 280);
        animator.setInterpolator(tekan ? Gaya.HALUS : Gaya.KENYAL);
        animator.addUpdateListener(a -> {
            nilai = (float) a.getAnimatedValue();
            penerima.tekan(nilai);
        });
        animator.start();
    }
}
