package com.example.proyecto_iotelito.ui.taxista;

import android.Manifest;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.lifecycle.*;

import com.example.proyecto_iotelito.data.taxista.local.ServicioConductorEntity;
import com.example.proyecto_iotelito.ui.taxi.TaxiUi;
import com.google.android.material.snackbar.Snackbar;

/**
 * Comparte la ubicación del taxista mientras tiene un servicio en curso. Si falta el permiso
 * no falla en silencio: lo vuelve a pedir cuando Android aún lo permite (una vez por pantalla,
 * para no encadenar diálogos) y, si ya no se puede pedir, deja un aviso fijo con un botón que
 * abre los permisos de la app. Al volver de Ajustes con el permiso concedido, empieza a enviar.
 */
final class TaxistaLocation {
    private TaxistaLocation() {}

    private static final String MENSAJE_SIN_PERMISO =
            "Tu ubicación no se está compartiendo: el pasajero no te verá en el mapa.";

    static void bind(AppCompatActivity a, TaxistaViewModel vm) {
        final int[] active = {-1};
        // Una sola solicitud por pantalla: el propio diálogo pausa y reanuda la actividad.
        final boolean[] pedidoEnEstaPantalla = {false};
        final Snackbar[] aviso = {null};
        android.content.SharedPreferences prefs = a.getSharedPreferences("taxi_location", 0);

        final Runnable[] mostrarAviso = {null};
        Runnable ocultarAviso = () -> {
            if (aviso[0] != null) aviso[0].dismiss();
            aviso[0] = null;
        };
        String[] permisos = {
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION
        };
        ActivityResultLauncher<String[]> permission =
                a.registerForActivityResult(
                        new ActivityResultContracts.RequestMultiplePermissions(),
                        r -> {
                            if (TaxistaLocationService.permiso(a) && active[0] > 0) {
                                ocultarAviso.run();
                                TaxistaLocationService.start(a, active[0]);
                            } else if (active[0] > 0) {
                                mostrarAviso[0].run();
                            }
                        });
        mostrarAviso[0] = () -> {
            if (aviso[0] != null && aviso[0].isShownOrQueued()) return;
            View raiz = a.findViewById(android.R.id.content);
            if (raiz == null) return;
            aviso[0] = Snackbar.make(raiz, MENSAJE_SIN_PERMISO, Snackbar.LENGTH_INDEFINITE)
                    .setAction("Activar", v -> {
                        aviso[0] = null;
                        // Si Android aún deja pedirlo, el diálogo es más directo que Ajustes.
                        if (puedePedir(a, prefs)) {
                            prefs.edit().putBoolean("asked", true).apply();
                            permission.launch(permisos);
                        } else {
                            a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", a.getPackageName(), null)));
                        }
                    });
            aviso[0].setTextMaxLines(3);
            // Encima de la barra inferior para no tapar Inicio, Solicitudes, etc.
            View barra = a.findViewById(com.example.proyecto_iotelito.R.id.bottom_nav);
            if (barra != null && barra.getVisibility() == View.VISIBLE) aviso[0].setAnchorView(barra);
            aviso[0].show();
        };
        Runnable update =
                () -> {
                    if (!a.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED))
                        return;
                    if (active[0] < 1) {
                        ocultarAviso.run();
                        if (vm.repo.listaVerificada) TaxistaLocationService.stop(a);
                        return;
                    }
                    if (TaxistaLocationService.permiso(a)) {
                        ocultarAviso.run();
                        try {
                            TaxistaLocationService.start(a, active[0]);
                        } catch (RuntimeException e) {
                            TaxiUi.status(
                                    a,
                                    "No se pudo iniciar el envío de ubicación. Vuelve a abrir el"
                                        + " servicio.");
                        }
                    } else if (!pedidoEnEstaPantalla[0] && puedePedir(a, prefs)) {
                        pedidoEnEstaPantalla[0] = true;
                        prefs.edit().putBoolean("asked", true).apply();
                        permission.launch(permisos);
                    } else {
                        mostrarAviso[0].run();
                    }
                };
        vm.repo.servicios.observe(
                a,
                rows -> {
                    active[0] = -1;
                    for (ServicioConductorEntity e : rows)
                        if ("ASIGNADO".equals(e.estado)
                                || "EN_CAMINO".equals(e.estado)
                                || "EN_TRASLADO".equals(e.estado)) {
                            active[0] = e.id;
                            break;
                        }
                    update.run();
                });
        a.getLifecycle()
                .addObserver(
                        new DefaultLifecycleObserver() {
                            public void onResume(LifecycleOwner owner) {
                                update.run();
                            }
                        });
    }

    /**
     * Android muestra el diálogo la primera vez y otra más tras una negativa; después lo
     * rechaza solo ("no volver a preguntar") y únicamente queda ir a Ajustes.
     */
    private static boolean puedePedir(AppCompatActivity a, android.content.SharedPreferences prefs) {
        return !prefs.getBoolean("asked", false)
                || ActivityCompat.shouldShowRequestPermissionRationale(a, Manifest.permission.ACCESS_FINE_LOCATION)
                || ActivityCompat.shouldShowRequestPermissionRationale(a, Manifest.permission.ACCESS_COARSE_LOCATION);
    }
}
