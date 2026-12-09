package com.bookflow.appointment.service.impl;

import com.bookflow.appointment.dto.request.ApplyCouponRequest;
import com.bookflow.appointment.dto.request.AppointmentServiceRequest;
import com.bookflow.appointment.dto.request.CreateAppointmentRequest;
import com.bookflow.appointment.dto.request.UpdateAppointmentRequest;
import com.bookflow.appointment.dto.response.AppointmentResponse;
import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentItem;
import com.bookflow.appointment.entity.AppointmentStatus;
import com.bookflow.appointment.mapper.AppointmentMapper;
import com.bookflow.appointment.repository.AppointmentRepository;
import com.bookflow.appointment.service.AppointmentService;
import com.bookflow.catalog.entity.Catalog;
import com.bookflow.catalog.repository.CatalogRepository;
import com.bookflow.client.entity.Client;
import com.bookflow.client.entity.ClientStatus;
import com.bookflow.client.repository.ClientRepository;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.company.entity.Company;
import com.bookflow.company.repository.CompanyRepository;
import com.bookflow.employee.entity.Employee;
import com.bookflow.employee.entity.EmployeeStatus;
import com.bookflow.employee.repository.EmployeeRepository;
import com.bookflow.promotion.entity.DiscountType;
import com.bookflow.promotion.entity.Promotion;
import com.bookflow.promotion.entity.PromotionStatus;
import com.bookflow.promotion.service.PromotionService;
import com.bookflow.schedule.entity.Schedule;
import com.bookflow.schedule.entity.ScheduleDay;
import com.bookflow.schedule.entity.ScheduleStatus;
import com.bookflow.schedule.repository.ScheduleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class AppointmentServiceImpl implements AppointmentService {

    private final AppointmentRepository appointmentRepository;
    private final AppointmentMapper appointmentMapper;

    private final CompanyRepository companyRepository;
    private final ClientRepository clientRepository;
    private final EmployeeRepository employeeRepository;
    private final CatalogRepository catalogRepository;
    private final ScheduleRepository scheduleRepository;
    private final PromotionService promotionService;

    @Override
    public AppointmentResponse create(
        Long companyId,
        CreateAppointmentRequest request
    ) {

        Company company = findCompany(companyId);

        validateAppointmentDate(
            request.getAppointmentDate()
        );

        Client client = findClient(
            request.getClientId()
        );

        Employee employee = findEmployee(
            request.getEmployeeId()
        );

        validateClientCompany(
            client,
            companyId
        );

        validateEmployeeCompany(
            employee,
            companyId
        );

        validateClientActive(client);
        validateEmployeeActive(employee);

        LocalTime endTime = calculateEndTime(
            companyId,
            request.getServices(),
            request.getStartTime()
        );

        validateTimeRange(
            request.getStartTime(),
            endTime
        );

        validateEmployeeSchedule(
            employee.getId(),
            request.getAppointmentDate(),
            request.getStartTime(),
            endTime
        );

        validateAppointmentOverlap(
            employee.getId(),
            request.getAppointmentDate(),
            request.getStartTime(),
            endTime,
            null
        );

        Appointment appointment = new Appointment();

        appointment.setCompany(company);
        appointment.setClient(client);
        appointment.setEmployee(employee);

        appointment.setAppointmentDate(
            request.getAppointmentDate()
        );

        appointment.setStartTime(
            request.getStartTime()
        );

        appointment.setEndTime(endTime);

        appointment.setStatus(
            AppointmentStatus.SCHEDULED
        );

        appointment.setNotes(
            request.getNotes()
        );

        appointment.setServices(
            createAppointmentItems(
                appointment,
                companyId,
                request.getServices()
            )
        );

        appointment = appointmentRepository.save(
            appointment
        );

        return buildResponse(appointment);
    }

    @Override
    @Transactional(readOnly = true)
    public AppointmentResponse findById(
        Long companyId,
        Long id
    ) {

        Appointment appointment =
            findAppointment(id, companyId);

        return buildResponse(appointment);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppointmentResponse>
    findAllByEmployeeAndDate(
        Long employeeId,
        LocalDate appointmentDate
    ) {

        return appointmentRepository
            .findAllByEmployeeIdAndAppointmentDate(
                employeeId,
                appointmentDate
            )
            .stream()
            .map(this::buildResponse)
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppointmentResponse>
    findAllByClient(Long clientId) {

        return appointmentRepository
            .findAllByClientId(clientId)
            .stream()
            .map(this::buildResponse)
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppointmentResponse>
    findAllByCompanyAndDate(
        Long companyId,
        LocalDate appointmentDate
    ) {

        // Fecha opcional: sin fecha devuelve TODAS las citas de la empresa
        var appointments = appointmentDate != null
            ? appointmentRepository
                .findAllByCompanyIdAndAppointmentDate(
                    companyId,
                    appointmentDate
                )
            : appointmentRepository
                .findAllByCompanyIdOrderByIdDesc(companyId);

        return appointments
            .stream()
            .map(this::buildResponse)
            .toList();
    }

    @Override
    public AppointmentResponse update(
        Long companyId,
        Long id,
        UpdateAppointmentRequest request
    ) {

        Appointment appointment =
            findAppointment(id, companyId);

        validateAppointmentCanBeModified(
            appointment
        );

        validateAppointmentDate(
            request.getAppointmentDate()
        );

        Client client = findClient(
            request.getClientId()
        );

        Employee employee = findEmployee(
            request.getEmployeeId()
        );

        validateClientCompany(
            client,
            companyId
        );

        validateEmployeeCompany(
            employee,
            companyId
        );

        validateClientActive(client);
        validateEmployeeActive(employee);

        LocalTime endTime = calculateEndTime(
            companyId,
            request.getServices(),
            request.getStartTime()
        );

        validateTimeRange(
            request.getStartTime(),
            endTime
        );

        validateEmployeeSchedule(
            employee.getId(),
            request.getAppointmentDate(),
            request.getStartTime(),
            endTime
        );

        validateAppointmentOverlap(
            employee.getId(),
            request.getAppointmentDate(),
            request.getStartTime(),
            endTime,
            id
        );

        appointment.setClient(client);

        appointment.setEmployee(employee);

        appointment.setAppointmentDate(
            request.getAppointmentDate()
        );

        appointment.setStartTime(
            request.getStartTime()
        );

        appointment.setEndTime(endTime);

        appointment.setNotes(
            request.getNotes()
        );

        appointment.getServices().clear();

        appointment.getServices().addAll(
            createAppointmentItems(
                appointment,
                companyId,
                request.getServices()
            )
        );

        appointment =
            appointmentRepository.save(
                appointment
            );

        return buildResponse(appointment);
    }

    @Override
    public AppointmentResponse applyCoupon(
        Long companyId,
        Long id,
        ApplyCouponRequest request
    ) {

        Appointment appointment =
            findAppointment(id, companyId);

        validateAppointmentCanBeModified(appointment);

        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new IllegalArgumentException(
                "No se puede aplicar un cupón a una cita cancelada."
            );
        }

        Promotion promotion =
            promotionService.findEntityByCode(
                companyId,
                request.getCode()
            );

        Promotion previous = appointment.getPromotion();
        if (
            previous != null
                && previous.getId() != null
                && previous.getId().equals(promotion.getId())
        ) {
            throw new IllegalArgumentException(
                "Este cupón ya está aplicado a la cita."
            );
        }

        if (promotion.getStatus() != PromotionStatus.ACTIVE) {
            throw new IllegalArgumentException(
                "Este cupón no está activo."
            );
        }

        LocalDateTime now = LocalDateTime.now();
        if (
            now.isBefore(promotion.getStartDate())
                || now.isAfter(promotion.getEndDate())
        ) {
            throw new IllegalArgumentException(
                "Este cupón no está vigente."
            );
        }

        if (
            promotion.getMaxUses() != null
                && promotion.getUsedCount() != null
                && promotion.getUsedCount() >= promotion.getMaxUses()
        ) {
            throw new IllegalArgumentException(
                "Este cupón ya alcanzó su límite de usos."
            );
        }

        BigDecimal subtotal =
            appointment.getServices()
                .stream()
                .map(AppointmentItem::getPrice)
                .reduce(
                    BigDecimal.ZERO,
                    BigDecimal::add
                );

        if (
            promotion.getMinPurchase() != null
                && subtotal.compareTo(promotion.getMinPurchase()) < 0
        ) {
            throw new IllegalArgumentException(
                "La cita no alcanza el monto mínimo para aplicar el cupón."
            );
        }

        BigDecimal discount = calculateDiscountAmount(
            promotion,
            subtotal
        );

        if (previous != null) {
            promotionService.decrementUsedCount(previous);
        }

        appointment.setPromotion(promotion);
        appointment.setCouponDiscountAmount(discount);
        appointment.setCouponAppliedAt(now);

        promotionService.incrementUsedCount(promotion);

        appointment =
            appointmentRepository.save(appointment);

        return buildResponse(appointment);
    }

    @Override
    public AppointmentResponse removeCoupon(
        Long companyId,
        Long id
    ) {

        Appointment appointment =
            findAppointment(id, companyId);

        validateAppointmentCanBeModified(appointment);

        if (appointment.getPromotion() != null) {
            promotionService.decrementUsedCount(
                appointment.getPromotion()
            );
        }

        appointment.setPromotion(null);
        appointment.setCouponDiscountAmount(null);
        appointment.setCouponAppliedAt(null);

        appointment =
            appointmentRepository.save(appointment);

        return buildResponse(appointment);
    }

    private BigDecimal calculateDiscountAmount(
        Promotion promotion,
        BigDecimal subtotal
    ) {

        if (
            promotion.getDiscountType() == DiscountType.PERCENTAGE
        ) {

            return subtotal
                .multiply(promotion.getDiscountValue())
                .divide(
                    BigDecimal.valueOf(100),
                    2,
                    RoundingMode.HALF_UP
                );
        }

        return promotion
            .getDiscountValue()
            .min(subtotal)
            .setScale(2, RoundingMode.HALF_UP);
    }

    @Override
    public void complete(
        Long companyId,
        Long id
    ) {

        Appointment appointment =
            findAppointment(id, companyId);

        validateStatus(
            appointment,
            AppointmentStatus.SCHEDULED
        );

        appointment.setStatus(
            AppointmentStatus.COMPLETED
        );
    }

    @Override
    public void cancel(
        Long companyId,
        Long id
    ) {

        Appointment appointment =
            findAppointment(id, companyId);

        validateStatus(
            appointment,
            AppointmentStatus.SCHEDULED,
            AppointmentStatus.COMPLETED
        );

        appointment.setStatus(
            AppointmentStatus.CANCELLED
        );
    }

    private Company findCompany(
        Long companyId
    ) {

        return companyRepository
            .findById(companyId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró la empresa con id: "
                        + companyId
                )
            );
    }

    private Client findClient(
        Long clientId
    ) {

        return clientRepository
            .findById(clientId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró el cliente con id: "
                        + clientId
                )
            );
    }

    private Employee findEmployee(
        Long employeeId
    ) {

        return employeeRepository
            .findById(employeeId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró el empleado con id: "
                        + employeeId
                )
            );
    }

    private Appointment findAppointment(
        Long id,
        Long companyId
    ) {

        return appointmentRepository
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró la cita con id: "
                        + id
                )
            );
    }

    private LocalTime calculateEndTime(
        Long companyId,
        List<AppointmentServiceRequest> requests,
        LocalTime startTime
    ) {

        int totalDuration = 0;

        for (
            AppointmentServiceRequest request
            : requests
        ) {

            Catalog catalog =
                findCatalog(
                    request.getCatalogId()
                );

            validateCatalogCompany(
                catalog,
                companyId
            );

            totalDuration +=
                catalog.getDurationMinutes();
        }

        return startTime.plusMinutes(
            totalDuration
        );
    }

    private Catalog findCatalog(
        Long catalogId
    ) {

        return catalogRepository
            .findById(catalogId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró el servicio con id: "
                        + catalogId
                )
            );
    }

    private List<AppointmentItem>
    createAppointmentItems(
        Appointment appointment,
        Long companyId,
        List<AppointmentServiceRequest> requests
    ) {

        List<AppointmentItem> items =
            new ArrayList<>();

        for (
            AppointmentServiceRequest request
            : requests
        ) {

            Catalog catalog =
                findCatalog(
                    request.getCatalogId()
                );

            validateCatalogCompany(
                catalog,
                companyId
            );

            AppointmentItem appointmentItem =
                new AppointmentItem();

            appointmentItem.setAppointment(
                appointment
            );

            appointmentItem.setCatalog(
                catalog
            );

            appointmentItem.setPrice(
                catalog.getPrice()
            );

            appointmentItem.setDurationMinutes(
                catalog.getDurationMinutes()
            );

            items.add(appointmentItem);
        }

        return items;
    }

    private void validateClientCompany(
        Client client,
        Long companyId
    ) {

        if (
            !client.getCompany()
                .getId()
                .equals(companyId)
        ) {

            throw new IllegalArgumentException(
                "El cliente no pertenece a la empresa."
            );
        }
    }

    private void validateEmployeeCompany(
        Employee employee,
        Long companyId
    ) {

        if (
            !employee.getCompany()
                .getId()
                .equals(companyId)
        ) {

            throw new IllegalArgumentException(
                "El empleado no pertenece a la empresa."
            );
        }
    }

    private void validateClientActive(
        Client client
    ) {

        if (
            client.getStatus() !=
                ClientStatus.ACTIVE
        ) {

            throw new IllegalArgumentException(
                "El cliente seleccionado no está activo."
            );
        }
    }

    private void validateEmployeeActive(
        Employee employee
    ) {

        if (
            employee.getStatus() !=
                EmployeeStatus.ACTIVE
        ) {

            throw new IllegalArgumentException(
                "El empleado seleccionado no está activo."
            );
        }
    }

    private void validateCatalogCompany(
        Catalog catalog,
        Long companyId
    ) {

        if (
            !catalog.getCompany()
                .getId()
                .equals(companyId)
        ) {

            throw new IllegalArgumentException(
                "El servicio no pertenece a la empresa."
            );
        }

        if (
            catalog.getStatus() == null
            ||
            !"ACTIVE".equals(
                catalog.getStatus().name()
            )
        ) {

            throw new IllegalArgumentException(
                "El servicio seleccionado no está activo."
            );
        }
    }

    private void validateAppointmentDate(
        LocalDate appointmentDate
    ) {

        if (
            appointmentDate.isBefore(
                LocalDate.now()
            )
        ) {

            throw new IllegalArgumentException(
                "La fecha de la cita no puede ser anterior a hoy."
            );
        }
    }

    private void validateTimeRange(
        LocalTime startTime,
        LocalTime endTime
    ) {

        if (
            !endTime.isAfter(startTime)
        ) {

            throw new IllegalArgumentException(
                "La hora de finalización debe ser posterior a la hora de inicio."
            );
        }
    }

    private void validateEmployeeSchedule(
        Long employeeId,
        LocalDate appointmentDate,
        LocalTime startTime,
        LocalTime endTime
    ) {

        ScheduleDay scheduleDay =
            convertToScheduleDay(
                appointmentDate
            );

        List<Schedule> schedules =
            scheduleRepository
                .findAllByEmployeeIdAndDayOfWeekAndStatus(
                    employeeId,
                    scheduleDay,
                    ScheduleStatus.ACTIVE
                );

        if (
            schedules.isEmpty()
        ) {

            throw new IllegalArgumentException(
                "El empleado no tiene horario disponible para ese día."
            );
        }

        boolean available =
            schedules.stream()
                .anyMatch(schedule ->
                    !startTime.isBefore(
                        schedule.getStartTime()
                    )
                    &&
                    !endTime.isAfter(
                        schedule.getEndTime()
                    )
                );

        if (!available) {

            throw new IllegalArgumentException(
                "La cita está fuera del horario laboral del empleado."
            );
        }
    }

    private ScheduleDay convertToScheduleDay(
        LocalDate appointmentDate
    ) {

        return switch (
            appointmentDate.getDayOfWeek()
        ) {

            case MONDAY ->
                ScheduleDay.MONDAY;

            case TUESDAY ->
                ScheduleDay.TUESDAY;

            case WEDNESDAY ->
                ScheduleDay.WEDNESDAY;

            case THURSDAY ->
                ScheduleDay.THURSDAY;

            case FRIDAY ->
                ScheduleDay.FRIDAY;

            case SATURDAY ->
                ScheduleDay.SATURDAY;

            case SUNDAY ->
                ScheduleDay.SUNDAY;
        };
    }

    private void validateAppointmentOverlap(
        Long employeeId,
        LocalDate appointmentDate,
        LocalTime startTime,
        LocalTime endTime,
        Long appointmentId
    ) {

        boolean overlap =
            appointmentRepository
                .findAllByEmployeeIdAndAppointmentDate(
                    employeeId,
                    appointmentDate
                )
                .stream()
                .filter(appointment ->
                    appointmentId == null
                        ||
                    !appointment.getId()
                        .equals(appointmentId)
                )
                .filter(appointment ->
                    appointment.getStatus() !=
                        AppointmentStatus.CANCELLED
                )
                .anyMatch(appointment ->
                    startTime.isBefore(
                        appointment.getEndTime()
                    )
                    &&
                    endTime.isAfter(
                        appointment.getStartTime()
                    )
                );

        if (overlap) {

            throw new IllegalArgumentException(
                "El empleado ya tiene una cita en ese horario."
            );
        }
    }

    private void validateAppointmentCanBeModified(
        Appointment appointment
    ) {

        if (
            appointment.getStatus() ==
                AppointmentStatus.CANCELLED
        ) {

            throw new IllegalArgumentException(
                "La cita no puede ser modificada en su estado actual."
            );
        }
    }

    private void validateStatus(
        Appointment appointment,
        AppointmentStatus... allowedStatuses
    ) {

        for (
            AppointmentStatus status
            : allowedStatuses
        ) {

            if (
                appointment.getStatus() == status
            ) {
                return;
            }
        }

        throw new IllegalArgumentException(
            "La cita no puede cambiar de estado desde "
                + appointment.getStatus()
                + "."
        );
    }

    private AppointmentResponse buildResponse(
        Appointment appointment
    ) {

        AppointmentResponse response =
            appointmentMapper.toResponse(
                appointment
            );

        BigDecimal totalPrice =
            appointment.getServices()
                .stream()
                .map(AppointmentItem::getPrice)
                .reduce(
                    BigDecimal.ZERO,
                    BigDecimal::add
                );

        int totalDuration =
            appointment.getServices()
                .stream()
                .mapToInt(
                    AppointmentItem::getDurationMinutes
                )
                .sum();

        response.setTotalPrice(
            totalPrice
        );

        response.setTotalDurationMinutes(
            totalDuration
        );

        return response;
    }
}
