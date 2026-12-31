package com.etdah.rembuseapps.ui;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.etdah.rembuseapps.R;

/** Kepala halaman: logo Axius, judul, tombol Cara pakai dan Pengaturan. */
public class KepalaView extends LinearLayout {

    public KepalaView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setClipChildren(false);
        inflate(context, R.layout.kepala, this);

        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.KepalaView);
        TextView judul = findViewById(R.id.kepalaJudul);
        judul.setText(a.getString(R.styleable.KepalaView_judul));
        a.recycle();
    }

    public void setAksi(Runnable caraPakai, Runnable pengaturan) {
        findViewById(R.id.btnCaraPakai).setOnClickListener(v -> caraPakai.run());
        findViewById(R.id.btnPengaturan).setOnClickListener(v -> pengaturan.run());
    }

    /** Logo berputar sedikit saat halaman dibuka. */
    public void sapa() {
        ImageView logo = findViewById(R.id.kepalaLogo);
        logo.animate().cancel();
        logo.setRotation(-14f);
        logo.setScaleX(0.86f);
        logo.setScaleY(0.86f);
        logo.animate().rotation(0).scaleX(1f).scaleY(1f)
                .setDuration(520).setInterpolator(Gaya.KENYAL).start();
    }

    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }

    public View tombolCaraPakai() {
        return findViewById(R.id.btnCaraPakai);
    }
}
