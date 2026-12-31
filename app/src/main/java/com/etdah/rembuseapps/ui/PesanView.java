package com.etdah.rembuseapps.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.View;

import androidx.appcompat.widget.AppCompatTextView;

/** Pesan singkat di atas menu bawah, dengan tanda centang yang digambar pelan. */
public class PesanView extends AppCompatTextView {

    public static final int INFO = 0;
    public static final int BERHASIL = 1;
    public static final int PERINGATAN = 2;

    private final Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path bentuk = new Path();
    private final Path sebagian = new Path();
    private final PathMeasure ukur = new PathMeasure();
    private final Runnable sembunyi = this::sembunyikan;
    private ValueAnimator animator;
    private float gambar = 1f;

    public PesanView(Context context) {
        this(context, null);
    }

    public PesanView(Context context, AttributeSet attrs) {
        super(context, attrs);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xF225062F);
        g.setCornerRadius(Gaya.dp(context, 22));
        setBackground(g);
        setTextColor(0xFFFFFFFF);
        setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);

        cat.setStyle(Paint.Style.STROKE);
        cat.setStrokeWidth(Gaya.dp(context, 2.6f));
        cat.setStrokeCap(Paint.Cap.ROUND);
        cat.setStrokeJoin(Paint.Join.ROUND);
        cat.setColor(0xFFE3C6EE);
    }

    public void tampilkan(String teks, int jenis, boolean lama) {
        removeCallbacks(sembunyi);
        setText(teks);

        float d = Gaya.dp(getContext(), 1);
        bentuk.reset();
        if (jenis == BERHASIL) {
            bentuk.moveTo(5 * d, 12.5f * d);
            bentuk.lineTo(9.5f * d, 17 * d);
            bentuk.lineTo(19 * d, 7.5f * d);
        } else {
            // Tanda seru untuk peringatan, huruf i untuk info.
            boolean seru = jenis == PERINGATAN;
            bentuk.moveTo(12 * d, (seru ? 5 : 11) * d);
            bentuk.lineTo(12 * d, (seru ? 13 : 19) * d);
            bentuk.moveTo(12 * d, (seru ? 18.5f : 5.5f) * d);
            bentuk.lineTo(12.01f * d, (seru ? 18.5f : 5.5f) * d);
        }

        boolean sudahTampil = getVisibility() == View.VISIBLE;
        setVisibility(View.VISIBLE);
        animate().cancel();
        if (!sudahTampil) {
            setAlpha(0f);
            setTranslationY(Gaya.dp(getContext(), 28));
            setScaleX(0.92f);
            setScaleY(0.92f);
        }
        animate().alpha(1f).translationY(0).scaleX(1f).scaleY(1f)
                .setDuration(340).setInterpolator(Gaya.KENYAL).withEndAction(null).start();

        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setStartDelay(120);
        animator.setDuration(360);
        animator.setInterpolator(Gaya.HALUS);
        animator.addUpdateListener(a -> {
            gambar = (float) a.getAnimatedValue();
            invalidate();
        });
        gambar = 0f;
        animator.start();

        postDelayed(sembunyi, lama ? 4200 : 2400);
    }

    private void sembunyikan() {
        animate().alpha(0f).translationY(Gaya.dp(getContext(), 20))
                .setDuration(200).setInterpolator(Gaya.KELUAR)
                .withEndAction(() -> setVisibility(View.GONE)).start();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(sembunyi);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float s = Gaya.dp(getContext(), 24);

        sebagian.reset();
        ukur.setPath(bentuk, false);
        do {
            ukur.getSegment(0, ukur.getLength() * gambar, sebagian, true);
        } while (ukur.nextContour());

        canvas.save();
        canvas.translate(Gaya.dp(getContext(), 14), (getHeight() - s) / 2f);
        if (gambar > 0) canvas.drawPath(sebagian, cat);
        canvas.restore();
    }
}
