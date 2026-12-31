package com.etdah.rembuseapps.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Layout;
import android.util.AttributeSet;
import android.view.animation.LinearInterpolator;

import androidx.appcompat.content.res.AppCompatResources;
import androidx.appcompat.widget.AppCompatButton;
import androidx.core.graphics.drawable.DrawableCompat;

import com.etdah.rembuseapps.R;

/**
 * Tombol timbul dengan ikon di samping (atau di atas) tulisan.
 * Permukaannya turun saat ditekan, sedangkan tepi bawahnya diam.
 */
public class TombolKaca extends AppCompatButton {

    private static final int UTAMA = 0;
    private static final int PUTIH = 1;
    private static final int GARIS = 2;
    private static final int POLOS = 3;
    private static final int PIL = 4;

    private final KacaDrawable kaca;
    private final Tekanan tekanan;
    private final int gaya;
    private final int ukuranIkon;
    private final int jarakIkon;
    private final boolean ikonDiAtas;
    private int warnaIkon;
    private Drawable ikon;
    private int paddingIkon;

    private float nilaiTekan;

    /** Angka kecil di sudut ikon (misalnya jumlah transaksi). */
    private int lencana;
    private float skalaLencana = 1f;
    private ValueAnimator animLencana;

    /** Lingkaran berputar menggantikan ikon selama pekerjaan berjalan. */
    private ValueAnimator animSibuk;
    private float putaran;

    private final Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF kotak = new RectF();

    public TombolKaca(Context context) {
        this(context, null);
    }

    public TombolKaca(Context context, AttributeSet attrs) {
        super(context, attrs);

        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.TombolKaca);
        gaya = a.getInt(R.styleable.TombolKaca_gaya, PUTIH);
        float radius = a.getDimension(R.styleable.TombolKaca_radius,
                Gaya.dp(context, gaya == UTAMA ? 22 : 18));
        float tebal = a.getDimension(R.styleable.TombolKaca_tebal,
                Gaya.dp(context, gaya == UTAMA ? 9 : 3));
        ukuranIkon = Math.round(a.getDimension(R.styleable.TombolKaca_ukuranIkon,
                Gaya.dp(context, 22)));
        ikonDiAtas = a.getBoolean(R.styleable.TombolKaca_ikonDiAtas, false);
        int idIkon = a.getResourceId(R.styleable.TombolKaca_ikon, 0);
        boolean adaWarna = a.hasValue(R.styleable.TombolKaca_warnaIkon);
        warnaIkon = a.getColor(R.styleable.TombolKaca_warnaIkon, 0);
        a.recycle();

        setAllCaps(false);
        setStateListAnimator(null);
        // Tinggi minimal bawaan tombol Material diganti dengan yang di XML.
        TypedArray b = context.obtainStyledAttributes(attrs, new int[]{android.R.attr.minHeight});
        int tinggiMinimal = b.getDimensionPixelSize(0, 0);
        b.recycle();
        setMinHeight(tinggiMinimal);
        setMinimumHeight(tinggiMinimal);
        setMinWidth(0);
        setMinimumWidth(0);
        setIncludeFontPadding(false);
        if (getMaxLines() == Integer.MAX_VALUE) setMaxLines(2);

        jarakIkon = Math.round(Gaya.dp(context, ikonDiAtas ? 4 : 10));

        if (gaya == UTAMA) {
            kaca = KacaDrawable.ungu(context, radius, tebal);
        } else if (gaya == PUTIH) {
            kaca = KacaDrawable.putih(context, radius, tebal);
        } else {
            kaca = null;
        }

        if (kaca != null) {
            setBackground(kaca);
        } else if (gaya == POLOS) {
            setBackground(null);
        } else {
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(radius);
            if (gaya == GARIS) {
                g.setColor(0x8CFFFFFF);
                g.setStroke(Math.round(Gaya.dp(context, 1.5f)), 0x7325062F);
            } else {
                g.setColor(0xDBFFFFFF);
            }
            setBackground(g);
        }

        if (!adaWarna) warnaIkon = getCurrentTextColor();
        setIkon(idIkon);
        if (!isEnabled()) setAlpha(0.45f);

