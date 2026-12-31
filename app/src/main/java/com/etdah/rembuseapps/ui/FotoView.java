package com.etdah.rembuseapps.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import java.io.File;

/** Foto bon kecil bersudut bulat, dengan angka "+2" jika fotonya lebih dari satu. */
public class FotoView extends View {

    private final Paint dasar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint foto = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint teks = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF kotak = new RectF();
    private final Matrix matriks = new Matrix();
    private Bitmap gambar;
    private String kunci = "";
    private int lebih;
    private float pudar = 1f;

    /** Lingkaran berputar selama foto masih diproses. */
    private final Paint garis = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ValueAnimator animTunggu;
    private float putaran;

    public FotoView(Context context) {
        this(context, null);
    }

    public FotoView(Context context, AttributeSet attrs) {
        super(context, attrs);
        dasar.setColor(0xFFD3CDD3);
        garis.setStyle(Paint.Style.STROKE);
        garis.setStrokeCap(Paint.Cap.ROUND);
        garis.setStrokeWidth(Gaya.dp(context, 2.6f));
        garis.setColor(Gaya.AXIUS);
        teks.setColor(0xFFFFFFFF);
        teks.setTextAlign(Paint.Align.CENTER);
        teks.setTypeface(Gaya.ekstra(context));
        teks.setTextSize(Gaya.dp(context, 15));
    }

    /**
     * @param file   foto yang digambar, atau null jika masih diproses
     * @param jumlah jumlah semua foto; hanya yang pertama digambar
     */
    public void setFoto(File file, int jumlah) {
        lebih = jumlah - 1;
        putar(file == null);
        invalidate();
        if (file == null) {
            kunci = "";
            gambar = null;
            return;
        }
        if (file.getName().equals(kunci) && gambar != null) return;

        kunci = file.getName();
        gambar = null;
        GambarKecil.muat(file, b -> {
            if (!file.getName().equals(kunci)) return;
            gambar = b;
            foto.setShader(new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
            a.setDuration(220);
            a.addUpdateListener(x -> {
                pudar = (float) x.getAnimatedValue();
                invalidate();
            });
            a.start();
        });
    }

    private void putar(boolean ya) {
        if (ya == (animTunggu != null)) return;
        if (ya) {
            animTunggu = ValueAnimator.ofFloat(0, 360);
            animTunggu.setDuration(900);
            animTunggu.setRepeatCount(ValueAnimator.INFINITE);
            animTunggu.setInterpolator(new LinearInterpolator());
            animTunggu.addUpdateListener(a -> {
                putaran = (float) a.getAnimatedValue();
                invalidate();
            });
            animTunggu.start();
        } else {
            animTunggu.cancel();
            animTunggu = null;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        putar(false);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float r = Gaya.dp(getContext(), 11);
        kotak.set(0, 0, w, h);
        canvas.drawRoundRect(kotak, r, r, dasar);

        if (gambar != null) {
            float s = Math.max(w / gambar.getWidth(), h / gambar.getHeight());
            matriks.setScale(s, s);
            matriks.postTranslate((w - gambar.getWidth() * s) / 2f,
                    (h - gambar.getHeight() * s) / 2f);
            foto.getShader().setLocalMatrix(matriks);
            foto.setAlpha(Math.round(255 * pudar));
            canvas.drawRoundRect(kotak, r, r, foto);
        }

        if (animTunggu != null) {
            float s = Gaya.dp(getContext(), 11);
            kotak.set(w / 2 - s, h / 2 - s, w / 2 + s, h / 2 + s);
            canvas.drawArc(kotak, putaran, 270, false, garis);
            return;
        }

        if (lebih > 0) {
            dasar.setColor(0x8C25062F);
            canvas.drawRoundRect(kotak, r, r, dasar);
            dasar.setColor(0xFFD3CDD3);
            canvas.drawText("+" + lebih, w / 2f,
                    h / 2f - (teks.ascent() + teks.descent()) / 2f, teks);
        }
    }
}
