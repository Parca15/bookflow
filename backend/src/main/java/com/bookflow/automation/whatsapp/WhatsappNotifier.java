package com.bookflow.automation.whatsapp;

import com.bookflow.automation.dto.AppointmentEventPayload;
import com.bookflow.automation.entity.CompanyIntegration;
import com.bookflow.automation.event.AppointmentEventType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Envía los avisos de citas directo por el proveedor de WhatsApp de la empresa:
 * confirmación, cambio y cancelación al cliente y al profesional, y el recordatorio a ambos.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WhatsappNotifier {

    private final WhatsappProviders providers;
    private final SelfServiceCancellations selfServiceCancellations;

    /**
     * Citas de las que el profesional ya recibió "cita nueva" o "cambió" y cuándo. Si la cita
     * cae dentro de la ventana del recordatorio, ese aviso ya le sirve y no se le repite.
     */
    private final Map<Long, Instant> employeeNotified = new ConcurrentHashMap<>();

    /**
     * Avisa al cliente y al profesional de un cambio en la cita.
     * Devuelve true si salió algún mensaje.
     */
    public boolean notifyEvent(CompanyIntegration integration, AppointmentEventType type, AppointmentEventPayload payload) {
        return notifyEvent(integration, type, payload, null);
    }

    /**
     * Igual que {@link #notifyEvent(CompanyIntegration, AppointmentEventType, AppointmentEventPayload)};
     * {@code previousEmployee} es quien tenía la cita antes, si se la pasaron a otro profesional.
     */
    public boolean notifyEvent(CompanyIntegration integration, AppointmentEventType type,
                               AppointmentEventPayload payload, AppointmentEventPayload.Person previousEmployee) {
        if (!integration.directWhatsappActive()) {
            return false;
        }
        // Se consume siempre, aunque el aviso al cliente esté apagado, para no dejar marcas viejas.
        boolean cancelledByClient = (type == AppointmentEventType.CANCELLED || type == AppointmentEventType.RESCHEDULED)
            && selfServiceCancellations.consume(payload.appointment().id());
        boolean sent = notifyClient(integration, type, payload, cancelledByClient);
        return notifyEmployee(integration, type, payload, previousEmployee) | sent;
    }

    private boolean notifyClient(CompanyIntegration integration, AppointmentEventType type,
                                 AppointmentEventPayload payload, boolean cancelledByClient) {
        String text = switch (type) {
            case CREATED -> integration.isNotifyCreated()
                // Si la cita la agendó el propio cliente por el bot, el bot ya le confirmó.
                && !"WHATSAPP".equals(payload.appointment().source())
                ? WhatsappMessages.created(payload, integration.isBotEnabled()) : null;
            // Si la movió el propio cliente desde el bot, el bot ya se lo confirmó.
            case RESCHEDULED -> integration.isNotifyRescheduled() && !cancelledByClient
                ? WhatsappMessages.rescheduled(payload) : null;
            // Se canceló sola por no pagar el abono: siempre se le explica al cliente.
            case CANCELLED -> selfServiceCancellations.consumeUnpaidDeposit(payload.appointment().id())
                ? WhatsappMessages.cancelledUnpaidDeposit(payload, integration.isBotEnabled())
                // Si la canceló el propio cliente desde el bot, el bot ya se lo confirmó.
                : integration.isNotifyCancelled() && !cancelledByClient
                ? WhatsappMessages.cancelled(payload, integration.isBotEnabled()) : null;
            default -> null;
        };
        return text != null && send(integration, payload.appointment().client().whatsapp(), text);
    }

    /** El profesional se entera de toda cita que le agendan, le cambian o le cancelan. */
    private boolean notifyEmployee(CompanyIntegration integration, AppointmentEventType type,
                                   AppointmentEventPayload payload, AppointmentEventPayload.Person previousEmployee) {
        AppointmentEventPayload.Person employee = payload.appointment().employee();
        if (!integration.isNotifyEmployee() || employee == null) {
            return false;
        }
        LocalDate today = LocalDate.now();
        boolean reassigned = type == AppointmentEventType.RESCHEDULED && previousEmployee != null;
        boolean sent = reassigned
            && send(integration, previousEmployee.whatsapp(),
                WhatsappMessages.employeeReassignedAway(payload, previousEmployee, today));
        String text = switch (type) {
            case CREATED -> WhatsappMessages.employeeCreated(payload, today);
            // Para quien la recibe de otro profesional es una cita nueva.
            case RESCHEDULED -> reassigned
                ? WhatsappMessages.employeeCreated(payload, today)
                : WhatsappMessages.employeeRescheduled(payload, today);
            case CANCELLED -> WhatsappMessages.employeeCancelled(payload, today);
            default -> null;
        };
        if (text != null && send(integration, employee.whatsapp(), text)) {
            sent = true;
            if (type != AppointmentEventType.CANCELLED) {
                Instant now = Instant.now();
                employeeNotified.values().removeIf(at -> at.isBefore(now.minus(Duration.ofHours(72))));
                employeeNotified.put(payload.appointment().id(), now);
            }
        }
        return sent;
    }

    /**
     * Recordatorio al cliente y al profesional (según las preferencias de la empresa).
     * Devuelve cuántos mensajes salieron.
     */
    public int sendReminder(CompanyIntegration integration, AppointmentEventPayload payload, LocalDate today) {
        if (!integration.directWhatsappActive()) {
            return 0;
        }
        int sent = 0;
        if (integration.isRemindClient()
            && send(integration, payload.appointment().client().whatsapp(),
                WhatsappMessages.clientReminder(payload, today))) {
            sent++;
        }
        AppointmentEventPayload.Person employee = payload.appointment().employee();
        if (integration.isRemindEmployee() && employee != null
            && !recentlyNotified(payload.appointment().id(), integration.getReminderHoursBefore())
            && send(integration, employee.whatsapp(), WhatsappMessages.employeeReminder(payload, today))) {
            sent++;
        }
        return sent;
    }

    /** El profesional ya se enteró de la cita dentro de la ventana del recordatorio. */
    private boolean recentlyNotified(Long appointmentId, int reminderHoursBefore) {
        Instant at = employeeNotified.get(appointmentId);
        return at != null && at.isAfter(Instant.now().minus(Duration.ofHours(reminderHoursBefore)));
    }

    /** true si el mensaje salió; los errores se registran y no se propagan. */
    public boolean send(CompanyIntegration integration, String number, String text) {
        if (number == null || number.isBlank()) {
            return false;
        }
        Optional<WhatsappProvider> provider = providers.get(integration.getWhatsappProvider());
        if (provider.isEmpty() || !provider.get().configured()) {
            return false;
        }
        try {
            provider.get().sendText(integration.getWhatsappInstance(), number, text);
            return true;
        } catch (WhatsappProviderException e) {
            log.warn("WhatsApp: no se pudo enviar a {} (instancia {}): {}",
                mask(number), integration.getWhatsappInstance(), e.getMessage());
            return false;
        }
    }

    static String mask(String number) {
        return number.length() <= 4 ? "****" : "****" + number.substring(number.length() - 4);
    }
}
