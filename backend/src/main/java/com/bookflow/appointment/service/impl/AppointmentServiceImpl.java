package com.bookflow.appointment.service.impl;

import com.bookflow.appointment.dto.request.AppointmentDepositRequest;
import com.bookflow.appointment.dto.request.ApplyCouponRequest;
import com.bookflow.appointment.dto.request.AppointmentServiceRequest;
import com.bookflow.appointment.dto.request.CreateAppointmentRequest;
import com.bookflow.appointment.dto.request.UpdateAppointmentRequest;
import com.bookflow.appointment.dto.response.AppointmentResponse;
import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentStatus;
import com.bookflow.appointment.repository.AppointmentRepository;
import com.bookflow.appointment.service.AppointmentService;
import com.bookflow.appointment.service.support.AppointmentCouponHandler;
import com.bookflow.appointment.service.support.AppointmentItemFactory;
import com.bookflow.appointment.service.support.AppointmentLookup;
import com.bookflow.appointment.service.support.AppointmentResponseBuilder;
import com.bookflow.appointment.service.support.AppointmentTiming;
import com.bookflow.appointment.service.support.AppointmentValidator;
import com.bookflow.client.entity.Client;
import com.bookflow.company.entity.Company;
import com.bookflow.employee.entity.Employee;
import com.bookflow.payment.dto.request.CreatePaymentRequest;
import com.bookflow.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Orquesta el ciclo de vida de una cita. La búsqueda de entidades, las reglas
 * de negocio, el armado de líneas, los cupones y la respuesta viven en
 * {@code appointment.service.support}.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class AppointmentServiceImpl implements AppointmentService {

    public static final String CANNOT_CANCEL_PAID =
        "No se puede cancelar una cita que ya tiene pagos o abonos registrados.";

    public static final String CANNOT_EDIT_COMPLETED =
        "La cita ya se completó: no se puede modificar.";

    public static final String TOTAL_BELOW_PAID =
        "El nuevo valor de la cita quedaría por debajo de lo que ya se pagó. "
            + "Anula el pago o elige otros servicios.";

    private final AppointmentRepository appointmentRepository;
    private final AppointmentLookup lookup;
    private final AppointmentValidator validator;
    private final AppointmentItemFactory itemFactory;
    private final AppointmentCouponHandler couponHandler;
    private final AppointmentResponseBuilder responseBuilder;
    private final PaymentService paymentService;

    @Override
    public AppointmentResponse create(
        Long companyId,
        CreateAppointmentRequest request
    ) {
        return create(companyId, request, true);
    }

    @Override
    public AppointmentResponse createWithPendingDeposit(
        Long companyId,
        CreateAppointmentRequest request
    ) {
        return create(companyId, request, false);
    }

    private AppointmentResponse create(
        Long companyId,
        CreateAppointmentRequest request,
        boolean requireDeposit
    ) {
        Company company = lookup.findCompany(companyId);

        Booking booking = validateBooking(
            companyId,
            request.getClientId(),
            request.getEmployeeId(),
            request.getAppointmentDate(),
            request.getStartTime(),
            request.getServices(),
            null,
            true
        );

        Appointment appointment = new Appointment();
        appointment.setCompany(company);
        appointment.setStatus(AppointmentStatus.SCHEDULED);
        applyBooking(appointment, booking, request.getNotes());
        appointment.setServices(
            itemFactory.createItems(appointment, companyId, request.getServices())
        );

        AppointmentDepositRequest deposit = request.getDeposit();
        validator.validateDeposit(
            AppointmentResponseBuilder.calculateRequiredDeposit(appointment),
            deposit,
            requireDeposit
        );
        if (deposit != null) {
            validator.validateOpenCashRegister(companyId);
        }

        Appointment saved = appointmentRepository.save(appointment);

        if (deposit != null) {
            CreatePaymentRequest payment = new CreatePaymentRequest();
            payment.setAmount(deposit.getAmount());
            payment.setPaymentMethod(deposit.getPaymentMethod());
            payment.setNotes(
                deposit.getNotes() == null || deposit.getNotes().isBlank()
                    ? "Abono al agendar"
                    : deposit.getNotes().trim()
            );
            paymentService.create(companyId, saved.getId(), payment);
        }

        return responseBuilder.build(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public AppointmentResponse findById(Long companyId, Long id) {
        return responseBuilder.build(lookup.findAppointment(id, companyId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppointmentResponse> findAllByEmployeeAndDate(
        Long employeeId,
        LocalDate appointmentDate
    ) {
        return toResponses(
            appointmentRepository.findAllByEmployeeIdAndAppointmentDate(
                employeeId,
                appointmentDate
            )
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppointmentResponse> findAllByClient(Long clientId) {
        return toResponses(appointmentRepository.findAllByClientId(clientId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppointmentResponse> findAllByCompanyAndDate(
        Long companyId,
        LocalDate appointmentDate
    ) {
        // Fecha opcional: sin fecha devuelve TODAS las citas de la empresa
        List<Appointment> appointments = appointmentDate != null
            ? appointmentRepository.findAllByCompanyIdAndAppointmentDate(
                companyId,
                appointmentDate
            )
            : appointmentRepository.findAllByCompanyIdOrderByIdDesc(companyId);

        return toResponses(appointments);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppointmentResponse> findAllByCompanyAndDateRange(
        Long companyId,
        LocalDate from,
        LocalDate to
    ) {
        if (to.isBefore(from)) {
            throw new IllegalArgumentException(
                "La fecha final no puede ser anterior a la inicial."
            );
        }

        return toResponses(
            appointmentRepository
                .findAllByCompanyIdAndAppointmentDateBetweenOrderByAppointmentDateAscStartTimeAsc(
                    companyId,
                    from,
                    to
                )
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AppointmentResponse> findPageForPayments(
        Long companyId,
        String filter,
        Pageable pageable
    ) {
        String key = filter == null || filter.isBlank() ? "payable" : filter.trim();

        List<AppointmentStatus> statuses;
        boolean onlyWithBalance = false;

        if ("payable".equalsIgnoreCase(key)) {
            statuses = List.of(AppointmentStatus.SCHEDULED, AppointmentStatus.COMPLETED);
            onlyWithBalance = true;
        } else if ("all".equalsIgnoreCase(key)) {
            statuses = List.of(AppointmentStatus.values());
        } else {
            try {
                statuses = List.of(AppointmentStatus.valueOf(key.toUpperCase()));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Filtro de citas no válido: " + key);
            }
        }

        // El orden lo fija la consulta (más recientes primero).
        Pageable unsorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());

        Page<Appointment> page = appointmentRepository.findPageForPayments(
            companyId,
            statuses,
            onlyWithBalance,
            unsorted
        );

        return new PageImpl<>(
            responseBuilder.buildAll(page.getContent()),
            page.getPageable(),
            page.getTotalElements()
        );
    }

    @Override
    public AppointmentResponse update(
        Long companyId,
        Long id,
        UpdateAppointmentRequest request
    ) {
        Appointment appointment = lookup.findAppointment(id, companyId);

        validator.validateAppointmentCanBeModified(appointment);
        // Una cita completada ya se cobró (y quizá se facturó): cambiarle la fecha,
        // el empleado o los servicios descuadraría la caja, los reportes y la factura.
        if (appointment.getStatus() == AppointmentStatus.COMPLETED) {
            throw new IllegalArgumentException(CANNOT_EDIT_COMPLETED);
        }

        // Solo se revisa si el empleado hace esos servicios cuando cambian, para que
        // una cita de antes se pueda seguir editando (por ejemplo, la hora o las notas).
        Long currentEmployeeId = appointment.getEmployee() == null ? null : appointment.getEmployee().getId();
        boolean servicesChanged =
            !catalogIdSet(appointment).equals(catalogIdSet(request.getServices()));
        boolean checkServices =
            !Objects.equals(currentEmployeeId, request.getEmployeeId()) || servicesChanged;

        Booking booking = validateBooking(
            companyId,
            request.getClientId(),
            request.getEmployeeId(),
            request.getAppointmentDate(),
            request.getStartTime(),
            request.getServices(),
            id,
            checkServices
        );

        applyBooking(appointment, booking, request.getNotes());
        appointment.getServices().clear();
        appointment.getServices().addAll(
            itemFactory.createItems(appointment, companyId, request.getServices())
        );

        // El cupón se recalcula con los servicios nuevos (un porcentaje no puede quedar
        // calculado sobre el precio anterior).
        BigDecimal subtotal = AppointmentResponseBuilder.calculateSubtotal(appointment);
        if (appointment.getPromotion() != null) {
            appointment.setCouponDiscountAmount(
                AppointmentCouponHandler.calculateDiscountAmount(appointment.getPromotion(), subtotal)
            );
        }
        validateTotalCoversPaid(companyId, appointment, subtotal);
        if (servicesChanged) {
            validateDepositCoveredAfterChange(companyId, appointment);
        }

        return responseBuilder.build(appointmentRepository.save(appointment));
    }

    @Override
    public AppointmentResponse applyCoupon(
        Long companyId,
        Long id,
        ApplyCouponRequest request
    ) {
        Appointment appointment = lookup.findAppointment(id, companyId);

        validator.validateAppointmentCanBeModified(appointment);
        couponHandler.apply(appointment, companyId, request.getCode());
        validateTotalCoversPaid(
            companyId,
            appointment,
            AppointmentResponseBuilder.calculateSubtotal(appointment)
        );

        return responseBuilder.build(appointmentRepository.save(appointment));
    }

    @Override
    public AppointmentResponse removeCoupon(Long companyId, Long id) {
        Appointment appointment = lookup.findAppointment(id, companyId);

        validator.validateAppointmentCanBeModified(appointment);
        couponHandler.remove(appointment);

        return responseBuilder.build(appointmentRepository.save(appointment));
    }

    @Override
    public void complete(Long companyId, Long id) {
        Appointment appointment = lookup.findAppointment(id, companyId);

        validator.validateStatus(appointment, AppointmentStatus.SCHEDULED);

        // Una cita no se completa antes de empezar (al crearla no tiene sentido).
        if (!AppointmentTiming.hasStarted(appointment, LocalDateTime.now())) {
            throw new IllegalArgumentException(
                "La cita todavía no ha empezado: se puede completar desde su hora de inicio."
            );
        }

        appointment.setStatus(AppointmentStatus.COMPLETED);
    }

    @Override
    public void cancel(Long companyId, Long id) {
        Appointment appointment = lookup.findAppointment(id, companyId);

        // Una cita completada ya se atendió: no se cancela (si se anuló su pago,
        // vuelve a programada y entonces sí).
        validator.validateStatus(appointment, AppointmentStatus.SCHEDULED);

        // Con dinero recibido (pago o abono) la cita ya no se cancela: se perdería
        // el registro de ese dinero en la caja y en los reportes.
        BigDecimal paid = paymentService.calculateTotalPaid(companyId, id);
        if (paid != null && paid.signum() > 0) {
            throw new IllegalArgumentException(CANNOT_CANCEL_PAID);
        }

        appointment.setStatus(AppointmentStatus.CANCELLED);
    }

    /**
     * Lo ya pagado no puede superar el nuevo total de la cita: el saldo quedaría
     * negativo y la caja tendría dinero que ninguna cita justifica.
     */
    private void validateTotalCoversPaid(Long companyId, Appointment appointment, BigDecimal subtotal) {
        if (appointment.getId() == null) {
            return;
        }
        BigDecimal paid = paymentService.calculateTotalPaid(companyId, appointment.getId());
        if (paid == null || paid.signum() <= 0) {
            return;
        }
        BigDecimal discount = appointment.getCouponDiscountAmount() == null
            ? BigDecimal.ZERO
            : appointment.getCouponDiscountAmount();
        BigDecimal total = subtotal.subtract(discount).max(BigDecimal.ZERO);
        if (total.compareTo(paid) < 0) {
            throw new IllegalArgumentException(TOTAL_BELOW_PAID);
        }
    }

    /**
     * Si al cambiar los servicios la cita pasa a exigir un abono, lo ya pagado debe
     * cubrirlo: si no, se saltaría la regla del abono obligatorio al agendar.
     */
    private void validateDepositCoveredAfterChange(Long companyId, Appointment appointment) {
        BigDecimal required = AppointmentResponseBuilder.calculateRequiredDeposit(appointment);
        if (required == null || required.signum() <= 0) {
            return;
        }
        BigDecimal paid = paymentService.calculateTotalPaid(companyId, appointment.getId());
        if (paid == null || paid.compareTo(required) < 0) {
            throw new IllegalArgumentException(
                "Con estos servicios la cita exige un abono de "
                    + com.bookflow.common.util.Money.format(required)
                    + ". Registra el abono antes de cambiar los servicios."
            );
        }
    }

    /** Datos ya validados de una cita nueva o editada. */
    private record Booking(
        Client client,
        Employee employee,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime
    ) {
    }

    /**
     * Validaciones comunes a crear y editar, en el mismo orden de siempre.
     *
     * @param appointmentId cita que se edita, o {@code null} al crear.
     */
    private Booking validateBooking(
        Long companyId,
        Long clientId,
        Long employeeId,
        LocalDate date,
        LocalTime startTime,
        List<AppointmentServiceRequest> services,
        Long appointmentId,
        boolean checkServices
    ) {
        validator.validateAppointmentDate(date);

        Client client = lookup.findClient(clientId);
        Employee employee = lookup.findEmployee(employeeId);

        validator.validateClientCompany(client, companyId);
        validator.validateEmployeeCompany(employee, companyId);
        validator.validateClientActive(client);
        validator.validateEmployeeActive(employee);
        if (checkServices && services != null) {
            validator.validateEmployeeOffersServices(employee, catalogIds(services));
        }

        LocalTime endTime = itemFactory.calculateEndTime(companyId, services, startTime);

        validator.validateTimeRange(startTime, endTime);
        validator.validateEmployeeSchedule(employee.getId(), date, startTime, endTime);
        validator.validateAppointmentOverlap(
            employee.getId(),
            date,
            startTime,
            endTime,
            appointmentId
        );

        return new Booking(client, employee, date, startTime, endTime);
    }

    private static List<Long> catalogIds(List<AppointmentServiceRequest> services) {
        return services.stream().map(AppointmentServiceRequest::getCatalogId).toList();
    }

    private static Set<Long> catalogIdSet(List<AppointmentServiceRequest> services) {
        return services == null ? Set.of() : new HashSet<>(catalogIds(services));
    }

    private static Set<Long> catalogIdSet(Appointment appointment) {
        Set<Long> ids = new HashSet<>();
        appointment.getServices().stream()
            .filter(item -> item.getCatalog() != null)
            .forEach(item -> ids.add(item.getCatalog().getId()));
        return ids;
    }

    private void applyBooking(Appointment appointment, Booking booking, String notes) {
        appointment.setClient(booking.client());
        appointment.setEmployee(booking.employee());
        appointment.setAppointmentDate(booking.date());
        appointment.setStartTime(booking.startTime());
        appointment.setEndTime(booking.endTime());
        appointment.setNotes(notes);
    }

    private List<AppointmentResponse> toResponses(List<Appointment> appointments) {
        return responseBuilder.buildAll(appointments);
    }
}
