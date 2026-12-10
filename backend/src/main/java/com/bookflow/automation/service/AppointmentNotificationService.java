package com.bookflow.automation.service;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentStatus;
import com.bookflow.automation.config.AutomationProperties;
import com.bookflow.automation.dto.AppointmentEventPayload;
import com.bookflow.automation.entity.CompanyIntegration;
import com.bookflow.automation.event.AppointmentChangedEvent;
import com.bookflow.automation.event.AppointmentEventType;
import com.bookflow.automation.repository.AppointmentRatingRepository;
import com.bookflow.automation.repository.AutomationAppointmentRepository;
import com.bookflow.automation.repository.CompanyIntegrationRepository;
import com.bookflow.automation.whatsapp.WhatsappMessages;
import com.bookflow.automation.whatsapp.WhatsappNotifier;
import com.bookflow.automation.whatsapp.WhatsappProperties;
import com.bookflow.employee.repository.EmployeeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Avisos de citas y recordatorios programados. Cada empresa puede recibirlos por dos vías:
 * el webhook de n8n (si hay {@code AUTOMATION_WEBHOOK_URL} y la integración está activa) y
 * WhatsApp directo por su proveedor (Evolution API) si lo vinculó en "Configuración del negocio".
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AppointmentNotificationService {

    private final AutomationAppointmentRepository appointmentRepository;
    private final CompanyIntegrationRepository integrationRepository;
    private final AppointmentPayloadFactory payloadFactory;
    private final EmployeeRepository employeeRepository;
    private final WhatsappMenuBotService menuBot;
    private final AppointmentRatingRepository ratingRepository;
    private final WebhookSender webhookSender;
    private final WhatsappNotifier whatsappNotifier;
    private final AutomationProperties properties;
    private final WhatsappProperties whatsappProperties;
    private final TransactionTemplate transactionTemplate;

    /** Datos de la cita armados dentro de la transacción, listos para enviar fuera de ella. */
    record Prepared(
        CompanyIntegration integration,
        AppointmentEventPayload payload,
        AppointmentEventPayload.Person previousEmployee
    ) {
    }

    public void handle(AppointmentChangedEvent event) {
        if (event.type() == AppointmentEventType.RESCHEDULED) {
            // La cita cambió de hora: el recordatorio debe volver a enviarse.
            transactionTemplate.executeWithoutResult(status ->
                appointmentRepository.clearReminder(event.appointmentId())
            );
        }

        prepare(event.appointmentId(), event.type(), event.previousEmployeeId()).ifPresent(p -> {
            if (sendsToN8n(p.integration())) {
                webhookSender.send(p.payload());
            }
            whatsappNotifier.notifyEvent(p.integration(), event.type(), p.payload(), p.previousEmployee());
            if (event.type() == AppointmentEventType.COMPLETED) {
                askForRating(p);
            }
        });
    }

    /** Al completarse la cita, el bot le pide al cliente una calificación de 1 a 5. */
    private void askForRating(Prepared p) {
        CompanyIntegration integration = p.integration();
        AppointmentEventPayload.Appointment a = p.payload().appointment();
        String phone = a.client().whatsapp();
        if (!integration.directWhatsappActive() || !integration.isAskRating() || !integration.isBotEnabled()
            || phone == null || ratingRepository.existsByAppointmentId(a.id())) {
            return;
        }
        Boolean waiting = transactionTemplate.execute(status ->
            menuBot.expectRating(p.payload().company().id(), phone, a.id()));
        if (Boolean.TRUE.equals(waiting)) {
            whatsappNotifier.send(integration, phone, WhatsappMessages.ratingRequest(p.payload()));
        }
    }

    /**
     * Busca citas que empiezan dentro de las próximas N horas (N por empresa) y que aún no
     * tienen recordatorio, y lo envía al cliente y al profesional.
     */
    @Scheduled(
        initialDelayString = "${automation.reminder-initial-delay-ms:60000}",
        fixedDelayString = "${automation.reminder-check-interval-ms:900000}"
    )
    public void sendDueReminders() {
        List<CompanyIntegration> integrations =
            integrationRepository.findReminderIntegrations(properties.webhookConfigured());
        if (integrations.isEmpty()) {
            return;
        }

        LocalDateTime now = LocalDateTime.now(properties.zoneId());
        for (CompanyIntegration integration : integrations) {
            try {
                sendRemindersFor(integration, now);
            } catch (RuntimeException e) {
                log.warn("Recordatorios: falló la empresa {}: {}", integration.getId(), e.getMessage());
            }
        }
    }

    private void sendRemindersFor(CompanyIntegration integration, LocalDateTime now) {
        int hours = integration.directWhatsappActive()
            ? integration.getReminderHoursBefore()
            : properties.getReminderHoursBefore();
        LocalDateTime limit = now.plusHours(hours);
        // El proxy perezoso de la empresa devuelve su id sin ir a la base de datos.
        Long companyId = integration.getCompany().getId();

        List<Long> candidates = appointmentRepository.findReminderCandidateIds(
            List.of(companyId),
            AppointmentStatus.SCHEDULED,
            now.toLocalDate(),
            limit.toLocalDate()
        );

        for (Long id : candidates) {
            Optional<AppointmentEventPayload> payload = Optional.ofNullable(transactionTemplate.execute(status ->
                appointmentRepository.findDetailedById(id)
                    .filter(a -> isWithin(a, now, limit))
                    .map(a -> payloadFactory.build(a, integration, AppointmentEventType.REMINDER))
            )).flatMap(o -> o);

            if (payload.isEmpty()) {
                continue;
            }

            boolean delivered = false;
            if (sendsToN8n(integration)) {
                delivered = webhookSender.send(payload.get());
            }
            int direct = whatsappNotifier.sendReminder(integration, payload.get(), now.toLocalDate());
            delivered |= direct > 0;

            if (delivered) {
                transactionTemplate.executeWithoutResult(status ->
                    appointmentRepository.markReminderSent(id, LocalDateTime.now(properties.zoneId()))
                );
            }
            if (direct > 0) {
                pause();
            }
        }
    }

    static boolean isWithin(Appointment appointment, LocalDateTime from, LocalDateTime to) {
        LocalDateTime start = LocalDateTime.of(appointment.getAppointmentDate(), appointment.getStartTime());
        return start.isAfter(from) && !start.isAfter(to);
    }

    private boolean sendsToN8n(CompanyIntegration integration) {
        return properties.webhookConfigured() && integration.isEnabled();
    }

    private Optional<Prepared> prepare(Long appointmentId, AppointmentEventType type, Long previousEmployeeId) {
        Optional<Prepared> result = transactionTemplate.execute(status ->
            appointmentRepository.findDetailedById(appointmentId).flatMap(a -> {
                Optional<CompanyIntegration> integration =
                    integrationRepository.findByCompanyId(a.getCompany().getId())
                        .filter(ci -> sendsToN8n(ci) || ci.directWhatsappActive());
                if (integration.isEmpty()) {
                    return Optional.empty();
                }
                if (a.getAppointmentDate().isBefore(LocalDate.now(properties.zoneId()).minusDays(1))) {
                    // Cambios sobre citas viejas (p. ej. cerrar el día anterior) no se notifican.
                    return Optional.empty();
                }
                AppointmentEventPayload.Person previousEmployee = previousEmployeeId == null ? null
                    : employeeRepository.findById(previousEmployeeId)
                        .map(e -> new AppointmentEventPayload.Person(e.getId(), e.getName(), e.getPhone(),
                            PhoneNumbers.toWhatsapp(e.getPhone(), properties.getDefaultCountryCode())))
                        .orElse(null);
                return Optional.of(new Prepared(
                    integration.get(),
                    payloadFactory.build(a, integration.get(), type),
                    previousEmployee
                ));
            })
        );
        return result == null ? Optional.empty() : result;
    }

    private void pause() {
        long delay = whatsappProperties.getSendDelayMs();
        if (delay <= 0) {
            return;
        }
        try {
            Thread.sleep(delay);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
