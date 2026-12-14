package com.example.proyecto_iotelito;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import com.google.android.material.bottomnavigation.BottomNavigationView;

import com.example.proyecto_iotelito.notification.ClienteNotificationManager;
import com.example.proyecto_iotelito.data.PerfilRepository;

/** Aplica a todas las pantallas el espacio seguro de las barras del sistema. */
public class IoTelitoApplication extends Application implements Application.ActivityLifecycleCallbacks {

    private final java.util.WeakHashMap<Activity,Boolean> checkoutObservers=new java.util.WeakHashMap<>();

    @Override
    public void onCreate() {
        super.onCreate();
        PerfilRepository.aplicarEnMemoria(PerfilRepository.cargar(this));
        ClienteNotificationManager.crearCanal(this);
        registerActivityLifecycleCallbacks(this);
        com.example.proyecto_iotelito.notification.ChatAlerts.install(this);
    }

    @Override
    public void onActivityPostCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {
        // Esperar a que termine onCreate: antes de setContentView el menú todavía
        // no existe y se trataría la pantalla como si no tuviera navegación.
        View content = activity.findViewById(android.R.id.content);
        if (content == null) return;

        int initialLeft = content.getPaddingLeft();
        int initialTop = content.getPaddingTop();
        int initialRight = content.getPaddingRight();
        int initialBottom = content.getPaddingBottom();
        View clientBottomNavigation = activity.findViewById(R.id.bottom_nav);
        View superadminBottomNavigation = activity.findViewById(R.id.superadmin_bottom_nav);
        View bottomNavigation = clientBottomNavigation;
        if (bottomNavigation == null) {
            bottomNavigation = superadminBottomNavigation;
        }
        if (bottomNavigation == null) {
            bottomNavigation = activity.findViewById(R.id.hoteladmin_bottom_nav);
        }
        boolean hasBottomNavigation = bottomNavigation != null;
        View navigationView = bottomNavigation;
        boolean hasChat = activity.findViewById(R.id.hoteladmin_chat_root) != null
                || activity instanceof com.example.proyecto_iotelito.ui.reservas.ChatHotelActivity
                || activity instanceof com.example.proyecto_iotelito.ui.taxista.ChatPasajeroTaxistaActivity;
        boolean hasPaymentForm = activity.findViewById(R.id.scroll_confirmacion) != null;
        boolean hasProfileForm = activity.findViewById(R.id.scroll_editar_perfil) != null;
        boolean hasRegistrationForm = activity.findViewById(R.id.scroll_registro) != null;
        boolean isSuperadmin = activity.getClass().getName().startsWith(
                "com.example.proyecto_iotelito.ui.superadmin.");
        boolean hideNavigationForKeyboard = hasProfileForm || isSuperadmin;
        if (isSuperadmin) {
            activity.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            com.example.proyecto_iotelito.ui.common.FormKeyboard.keepFocusedFieldVisible(activity, content);
        }

        ViewCompat.setOnApplyWindowInsetsListener(content, (view, windowInsets) -> {
            Insets safeInsets = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars()
                            | WindowInsetsCompat.Type.displayCutout()
            );
            // Las pantallas con menú inferior gestionan su inset como margen del
            // propio menú. Aplicarlo también aquí generaba la franja vacía del A55.
            int bottomInset = hasBottomNavigation ? 0 : safeInsets.bottom;
            boolean keyboardVisible = windowInsets.isVisible(WindowInsetsCompat.Type.ime());
            if (hideNavigationForKeyboard && navigationView != null) {
                navigationView.setVisibility(keyboardVisible ? View.GONE : View.VISIBLE);
            }
            if (keyboardVisible && (hasChat || hasPaymentForm || hasProfileForm || hasRegistrationForm || isSuperadmin)) {
                // El IME ya incluye la zona inferior: no sumar también la barra de navegación.
                // Sin teclado, el menú ya reserva la barra con su margen: no duplicarlo aquí.
                bottomInset = Math.max(safeInsets.bottom,
                        windowInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom);
            }
            view.setPadding(
                    initialLeft + safeInsets.left,
                    initialTop + safeInsets.top,
                    initialRight + safeInsets.right,
                    initialBottom + bottomInset
            );
            if (hasBottomNavigation) {
                // El contenedor aplica los insets una sola vez. Material puede
                // reinstalar su listener al adjuntarse; por eso no lo sustituimos.
                // El espacio inferior queda como margen externo, no como padding.
                if (navigationView instanceof BottomNavigationView) {
                    navigationView.setPadding(navigationView.getPaddingLeft(), 0,
                            navigationView.getPaddingRight(), 0);
                }
                ViewGroup.LayoutParams rawParams = navigationView.getLayoutParams();
                if (rawParams instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) rawParams;
                    int navigationMargin = hideNavigationForKeyboard && keyboardVisible ? 0 : safeInsets.bottom;
                    if (params.bottomMargin != navigationMargin) {
                        params.bottomMargin = navigationMargin;
                        navigationView.setLayoutParams(params);
                    }
                }
                // Los hijos ya están dentro del área segura. No deben sumar de
                // nuevo las barras, pero conservan los insets del teclado (IME).
                return new WindowInsetsCompat.Builder(windowInsets)
                        .setInsets(WindowInsetsCompat.Type.systemBars()
                                | WindowInsetsCompat.Type.displayCutout(), Insets.NONE)
                        .build();
            }
            return windowInsets;
        });

        WindowCompat.getInsetsController(activity.getWindow(), activity.getWindow().getDecorView())
                .setAppearanceLightStatusBars(true);

        // Todos los roles usan un menú blanco y una barra del sistema clara.
        activity.getWindow().setNavigationBarColor(activity.getColor(R.color.white));
        activity.getWindow().setNavigationBarContrastEnforced(false);
        WindowCompat.getInsetsController(activity.getWindow(), activity.getWindow().getDecorView())
                .setAppearanceLightNavigationBars(true);
        ViewCompat.requestApplyInsets(content);
    }

    @Override public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) { }
    @Override public void onActivityStarted(@NonNull Activity activity) {
        com.example.proyecto_iotelito.model.auth.AuthenticatedUser user=com.example.proyecto_iotelito.data.SessionRepository.obtener(activity);
        if(activity instanceof androidx.lifecycle.LifecycleOwner&&user!=null&&user.getRole()==com.example.proyecto_iotelito.model.auth.UserRole.CLIENT&&!checkoutObservers.containsKey(activity)){
            checkoutObservers.put(activity,true);
            com.example.proyecto_iotelito.notification.ClientPushRegistration.register(activity);
            com.example.proyecto_iotelito.notification.ClientCheckoutAlerts.observe(activity).observe((androidx.lifecycle.LifecycleOwner)activity,
                rows->com.example.proyecto_iotelito.notification.ClientCheckoutAlerts.show(activity,rows));
        }
        com.example.proyecto_iotelito.ui.superadmin.SuperadminAccessGuard.verify(activity);
        com.example.proyecto_iotelito.ui.hoteladmin.HotelAdminAccessGuard.verify(activity);
    }
    @Override public void onActivityResumed(@NonNull Activity activity) { }
    @Override public void onActivityPaused(@NonNull Activity activity) { }
    @Override public void onActivityStopped(@NonNull Activity activity) { }
    @Override public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) { }
    @Override public void onActivityDestroyed(@NonNull Activity activity) { }
}