        tekanan = new Tekanan(nilai -> {
            nilaiTekan = nilai;
            if (kaca != null) kaca.setTekan(nilai);
            invalidate();
        });
    }

    public void setIkon(int id) {
        ikon = null;
        if (id != 0) {
            Drawable d = AppCompatResources.getDrawable(getContext(), id);
            if (d != null) {
                ikon = DrawableCompat.wrap(d).mutate();
                DrawableCompat.setTint(ikon, warnaIkon);
                ikon.setBounds(0, 0, ukuranIkon, ukuranIkon);
            }
        }

        // Ruang untuk ikon diambil dari padding, supaya ikon dan tulisan
        // bersama-sama berada tepat di tengah tombol.
        int perlu = ikon == null || getText().length() == 0 ? 0 : ukuranIkon + jarakIkon;
        int beda = perlu - paddingIkon;
        paddingIkon = perlu;
        if (ikonDiAtas) {
            setPadding(getPaddingLeft(), getPaddingTop() + beda,
                    getPaddingRight(), getPaddingBottom());
        } else {
            setPadding(getPaddingLeft() + beda, getPaddingTop(),
                    getPaddingRight(), getPaddingBottom());
        }
        invalidate();
    }

    /** Mengganti warna tulisan dan ikon tanpa mengatur ulang tata letak. */
    void setWarna(int warna) {
        if (warnaIkon != warna) {
            warnaIkon = warna;
            if (ikon != null) DrawableCompat.setTint(ikon, warna);
        }
        if (getCurrentTextColor() != warna) setTextColor(warna);
        invalidate();
    }

    public void setLencana(int jumlah) {
        if (lencana == jumlah) return;
        boolean bertambah = jumlah > lencana;
        lencana = jumlah;
        if (animLencana != null) animLencana.cancel();
        if (bertambah && isLaidOut()) {
            animLencana = ValueAnimator.ofFloat(0.3f, 1f);
            animLencana.setDuration(380);
            animLencana.setInterpolator(Gaya.KENYAL);
            animLencana.addUpdateListener(a -> {
                skalaLencana = (float) a.getAnimatedValue();
                invalidate();
            });
            animLencana.start();
        } else {
            skalaLencana = 1f;
        }
        invalidate();
    }

    public void setSibuk(boolean sibuk) {
        if (sibuk == (animSibuk != null)) return;
        if (sibuk) {
            animSibuk = ValueAnimator.ofFloat(0, 360);
            animSibuk.setDuration(900);
            animSibuk.setRepeatCount(ValueAnimator.INFINITE);
            animSibuk.setInterpolator(new LinearInterpolator());
            animSibuk.addUpdateListener(a -> {
                putaran = (float) a.getAnimatedValue();
                invalidate();
            });
            animSibuk.start();
        } else {
            animSibuk.cancel();
            animSibuk = null;
        }
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        setSibuk(false);
        super.onDetachedFromWindow();
    }

    @Override
    public void setEnabled(boolean enabled) {
        boolean berubah = enabled != isEnabled();
        super.setEnabled(enabled);
        if (!berubah) return;
        float tujuan = enabled ? 1f : 0.45f;
        if (isLaidOut()) {
            animate().alpha(tujuan).setDuration(160).start();
        } else {
            setAlpha(tujuan);
        }
    }

    @Override
    public void setPressed(boolean pressed) {
        super.setPressed(pressed);
        if (tekanan != null && isClickable()) tekanan.ubah(pressed);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int simpan = canvas.save();

        if (kaca != null) {
            canvas.translate(0, kaca.geserTekan());
        } else if (nilaiTekan != 0) {
            float s = 1f - 0.05f * nilaiTekan;
            canvas.scale(s, s, getWidth() / 2f, getHeight() / 2f);
        }

        super.onDraw(canvas);
        if (ikon != null) gambarIkon(canvas);
        canvas.restoreToCount(simpan);
    }

    private void gambarIkon(Canvas canvas) {
        float x = (getWidth() - ukuranIkon) / 2f;
        float y = (getHeight() - ukuranIkon) / 2f;
        Layout l = getLayout();

        if (l != null && getText().length() > 0) {
            if (ikonDiAtas) {
                float isi = getHeight() - getPaddingTop() - getPaddingBottom();
                y = getPaddingTop() + (isi - l.getHeight()) / 2f - jarakIkon - ukuranIkon;
            } else {
                float kiri = l.getLineLeft(0);
                for (int i = 1; i < l.getLineCount(); i++) kiri = Math.min(kiri, l.getLineLeft(i));
                x = getPaddingLeft() + kiri - jarakIkon - ukuranIkon;
            }
        }

        if (animSibuk != null) {
            float s = ukuranIkon * 0.14f;
            cat.setStyle(Paint.Style.STROKE);
            cat.setStrokeCap(Paint.Cap.ROUND);
            cat.setStrokeWidth(Gaya.dp(getContext(), 2.6f));
            cat.setColor(warnaIkon);
            kotak.set(x + s, y + s, x + ukuranIkon - s, y + ukuranIkon - s);
            canvas.drawArc(kotak, putaran, 270, false, cat);
        } else {
            canvas.translate(x, y);
            ikon.draw(canvas);
            canvas.translate(-x, -y);
        }

        if (lencana > 0) gambarLencana(canvas, x + ukuranIkon, y);
    }

    private void gambarLencana(Canvas canvas, float x, float y) {
        String teks = lencana > 99 ? "99+" : String.valueOf(lencana);
        float r = Gaya.dp(getContext(), 8.5f) * skalaLencana;
        cat.setTypeface(Gaya.ekstra(getContext()));
        cat.setTextSize(Gaya.dp(getContext(), 10.5f) * skalaLencana);
        cat.setTextAlign(Paint.Align.CENTER);
        cat.setStyle(Paint.Style.FILL);

        float setengah = Math.max(r, cat.measureText(teks) / 2f + r * 0.5f);
        float tengah = x + Gaya.dp(getContext(), 1);
        kotak.set(tengah - setengah, y - r * 0.75f, tengah + setengah, y + r * 1.25f);

        // Terang di atas pil ungu, ungu di atas kaca putih.
        boolean terang = (warnaIkon & 0xFF) > 0x90;
        cat.setColor(terang ? 0xFFFFFFFF : Gaya.AXIUS);
        canvas.drawRoundRect(kotak, r, r, cat);
        cat.setColor(terang ? Gaya.UNGU_TEKS : 0xFFFFFFFF);
        canvas.drawText(teks, tengah,
                kotak.centerY() - (cat.ascent() + cat.descent()) / 2f, cat);
    }

    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }
}
