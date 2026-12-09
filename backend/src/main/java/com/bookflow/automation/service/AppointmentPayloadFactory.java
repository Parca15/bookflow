package com.bookflow.automation.service;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentItem;
import com.bookflow.automation.config.AutomationProperties;
import com.bookflow.automation.dto.AppointmentEventPayload;
import com.bookflow.automation.entity.CompanyIntegration;
import com.bookflow.automation.event.AppointmentEventType;
import com.bookflow.client.entity.Client;
import com.bookflow.employee.entity.Employee;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class AppointmentPayloadFactory {

    private final AutomationProperties properties;

    /** Debe llamarse dentro de una transacción: recorre relaciones perezosas. */
    public AppointmentEventPayload build(
        Appointment appointment,
        CompanyIntegration integration,
        AppointmentEventType type
    ) {
        Client client = appointment.getClient();
        Employee employee = appointment.getEmployee();

        List<AppointmentEventPayload.Service> services = appointment.getServices()
            .stream()
            .map(this::toService)
            .toList();

        BigDecimal total = appointment.getServices()
            .stream()
            .map(AppointmentItem::getPrice)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (appointment.getCouponDiscountAmount() != null) {
            total = total.subtract(appointment.getCouponDiscountAmount()).max(BigDecimal.ZERO);
        }

        return new AppointmentEventPayload(
            type.value(),
            UUID.randomUUID().toString(),
            OffsetDateTime.now(properties.zoneId()),
            new AppointmentEventPayload.Company(
                appointment.getCompany().getId(),
                appointment.getCompany().getBusinessName(),
                appointment.getCompany().getPhone(),
                integration.getWhatsappPhoneNumberId(),
                appointment.getCompany().getAddress()
            ),
            new AppointmentEventPayload.Appointment(
                appointment.getId(),
                appointment.getAppointmentDate(),
                appointment.getStartTime(),
                appointment.getEndTime(),
                appointment.getStatus().name(),
                appointment.getSource() == null ? "APP" : appointment.getSource().name(),
                appointment.getNotes(),
                new AppointmentEventPayload.Person(
                    client.getId(),
                    (client.getFirstName() + " " + client.getLastName()).trim(),
                    client.getPhone(),
                    PhoneNumbers.toWhatsapp(client.getPhone(), properties.getDefaultCountryCode())
                ),
                // El teléfono del profesional permite enviarle también el recordatorio.
                new AppointmentEventPayload.Person(
                    employee.getId(),
                    employee.getName(),
                    employee.getPhone(),
                    PhoneNumbers.toWhatsapp(employee.getPhone(), properties.getDefaultCountryCode())
                ),
                services,
                total
            )
        );
    }

    private AppointmentEventPayload.Service toService(AppointmentItem item) {
        return new AppointmentEventPayload.Service(
            item.getCatalog().getName(),
            item.getPrice(),
            item.getDurationMinutes()
        );
    }
}
