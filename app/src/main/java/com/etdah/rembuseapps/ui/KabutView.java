package com.etdah.rembuseapps.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/**
 * Isi halaman melebur ke latar di tepi atas dan bawah layar, supaya tulisan
 * tidak bertabrakan dengan jam HP dan menu bawah. Tag "bawah" untuk tepi bawah.
 */
public class KabutView extends View {

    private final Paint cat = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect tujuan = new Rect();
    private Bitmap gambar;

    public KabutView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onLayout(boolean berubah, int l, int t, int r, int b) {
        super.onLayout(berubah, l, t, r, b);
        if (berubah || gambar == null) buat(t);
    }

    private void buat(int atas) {
        LatarView latar = LatarView.cari(this);
        Bitmap penuh = latar == null ? null : latar.gambarTajam();
        int w = getWidth();
        int h = getHeight();
        gambar = null;
        if (penuh == null || w == 0 || h == 0) return;

        float skala = (float) penuh.getWidth() / latar.getWidth();
        gambar = Bitmap.createBitmap(penuh.getWidth(), Math.max(1, Math.round(h * skala)),
                Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(gambar);
        c.drawBitmap(penuh, 0, -atas * skala, null);

        boolean bawah = "bawah".equals(getTag());
        Paint p = new Paint();
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        p.setShader(bawah
                ? new LinearGradient(0, 0, 0, gambar.getHeight(),
                        new int[]{0x00000000, 0xE6000000, 0xFF000000, 0xFF000000},
                        new float[]{0f, 0.45f, 0.72f, 1f}, Shader.TileMode.CLAMP)
                : new LinearGradient(0, 0, 0, gambar.getHeight(),
                        new int[]{0xF2000000, 0xD9000000, 0x00000000},
                        new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, gambar.getWidth(), gambar.getHeight(), p);
        tujuan.set(0, 0, w, h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (gambar != null) canvas.drawBitmap(gambar, null, tujuan, cat);
    }
}
