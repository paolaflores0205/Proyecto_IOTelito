package com.example.proyecto_iotelito.ui.common;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.example.proyecto_iotelito.R;

/** Sombra translúcida con indicador de carga para evitar pantallas en blanco durante consultas remotas. */
public final class LoadingOverlay {
    private LoadingOverlay() { }

    public static void mostrar(Activity activity, String mensaje) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        View content = activity.findViewById(android.R.id.content);
        if (content instanceof ViewGroup) {
            mostrar((ViewGroup) content, mensaje);
        }
    }

    public static void ocultar(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        View content = activity.findViewById(android.R.id.content);
        if (content instanceof ViewGroup) {
            ocultar((ViewGroup) content);
        }
    }

    public static void mostrar(ViewGroup container, String mensaje) {
        if (container == null) return;
        View overlay = container.findViewById(R.id.io_loading_overlay);
        if (overlay == null) {
            overlay = LayoutInflater.from(container.getContext())
                    .inflate(R.layout.view_loading_overlay, container, false);
            if (container instanceof FrameLayout) {
                container.addView(overlay, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            } else {
                container.addView(overlay, new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }
        }
        TextView tv = overlay.findViewById(R.id.tv_loading_message);
        if (tv != null && mensaje != null && !mensaje.trim().isEmpty()) {
            tv.setText(mensaje);
        }
        overlay.animate().cancel();
        overlay.setAlpha(1f);
        overlay.setVisibility(View.VISIBLE);
        overlay.bringToFront();
    }

    public static void ocultar(ViewGroup container) {
        if (container == null) return;
        View overlay = container.findViewById(R.id.io_loading_overlay);
        if (overlay == null || overlay.getVisibility() != View.VISIBLE) return;
        overlay.animate().cancel();
        overlay.animate()
                .alpha(0f)
                .setDuration(150)
                .withEndAction(() -> overlay.setVisibility(View.GONE))
                .start();
    }
}
