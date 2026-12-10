package com.bookflow.automation.event;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentStatus;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.PostUpdate;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Detecta cambios relevantes en las citas (creación, reprogramación, cancelación,
 * finalización) y publica un {@link AppointmentChangedEvent}. El envío a n8n ocurre
 * después del commit, en {@link AppointmentWebhookListener}.
 *
 * Hibernate obtiene este listener del contenedor de Spring, por eso puede recibir
 * dependencias por constructor.
 */
@Component
@RequiredArgsConstructor
public class AppointmentEntityListener {

    private final ApplicationEventPublisher publisher;

    @PostLoad
    public void onLoad(Appointment appointment) {
        snapshot(appointment);
    }

    @PostPersist
    public void onCreate(Appointment appointment) {
        publish(appointment, AppointmentEventType.CREATED);
        snapshot(appointment);
    }

    @PostUpdate
    public void onUpdate(Appointment appointment) {
        AppointmentEventType type = detectChange(appointment);
        if (type != null) {
            publish(appointment, type);
        }
        snapshot(appointment);
    }

    static AppointmentEventType detectChange(Appointment appointment) {
        AppointmentStatus previous = appointment.getLoadedStatus();
        AppointmentStatus current = appointment.getStatus();

        if (previous != current) {
            if (current == AppointmentStatus.CANCELLED) {
                // Anular una cita ya completada (p. ej. para devolver el pago) no se le avisa al
                // cliente: el servicio ya se prestó y un "tu cita fue cancelada" lo confundiría.
                return previous == AppointmentStatus.COMPLETED ? null : AppointmentEventType.CANCELLED;
            }
            if (current == AppointmentStatus.COMPLETED) {
                return AppointmentEventType.COMPLETED;
            }
        }

        boolean moved =
            !Objects.equals(appointment.getLoadedDate(), appointment.getAppointmentDate())
                || !Objects.equals(appointment.getLoadedStartTime(), appointment.getStartTime());

        if ((moved || reassigned(appointment)) && current == AppointmentStatus.SCHEDULED) {
            return AppointmentEventType.RESCHEDULED;
        }

        // Cambios de cupón, notas o la marca de recordatorio no generan notificación.
        return null;
    }

    private void publish(Appointment appointment, AppointmentEventType type) {
        if (appointment.getId() == null || appointment.getCompany() == null) {
            return;
        }
        publisher.publishEvent(
            new AppointmentChangedEvent(
                appointment.getId(),
                appointment.getCompany().getId(),
                type,
                type == AppointmentEventType.RESCHEDULED && reassigned(appointment)
                    ? appointment.getLoadedEmployeeId() : null
            )
        );
    }

    /** La cita pasó a otro profesional. */
    static boolean reassigned(Appointment appointment) {
        return appointment.getLoadedEmployeeId() != null
            && !Objects.equals(appointment.getLoadedEmployeeId(), employeeId(appointment));
    }

    private static Long employeeId(Appointment appointment) {
        return appointment.getEmployee() == null ? null : appointment.getEmployee().getId();
    }

    private static void snapshot(Appointment appointment) {
        appointment.setLoadedStatus(appointment.getStatus());
        appointment.setLoadedDate(appointment.getAppointmentDate());
        appointment.setLoadedStartTime(appointment.getStartTime());
        appointment.setLoadedEmployeeId(employeeId(appointment));
    }
}
