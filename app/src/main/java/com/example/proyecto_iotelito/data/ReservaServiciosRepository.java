package com.example.proyecto_iotelito.data;

import androidx.annotation.WorkerThread;

import com.example.proyecto_iotelito.data.hoteladmin.HotelOperationsCodec;
import com.example.proyecto_iotelito.model.hoteladmin.Servicio;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;

/** Consumos de servicios adicionales solicitados por el cliente durante su estadía activa. */
public final class ReservaServiciosRepository {
    private static final FirebaseFirestore DB = FirebaseFirestore.getInstance();

    private ReservaServiciosRepository() { }

    /** Lista agrupada por serviceId (cantidad acumulada, tope 99 por servicio). */
    @WorkerThread
    public static List<HotelOperationsCodec.ServiceLine> listar(int reservationId) throws InterruptedException {
        if (reservationId <= 0 || FirebaseAuth.getInstance().getCurrentUser() == null) {
            return Collections.emptyList();
        }
        try {
            QuerySnapshot snapshot = Tasks.await(DB.collection("reservations")
                    .document(String.valueOf(reservationId))
                    .collection("consumptions")
                    .get(Source.SERVER));
            Map<Integer, HotelOperationsCodec.ServiceLine> agrupados = new LinkedHashMap<>();
            for (DocumentSnapshot doc : snapshot) {
                HotelOperationsCodec.ServiceLine line = HotelOperationsCodec.ServiceLine.from(doc.getData());
                if (line == null) continue;
                HotelOperationsCodec.ServiceLine prev = agrupados.get(line.serviceId);
                if (prev == null) {
                    if (agrupados.size() < HotelOperationsCodec.MAX_SERVICIOS) {
                        agrupados.put(line.serviceId, line);
                    }
                } else {
                    int suma = Math.min(99, prev.quantity + line.quantity);
                    agrupados.put(line.serviceId, new HotelOperationsCodec.ServiceLine(
                            prev.serviceId, prev.name, prev.unitPrice, suma));
                }
            }
            return new ArrayList<>(agrupados.values());
        } catch (ExecutionException error) {
            Throwable cause = error;
            while (cause.getCause() != null) cause = cause.getCause();
            if (cause instanceof FirebaseFirestoreException
                    && ((FirebaseFirestoreException) cause).getCode() == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                return Collections.emptyList();
            }
            throw new IllegalStateException("No se pudieron consultar los servicios solicitados.", error);
        }
    }

    /** Registra un consumo confirmado por el cliente durante una estadía activa. */
    @WorkerThread
    public static void agregar(int reservationId, Servicio service, int quantity) throws InterruptedException {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) throw new IllegalArgumentException("Inicia sesión para solicitar servicios.");
        if (reservationId <= 0 || service == null || quantity < 1 || quantity > 99) {
            throw new IllegalArgumentException("Selecciona un servicio y una cantidad válida.");
        }
        List<HotelOperationsCodec.ServiceLine> actuales = listar(reservationId);
        boolean yaExiste = false;
        int cantidadActual = 0;
        for (HotelOperationsCodec.ServiceLine line : actuales) {
            if (line.serviceId == service.id) {
                yaExiste = true;
                cantidadActual = line.quantity;
                break;
            }
        }
        if (!yaExiste && actuales.size() >= HotelOperationsCodec.MAX_SERVICIOS) {
            throw new IllegalArgumentException("Puedes solicitar hasta " + HotelOperationsCodec.MAX_SERVICIOS
                    + " servicios distintos por estadía.");
        }
        if (cantidadActual + quantity > 99) {
            throw new IllegalArgumentException("Se superó el máximo permitido (99) para este servicio.");
        }
        Map<String, Object> data = new HashMap<>();
        data.put("serviceId", (long) service.id);
        data.put("name", service.nombre);
        data.put("unitPrice", service.precio);
        data.put("quantity", (long) quantity);
        data.put("amount", service.precio * quantity);
        data.put("createdByUid", user.getUid());
        data.put("createdAt", FieldValue.serverTimestamp());
        try {
            Tasks.await(DB.collection("reservations")
                    .document(String.valueOf(reservationId))
                    .collection("consumptions")
                    .document()
                    .set(data));
        } catch (ExecutionException error) {
            Throwable cause = error;
            while (cause.getCause() != null) cause = cause.getCause();
            if (cause instanceof FirebaseFirestoreException
                    && ((FirebaseFirestoreException) cause).getCode() == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                throw new IllegalArgumentException(
                        "Firestore rechazó la solicitud. Publica el firestore.rules actualizado en Firebase Console.", error);
            }
            throw new IllegalStateException("No se pudo registrar el servicio. Revisa tu conexión.", error);
        }
    }

    /** Resumen legible para mostrar al cliente antes del cierre del checkout. */
    public static String resumenTexto(List<HotelOperationsCodec.ServiceLine> lines) {
        if (lines == null || lines.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (HotelOperationsCodec.ServiceLine line : lines) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(line.name).append(" × ").append(line.quantity)
                    .append(line.amount() <= 0
                            ? " · Gratuito"
                            : String.format(Locale.US, ": S/ %,.2f", line.amount()));
        }
        return sb.toString();
    }
}
