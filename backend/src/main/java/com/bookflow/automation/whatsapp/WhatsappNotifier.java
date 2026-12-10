package com.bookflow.automation.whatsapp;

import com.bookflow.automation.dto.AppointmentEventPayload;
import com.bookflow.automation.entity.CompanyIntegration;
import com.bookflow.automation.event.AppointmentEventType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Envía los avisos de citas directo por el proveedor de WhatsApp de la empresa:
 * confirmación, cambio y cancelación al cliente, y el recordatorio al cliente y al profesional.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WhatsappNotifier {

    private final WhatsappProviders providers;
    private final SelfServiceCancellations selfServiceCancellations;

    /** Avisa al cliente de un cambio en su cita. Devuelve true si salió algún mensaje. */
    public boolean notifyEvent(CompanyIntegration integration, AppointmentEventType type, AppointmentEventPayload payload) {
        if (!integration.directWhatsappActive()) {
            return false;
        }
        String text = switch (type) {
            case CREATED -> integration.isNotifyCreated()
                // Si la cita la agendó el propio cliente por el bot, el bot ya le confirmó.
                && !"WHATSAPP".equals(payload.appointment().source())
                ? WhatsappMessages.created(payload, integration.isBotEnabled()) : null;
            case RESCHEDULED -> integration.isNotifyRescheduled() ? WhatsappMessages.rescheduled(payload) : null;
            // Se canceló sola por no pagar el abono: siempre se le explica al cliente.
            case CANCELLED -> selfServiceCancellations.consumeUnpaidDeposit(payload.appointment().id())
                ? WhatsappMessages.cancelledUnpaidDeposit(payload, integration.isBotEnabled())
                : integration.isNotifyCancelled()
                // Si la canceló el propio cliente desde el bot, el bot ya se lo confirmó.
                && !selfServiceCancellations.consume(payload.appointment().id())
                ? WhatsappMessages.cancelled(payload, integration.isBotEnabled()) : null;
            default -> null;
        };
        if (text == null) {
            return false;
        }
        return send(integration, payload.appointment().client().whatsapp(), text);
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
            && send(integration, employee.whatsapp(), WhatsappMessages.employeeReminder(payload, today))) {
            sent++;
        }
        return sent;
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
