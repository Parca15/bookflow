package com.bookflow.automation.whatsapp;

import com.bookflow.automation.dto.AppointmentEventPayload;
import com.bookflow.automation.dto.AppointmentEventPayload.Appointment;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.stream.Collectors;

/** Textos de los avisos que se mandan por WhatsApp directo (sin plantillas de Meta). */
public final class WhatsappMessages {

    private static final Locale ES = Locale.forLanguageTag("es-CO");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ES);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", ES);

    private WhatsappMessages() {
    }

    public static String created(AppointmentEventPayload p, boolean botEnabled) {
        Appointment a = p.appointment();
        return "Hola " + firstName(a.client().name()) + " 👋\n"
            + "Tu cita en *" + p.company().name() + "* quedó agendada:\n\n"
            + details(a, true)
            + address(p)
            + (botEnabled ? "\n\nSi necesitas cancelarla, escribe *menu*." : "");
    }

    public static String rescheduled(AppointmentEventPayload p) {
        Appointment a = p.appointment();
        return "Hola " + firstName(a.client().name()) + ", tu cita en *" + p.company().name()
            + "* cambió de horario. Ahora es:\n\n"
            + details(a, true)
            + address(p);
    }

    public static String cancelled(AppointmentEventPayload p, boolean botEnabled) {
        Appointment a = p.appointment();
        return "Hola " + firstName(a.client().name()) + ", tu cita en *" + p.company().name()
            + "* del " + date(a.date()) + " a las " + TIME.format(a.startTime()) + " fue cancelada."
            + (botEnabled ? "\n\nSi quieres agendar otra, escribe *menu*." : "");
    }

    public static String cancelledUnpaidDeposit(AppointmentEventPayload p, boolean botEnabled) {
        Appointment a = p.appointment();
        return "Hola " + firstName(a.client().name()) + ", tu cita en *" + p.company().name()
            + "* del " + date(a.date()) + " a las " + TIME.format(a.startTime())
            + " se canceló porque no recibimos el abono a tiempo."
            + (botEnabled ? "\n\nSi quieres agendar de nuevo, escribe *menu*." : "");
    }

    public static String clientReminder(AppointmentEventPayload p, LocalDate today) {
        Appointment a = p.appointment();
        return "⏰ Recordatorio: " + firstName(a.client().name()) + ", tienes cita en *"
            + p.company().name() + "* " + relativeDay(a.date(), today) + ".\n\n"
            + details(a, true)
            + address(p);
    }

    public static String employeeReminder(AppointmentEventPayload p, LocalDate today) {
        Appointment a = p.appointment();
        return "⏰ Recordatorio para " + firstName(a.employee().name()) + ": tienes cita "
            + relativeDay(a.date(), today) + ".\n\n"
            + "👤 Cliente: " + a.client().name() + "\n"
            + details(a, false);
    }

    public static String test(String businessName) {
        return "✅ Mensaje de prueba de " + businessName + ". WhatsApp quedó conectado con Bookflow.";
    }

    // ------------------------------------------------------------------ helpers

    private static String details(Appointment a, boolean withEmployee) {
        StringBuilder sb = new StringBuilder();
        sb.append("📅 ").append(capitalize(date(a.date()))).append("\n");
        sb.append("🕒 ").append(TIME.format(a.startTime())).append("\n");
        if (withEmployee && a.employee() != null) {
            sb.append("💇 Con ").append(a.employee().name()).append("\n");
        }
        if (a.services() != null && !a.services().isEmpty()) {
            sb.append("✂️ ").append(a.services().stream()
                .map(AppointmentEventPayload.Service::name)
                .collect(Collectors.joining(", ")));
        }
        return sb.toString().stripTrailing();
    }

    private static String address(AppointmentEventPayload p) {
        String address = p.company().address();
        return address == null || address.isBlank() ? "" : "\n📍 " + address.trim();
    }

    static String relativeDay(LocalDate date, LocalDate today) {
        if (date.equals(today)) {
            return "hoy";
        }
        if (date.equals(today.plusDays(1))) {
            return "mañana";
        }
        return "el " + date(date);
    }

    private static String date(LocalDate date) {
        return DATE.format(date);
    }

    private static String firstName(String name) {
        if (name == null || name.isBlank()) {
            return "";
        }
        return name.trim().split("\\s+")[0];
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
