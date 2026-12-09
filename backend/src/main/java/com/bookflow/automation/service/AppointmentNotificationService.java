package com.bookflow.automation.service;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentStatus;
import com.bookflow.automation.config.AutomationProperties;
import com.bookflow.automation.dto.AppointmentEventPayload;
import com.bookflow.automation.entity.CompanyIntegration;
import com.bookflow.automation.event.AppointmentChangedEvent;
import com.bookflow.automation.event.AppointmentEventType;
import com.bookflow.automation.repository.AutomationAppointmentRepository;
import com.bookflow.automation.repository.CompanyIntegrationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Arma y envía a n8n los eventos de citas y los recordatorios programados.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AppointmentNotificationService {

    private final AutomationAppointmentRepository appointmentRepository;
    private final CompanyIntegrationRepository integrationRepository;
    private final AppointmentPayloadFactory payloadFactory;
    private final WebhookSender webhookSender;
    private final AutomationProperties properties;
    private final TransactionTemplate transactionTemplate;

    public void handle(AppointmentChangedEvent event) {
        if (event.type() == AppointmentEventType.RESCHEDULED) {
            // La cita cambió de hora: el recordatorio debe volver a enviarse.
            transactionTemplate.executeWithoutResult(status ->
                appointmentRepository.clearReminder(event.appointmentId())
            );
        }

        buildPayload(event.appointmentId(), event.type())
            .ifPresent(webhookSender::send);
    }

    /**
     * Busca citas que empiezan dentro de las próximas {@code reminderHoursBefore} horas
     * y que aún no tienen recordatorio, y envía {@code appointment.reminder} a n8n.
     */
    @Scheduled(
        initialDelayString = "${automation.reminder-initial-delay-ms:60000}",
        fixedDelayString = "${automation.reminder-check-interval-ms:900000}"
    )
    public void sendDueReminders() {
        if (!properties.webhookConfigured()) {
            return;
        }

        List<Long> companyIds = integrationRepository.findEnabledCompanyIds();
        if (companyIds.isEmpty()) {
            return;
        }

        ZonedDateTime now = ZonedDateTime.now(properties.zoneId());
        LocalDateTime nowLocal = now.toLocalDateTime();
        LocalDateTime limit = nowLocal.plusHours(properties.getReminderHoursBefore());

        List<Long> candidates = appointmentRepository.findReminderCandidateIds(
            companyIds,
            AppointmentStatus.SCHEDULED,
            nowLocal.toLocalDate(),
            limit.toLocalDate()
        );

        for (Long id : candidates) {
            Optional<AppointmentEventPayload> payload = transactionTemplate.execute(status ->
                appointmentRepository.findDetailedById(id)
                    .filter(a -> isWithin(a, nowLocal, limit))
                    .flatMap(a -> toPayload(a, AppointmentEventType.REMINDER))
            );

            if (payload != null && payload.isPresent() && webhookSender.send(payload.get())) {
                transactionTemplate.executeWithoutResult(status ->
                    appointmentRepository.markReminderSent(id, LocalDateTime.now(properties.zoneId()))
                );
            }
        }
    }

    static boolean isWithin(Appointment appointment, LocalDateTime from, LocalDateTime to) {
        LocalDateTime start = LocalDateTime.of(appointment.getAppointmentDate(), appointment.getStartTime());
        return start.isAfter(from) && !start.isAfter(to);
    }

    private Optional<AppointmentEventPayload> buildPayload(Long appointmentId, AppointmentEventType type) {
        Optional<AppointmentEventPayload> result = transactionTemplate.execute(status ->
            appointmentRepository.findDetailedById(appointmentId)
                .flatMap(a -> toPayload(a, type))
        );
        return result == null ? Optional.empty() : result;
    }

    private Optional<AppointmentEventPayload> toPayload(Appointment appointment, AppointmentEventType type) {
        Optional<CompanyIntegration> integration =
            integrationRepository.findByCompanyId(appointment.getCompany().getId())
                .filter(CompanyIntegration::isEnabled);

        if (integration.isEmpty()) {
            return Optional.empty();
        }
        if (appointment.getAppointmentDate().isBefore(LocalDate.now(properties.zoneId()).minusDays(1))) {
            // Cambios sobre citas viejas (p. ej. cerrar el día anterior) no se notifican.
            return Optional.empty();
        }
        return Optional.of(payloadFactory.build(appointment, integration.get(), type));
    }
}
