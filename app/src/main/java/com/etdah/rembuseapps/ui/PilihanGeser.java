package com.etdah.rembuseapps.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

import com.etdah.rembuseapps.R;

/**
 * Deretan pilihan dengan penanda yang meluncur ke pilihan aktif.
 * Dipakai untuk jenis transaksi, menu bawah, dan tab sheet di Preview.
 */
public class PilihanGeser extends PanelKaca {

    public interface SaatPilih {
        void pilih(int index);
    }

    private static final int SEGMEN = 0;
    private static final int TAB = 1;

    private final int gaya;
    private final float radius;
    private final KacaDrawable penanda;
    private final Paint catJalur = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint catCekung = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF kotak = new RectF();
    private final Rect batas = new Rect();

    private SaatPilih saatPilih;
    private ValueAnimator animator;
    private int aktif;
    private float posisi;

    public PilihanGeser(Context context) {
        this(context, null);
    }

    public PilihanGeser(Context context, AttributeSet attrs) {
        super(context, attrs);

        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.PilihanGeser);
        gaya = a.getInt(R.styleable.PilihanGeser_gayaPilihan, SEGMEN);
        radius = a.getDimension(R.styleable.PilihanGeser_radius, Gaya.dp(context, 17));
        a.recycle();

        setOrientation(HORIZONTAL);
        setWillNotDraw(false);

        float dalam = radius - getPaddingTop();
        penanda = gaya == TAB
                ? KacaDrawable.unguTipis(context, dalam, Gaya.dp(context, 3))
                : KacaDrawable.putih(context, dalam, Gaya.dp(context, 3));

        if (gaya == SEGMEN) {
            // Cekungan, bukan panel kaca.
            setBackground(null);
            catJalur.setColor(0x21460A5A);
        }
    }

    public void setSaatPilih(SaatPilih s) {
        saatPilih = s;
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        for (int i = 0; i < getChildCount(); i++) {
            int index = i;
            getChildAt(i).setOnClickListener(v -> {
                if (saatPilih != null) saatPilih.pilih(index);
            });
            getChildAt(i).setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override
                public void onInitializeAccessibilityNodeInfo(View v, AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(v, info);
                    info.setSelected(index == aktif);
                }
            });
        }
        warnai();
    }

    public int aktif() {
        return aktif;
    }

    /** Memindahkan penanda. Tanpa animasi jika belum tampil di layar. */
    public void pilih(int index) {
        if (index == aktif && (animator == null || !animator.isRunning())) return;
        aktif = index;
        if (animator != null) animator.cancel();

        if (!isLaidOut() || !isShown()) {
            posisi = index;
            warnai();
            return;
        }

        animator = ValueAnimator.ofFloat(posisi, index);
        animator.setDuration(380);
        animator.setInterpolator(Gaya.KENYAL);
        animator.addUpdateListener(a -> {
            posisi = (float) a.getAnimatedValue();
            warnai();
        });
        animator.start();
    }

    private void warnai() {
        int dipilih = gaya == TAB ? 0xFFFFFFFF : Gaya.UNGU_TEKS;
        for (int i = 0; i < getChildCount(); i++) {
            float dekat = 1f - Math.min(1f, Math.abs(posisi - i));
            if (getChildAt(i) instanceof TombolKaca) {
                ((TombolKaca) getChildAt(i)).setWarna(
                        Gaya.campurWarna(Gaya.TINTA, dipilih, dekat));
            }
        }
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int lamaW, int lamaH) {
        super.onSizeChanged(w, h, lamaW, lamaH);
        catCekung.setShader(new LinearGradient(0, 0, 0, Gaya.dp(getContext(), 7),
                0x33460A5A, 0x00460A5A, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        if (gaya == SEGMEN) {
            kotak.set(0, 0, getWidth(), getHeight());
            canvas.drawRoundRect(kotak, radius, radius, catJalur);
            canvas.drawRoundRect(kotak, radius, radius, catCekung);
        }

        int n = getChildCount();
        if (n == 0) return;

        int kiri = Math.max(0, Math.min(n - 1, (int) Math.floor(posisi)));
        int kanan = Math.min(n - 1, kiri + 1);
        float t = posisi - kiri;
        View a = getChildAt(kiri);
        View b = getChildAt(kanan);
        float x0 = Gaya.campur(a.getLeft(), b.getLeft(), t);
        float x1 = Gaya.campur(a.getRight(), b.getRight(), t);

        // Memanjang sedikit di tengah perjalanan, lalu kembali.
        float regang = (float) Math.sin(Math.PI * Math.max(0, Math.min(1, t)))
                * Gaya.dp(getContext(), 6);
        batas.set(Math.round(x0 - regang), a.getTop(), Math.round(x1 + regang), a.getBottom());
        batas.left = Math.max(batas.left, getPaddingLeft());
        batas.right = Math.min(batas.right, getWidth() - getPaddingRight());
        penanda.setBounds(batas);
        penanda.draw(canvas);
    }
}
