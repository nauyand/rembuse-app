package com.etdah.rembuseapps.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.MetricAffectingSpan;
import android.text.style.StyleSpan;

import androidx.annotation.NonNull;

/**
 * Menebalkan sebagian teks dengan huruf tebal yang sebenarnya.
 *
 * StyleSpan.BOLD tidak berpengaruh pada huruf aplikasi ini di Android 9 ke
 * atas, karena huruf dasarnya sudah semi tebal.
 */
public class HurufSpan extends MetricAffectingSpan {

    private final Typeface huruf;

    public HurufSpan(Context context) {
        huruf = Gaya.ekstra(context);
    }

    @Override
    public void updateMeasureState(@NonNull TextPaint p) {
        p.setTypeface(huruf);
    }

    @Override
    public void updateDrawState(TextPaint p) {
        p.setTypeface(huruf);
    }

    /** Mengganti tanda tebal dari HTML dengan huruf tebal aplikasi. */
    static CharSequence tebalkan(Context context, Spanned asal) {
        Spannable teks = new SpannableString(asal);
        for (StyleSpan s : teks.getSpans(0, teks.length(), StyleSpan.class)) {
            teks.setSpan(new HurufSpan(context), teks.getSpanStart(s), teks.getSpanEnd(s),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            teks.removeSpan(s);
        }
        return teks;
    }
}
