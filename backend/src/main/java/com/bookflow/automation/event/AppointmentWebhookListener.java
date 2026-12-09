package com.bookflow.automation.event;

import com.bookflow.automation.service.AppointmentNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Cuando la transacción que modificó la cita se confirma, envía el evento a n8n
 * en segundo plano para no frenar la respuesta al usuario.
 */
@Component
@RequiredArgsConstructor
public class AppointmentWebhookListener {

    private final AppointmentNotificationService notificationService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAppointmentChanged(AppointmentChangedEvent event) {
        notificationService.handle(event);
    }
}
