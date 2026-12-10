package com.bookflow.appointment.service.support;

import com.bookflow.appointment.dto.request.AppointmentServiceRequest;
import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentItem;
import com.bookflow.catalog.entity.Catalog;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Convierte los servicios pedidos en una cita en líneas de la cita
 * y calcula la hora de fin a partir de su duración.
 */
@Component
@RequiredArgsConstructor
public class AppointmentItemFactory {

    private final AppointmentLookup lookup;
    private final AppointmentValidator validator;

    public LocalTime calculateEndTime(
        Long companyId,
        List<AppointmentServiceRequest> requests,
        LocalTime startTime
    ) {
        int totalDuration = 0;

        for (AppointmentServiceRequest request : requests) {
            Catalog catalog = findValidCatalog(request, companyId);
            totalDuration += catalog.getDurationMinutes();
        }

        return startTime.plusMinutes(totalDuration);
    }

    /** Copia precio y duración del catálogo para que la cita no cambie si luego cambia el catálogo. */
    public List<AppointmentItem> createItems(
        Appointment appointment,
        Long companyId,
        List<AppointmentServiceRequest> requests
    ) {
        List<AppointmentItem> items = new ArrayList<>();

        for (AppointmentServiceRequest request : requests) {
            Catalog catalog = findValidCatalog(request, companyId);

            AppointmentItem item = new AppointmentItem();
            item.setAppointment(appointment);
            item.setCatalog(catalog);
            item.setPrice(catalog.getPrice());
            item.setDurationMinutes(catalog.getDurationMinutes());
            item.setDepositAmount(catalog.isDepositRequired() ? catalog.getDepositAmount() : null);

            items.add(item);
        }

        return items;
    }

    private Catalog findValidCatalog(
        AppointmentServiceRequest request,
        Long companyId
    ) {
        Catalog catalog = lookup.findCatalog(request.getCatalogId());
        validator.validateCatalogCompany(catalog, companyId);
        return catalog;
    }
}
