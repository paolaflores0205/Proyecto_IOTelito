package com.example.proyecto_iotelito.ui.pago;

import android.content.ContentValues;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;

import com.example.proyecto_iotelito.data.ComprobanteCheckout;
import com.example.proyecto_iotelito.data.hoteladmin.HotelOperationsCodec;
import com.example.proyecto_iotelito.model.Reserva;

import java.io.IOException;
import java.io.OutputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Genera y guarda el comprobante de checkout en Descargas usando PdfDocument nativo. */
public final class ComprobantePdfGenerator {
    private static final int PAGE_WIDTH = 595;
    private static final int PAGE_HEIGHT = 842;
    private static final int MARGIN = 44;

    private ComprobantePdfGenerator() { }

    public static Uri guardarEnDescargas(Context context, Reserva reserva, String hotelNombre,
                                         ComprobanteCheckout receipt) throws IOException {
        PdfDocument pdf = new PdfDocument();
        PdfDocument.Page page = pdf.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create());
        try {
            dibujar(page.getCanvas(), reserva, hotelNombre, receipt);
            pdf.finishPage(page);

            String safeCode = (reserva.codigo != null && !reserva.codigo.trim().isEmpty())
                    ? reserva.codigo.replaceAll("[^A-Za-z0-9_-]", "_")
                    : String.valueOf(reserva.id);
            String fileName = "Comprobante_IoTelito_" + safeCode + ".pdf";

            ContentValues values = new ContentValues();
            values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
            values.put(MediaStore.Downloads.MIME_TYPE, "application/pdf");
            values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            values.put(MediaStore.Downloads.IS_PENDING, 1);

            Uri uri = context.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) {
                throw new IOException("No se pudo crear el archivo PDF en Descargas.");
            }
            try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IOException("No se pudo escribir el archivo PDF.");
                pdf.writeTo(out);
            } catch (IOException error) {
                context.getContentResolver().delete(uri, null, null);
                throw error;
            }
            ContentValues ready = new ContentValues();
            ready.put(MediaStore.Downloads.IS_PENDING, 0);
            context.getContentResolver().update(uri, ready, null, null);
            return uri;
        } finally {
            pdf.close();
        }
    }

    private static void dibujar(Canvas c, Reserva reserva, String hotelNombre, ComprobanteCheckout receipt) {
        int navy = Color.parseColor("#071A33");
        int teal = Color.parseColor("#00C2A8");
        int accentDark = Color.parseColor("#007F70");
        int textPrimary = Color.parseColor("#071A33");
        int textSecondary = Color.parseColor("#4A5D74");
        int dividerColor = Color.parseColor("#E2E8F0");
        int surfaceTint = Color.parseColor("#F8FAFC");
        int dangerText = Color.parseColor("#B91C1C");

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setColor(dividerColor);
        line.setStrokeWidth(1f);

        // Encabezado navy
        fill.setColor(navy);
        c.drawRect(0, 0, PAGE_WIDTH, 112, fill);
        fill.setColor(teal);
        c.drawRect(0, 112, PAGE_WIDTH, 117, fill);

        Paint brand = textPaint(Color.WHITE, 24, true);
        c.drawText("IoTelito", MARGIN, 52, brand);
        Paint subBrand = textPaint(teal, 12, true);
        c.drawText("COMPROBANTE DE CHECKOUT", MARGIN, 76, subBrand);

        String fecha = Instant.ofEpochMilli(receipt.fecha)
                .atZone(ZoneId.of("America/Lima"))
                .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
        Paint metaRight = textPaint(Color.WHITE, 11, false);
        metaRight.setTextAlign(Paint.Align.RIGHT);
        c.drawText("N.º DEMO-" + reserva.id, PAGE_WIDTH - MARGIN, 50, metaRight);
        c.drawText("Emitido: " + fecha, PAGE_WIDTH - MARGIN, 70, metaRight);

        float y = 148;
        Paint section = textPaint(accentDark, 11, true);
        Paint label = textPaint(textSecondary, 11, false);
        Paint value = textPaint(textPrimary, 11, true);
        Paint valueRight = textPaint(textPrimary, 11, true);
        valueRight.setTextAlign(Paint.Align.RIGHT);

        // Datos de la estadía
        c.drawText("DATOS DE LA RESERVA", MARGIN, y, section);
        y += 18;
        y = drawRow(c, "Hotel", hotelNombre, y, label, valueRight);
        y = drawRow(c, "Código de reserva", reserva.codigo != null ? reserva.codigo : "#" + reserva.id, y, label, valueRight);
        y = drawRow(c, "Habitación", reserva.roomName + " · " + reserva.roomNumber, y, label, valueRight);
        y = drawRow(c, "Fechas", reserva.rangoFechasTexto() + " (" + reserva.noches + " noches)", y, label, valueRight);
        y = drawRow(c, "Medio de pago", receipt.tarjeta, y, label, valueRight);

        y += 10;
        c.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, line);
        y += 24;

        // Desglose de cobro
        c.drawText("DESGLOSE DEL COBRO", MARGIN, y, section);
        y += 20;

        // Alojamiento
        y = drawRow(c, "Alojamiento", money(receipt.base), y, label, valueRight);

        // Servicios adicionales
        if (receipt.servicios > 0 || !receipt.lineasServicios.isEmpty()) {
            y += 6;
            c.drawText("Servicios adicionales", MARGIN, y, textPaint(textPrimary, 11, true));
            Paint servSub = textPaint(accentDark, 11, true);
            servSub.setTextAlign(Paint.Align.RIGHT);
            c.drawText(money(receipt.servicios), PAGE_WIDTH - MARGIN, y, servSub);
            y += 18;
            Paint itemLabel = textPaint(textSecondary, 10.5f, false);
            Paint itemRight = textPaint(textSecondary, 10.5f, false);
            itemRight.setTextAlign(Paint.Align.RIGHT);
            for (HotelOperationsCodec.ServiceLine sl : receipt.lineasServicios) {
                y = drawRow(c, "  • " + sl.name + " × " + sl.quantity, money(sl.amount()), y, itemLabel, itemRight);
            }
        } else {
            y = drawRow(c, "Servicios adicionales", money(0), y, label, valueRight);
        }

        // Cargo por daños
        if (receipt.extra > 0) {
            y += 6;
            c.drawText("Cargo por daños", MARGIN, y, textPaint(dangerText, 11, true));
            Paint extraRight = textPaint(dangerText, 11, true);
            extraRight.setTextAlign(Paint.Align.RIGHT);
            c.drawText(money(receipt.extra), PAGE_WIDTH - MARGIN, y, extraRight);
            y += 18;
            Paint notePaint = textPaint(textSecondary, 10f, false);
            if (!receipt.motivo.trim().isEmpty()) {
                y = drawWrapped(c, "  Motivo: " + receipt.motivo.trim(), MARGIN, y, PAGE_WIDTH - 2 * MARGIN, notePaint);
            }
            if (!receipt.observacion.trim().isEmpty()) {
                y = drawWrapped(c, "  Observación: " + receipt.observacion.trim(), MARGIN, y, PAGE_WIDTH - 2 * MARGIN, notePaint);
            }
        } else {
            y = drawRow(c, "Cargo por daños", money(0), y, label, valueRight);
        }

        // Caja Total Final
        y += 14;
        fill.setColor(navy);
        RectF totalBox = new RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 48);
        c.drawRoundRect(totalBox, 8, 8, fill);
        c.drawText("MONTO TOTAL COBRADO", MARGIN + 16, y + 29, textPaint(Color.WHITE, 12, true));
        Paint totalVal = textPaint(teal, 17, true);
        totalVal.setTextAlign(Paint.Align.RIGHT);
        c.drawText(money(receipt.total), PAGE_WIDTH - MARGIN - 16, y + 31, totalVal);
        y += 72;

        // Valoración del huésped
        if (reserva.valoracion != null || (reserva.observaciones != null && !reserva.observaciones.trim().isEmpty())) {
            fill.setColor(surfaceTint);
            float boxTop = y;
            float contentY = y + 22;
            List<String> obsLines = new ArrayList<>();
            Paint obsPaint = textPaint(textSecondary, 10.5f, false);
            if (reserva.observaciones != null && !reserva.observaciones.trim().isEmpty()) {
                obsLines = wrap(reserva.observaciones.trim(), obsPaint, PAGE_WIDTH - 2 * MARGIN - 32);
            }
            float boxHeight = 36 + (reserva.valoracion != null ? 18 : 0) + obsLines.size() * 15 + 12;
            c.drawRoundRect(new RectF(MARGIN, boxTop, PAGE_WIDTH - MARGIN, boxTop + boxHeight), 8, 8, fill);
            c.drawText("VALORACIÓN DEL HUÉSPED", MARGIN + 16, contentY, section);
            contentY += 18;
            if (reserva.valoracion != null) {
                c.drawText("Calificación: " + reserva.valoracion + " / 5 estrellas", MARGIN + 16, contentY, value);
                contentY += 16;
            }
            for (String l : obsLines) {
                c.drawText(l, MARGIN + 16, contentY, obsPaint);
                contentY += 15;
            }
        }

        // Pie de página
        c.drawLine(MARGIN, PAGE_HEIGHT - 64, PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 64, line);
        Paint footer = textPaint(textSecondary, 9.5f, false);
        footer.setTextAlign(Paint.Align.CENTER);
        c.drawText("IoTelito · Operación simulada de demostración. Este documento no es un comprobante tributario.",
                PAGE_WIDTH / 2f, PAGE_HEIGHT - 44, footer);
    }

    private static float drawRow(Canvas c, String left, String right, float y, Paint pLeft, Paint pRight) {
        c.drawText(left, MARGIN, y, pLeft);
        c.drawText(right, PAGE_WIDTH - MARGIN, y, pRight);
        return y + 20;
    }

    private static float drawWrapped(Canvas c, String text, float x, float y, float maxWidth, Paint paint) {
        for (String line : wrap(text, paint, maxWidth)) {
            c.drawText(line, x, y, paint);
            y += 15;
        }
        return y;
    }

    private static List<String> wrap(String text, Paint paint, float maxWidth) {
        List<String> lines = new ArrayList<>();
        String[] words = text.split("\\s+");
        StringBuilder current = new StringBuilder();
        for (String word : words) {
            String candidate = current.length() == 0 ? word : current + " " + word;
            if (paint.measureText(candidate) <= maxWidth) {
                current = new StringBuilder(candidate);
            } else {
                if (current.length() > 0) lines.add(current.toString());
                current = new StringBuilder(word);
            }
        }
        if (current.length() > 0) lines.add(current.toString());
        return lines;
    }

    private static Paint textPaint(int color, float size, boolean bold) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setTextSize(size);
        p.setTypeface(Typeface.create(Typeface.SANS_SERIF, bold ? Typeface.BOLD : Typeface.NORMAL));
        return p;
    }

    private static String money(double value) {
        return String.format(Locale.US, "S/ %,.2f", value);
    }
}
