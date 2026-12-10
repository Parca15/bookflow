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
            + "* cambió. Así quedó:\n\n"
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
            + clientLine(a)
            + details(a, false);
    }

    public static String employeeCreated(AppointmentEventPayload p, LocalDate today) {
        Appointment a = p.appointment();
        return "📌 " + firstName(a.employee().name()) + ", tienes una cita nueva "
            + relativeDay(a.date(), today) + ".\n\n"
            + clientLine(a)
            + details(a, false);
    }

    public static String employeeRescheduled(AppointmentEventPayload p, LocalDate today) {
        Appointment a = p.appointment();
        return "🔄 " + firstName(a.employee().name()) + ", una de tus citas cambió. Ahora es "
            + relativeDay(a.date(), today) + ".\n\n"
            + clientLine(a)
            + details(a, false);
    }

    public static String employeeReassignedAway(AppointmentEventPayload p, AppointmentEventPayload.Person previous,
                                                LocalDate today) {
        Appointment a = p.appointment();
        return "↪️ " + firstName(previous.name()) + ", tu cita de " + relativeDay(a.date(), today)
            + " a las " + TIME.format(a.startTime()) + " con " + a.client().name()
            + " pasó a " + a.employee().name() + ".";
    }

    public static String employeeCancelled(AppointmentEventPayload p, LocalDate today) {
        Appointment a = p.appointment();
        return "❌ " + firstName(a.employee().name()) + ", se canceló tu cita de "
            + relativeDay(a.date(), today) + " a las " + TIME.format(a.startTime())
            + " con " + a.client().name() + ".";
    }

    public static String ratingRequest(AppointmentEventPayload p) {
        Appointment a = p.appointment();
        return "¡Gracias por visitarnos en *" + p.company().name() + "*, " + firstName(a.client().name()) + "! 💈\n\n"
            + "¿Cómo te fue" + (a.employee() == null ? "" : " con " + firstName(a.employee().name())) + "? "
            + "Responde con un número del *1* (malo) al *5* (excelente).";
    }

    public static String handoffRequested(String name, String phone) {
        return "🙋 *Un cliente quiere hablar con una persona*\n\n"
            + "👤 " + (name == null || name.isBlank() ? "Sin nombre" : name.trim()) + "\n"
            + "📱 +" + phone + "\n"
            + "https://wa.me/" + phone + "\n\n"
            + "Respóndele desde el WhatsApp del negocio. El bot no le contestará mientras tanto; "
            + "puedes devolverlo al bot desde el inicio de Bookflow.";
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

    private static String clientLine(Appointment a) {
        String phone = a.client().phone();
        return "👤 Cliente: " + a.client().name()
            + (phone == null || phone.isBlank() ? "" : " (" + phone.trim() + ")") + "\n";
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
