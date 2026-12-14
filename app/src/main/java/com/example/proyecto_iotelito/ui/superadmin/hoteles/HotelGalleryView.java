package com.example.proyecto_iotelito.ui.superadmin.hoteles;

import android.content.Context;
import android.net.Uri;
import android.util.AttributeSet;
import android.widget.*;
import com.example.proyecto_iotelito.R;
import com.google.android.material.button.MaterialButton;
import java.util.*;

/** Carrusel horizontal compartido por formulario y detalle. La primera foto es la portada. */
public class HotelGalleryView extends HorizontalScrollView {
    public HotelGalleryView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setFillViewport(true);
        setHorizontalScrollBarEnabled(false);
    }
    public void show(List<String> photos, int fallback, Runnable changed) {
        removeAllViews();
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(4));
        row.setClipToPadding(false);
        row.setGravity(photos.size() <= 1 ? android.view.Gravity.CENTER_HORIZONTAL : android.view.Gravity.START);
        addView(row, new LayoutParams(-2, -1));
        int count = Math.max(1, photos.size());
        for (int i = 0; i < count; i++) {
            final int index = i;
            LinearLayout wrapper = new LinearLayout(getContext());
            wrapper.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(276), -1);
            params.setMarginEnd(i < count - 1 ? dp(10) : 0);
            row.addView(wrapper, params);

            com.google.android.material.card.MaterialCardView frame =
                    new com.google.android.material.card.MaterialCardView(getContext());
            frame.setRadius(dp(14));
            frame.setCardElevation(0);
            frame.setStrokeWidth(dp(1));
            frame.setStrokeColor(getContext().getColor(R.color.io_border));

            ImageView image = new ImageView(getContext());
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setImageResource(fallback);
            com.example.proyecto_iotelito.data.HotelImageLoader.show(image, photos.isEmpty() ? null : photos.get(i));
            image.setContentDescription("Foto " + (i + 1) + " de " + count);
            frame.addView(image, new FrameLayout.LayoutParams(-1, -1));
            wrapper.addView(frame, new LinearLayout.LayoutParams(-1, 0, 1));

            if (changed != null && !photos.isEmpty()) {
                LinearLayout actions = new LinearLayout(getContext());
                actions.setPadding(0, dp(6), 0, 0);
                MaterialButton cover = new MaterialButton(getContext());
                cover.setText(i == 0 ? "Portada" : "Usar portada");
                cover.setEnabled(i != 0);
                cover.setOnClickListener(v -> { String photo = photos.remove(index); photos.add(0, photo); changed.run(); });
                MaterialButton remove = new MaterialButton(getContext());
                remove.setText("Quitar");
                remove.setOnClickListener(v -> { photos.remove(index); changed.run(); });
                actions.addView(cover, new LinearLayout.LayoutParams(0, -2, 1));
                actions.addView(remove, new LinearLayout.LayoutParams(0, -2, 1));
                wrapper.addView(actions);
            }
        }
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
