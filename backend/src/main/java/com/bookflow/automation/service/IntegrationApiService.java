package com.bookflow.automation.service;

import com.bookflow.appointment.service.support.AppointmentResponseBuilder;
import com.bookflow.settings.entity.CompanyProfile;
import com.bookflow.settings.repository.CompanyProfileRepository;
import com.bookflow.appointment.dto.request.AppointmentServiceRequest;
import com.bookflow.appointment.dto.response.AppointmentResponse;
import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentItem;
import com.bookflow.appointment.entity.AppointmentSource;
import com.bookflow.appointment.entity.AppointmentStatus;
import com.bookflow.appointment.repository.AppointmentRepository;
import com.bookflow.appointment.service.AppointmentService;
import com.bookflow.appointment.service.impl.AppointmentServiceImpl;
import com.bookflow.automation.config.AutomationProperties;
import com.bookflow.automation.dto.IntegrationDtos.*;
import com.bookflow.automation.entity.AppointmentRating;
import com.bookflow.automation.repository.AppointmentRatingRepository;
import com.bookflow.automation.repository.AutomationAppointmentRepository;
import com.bookflow.automation.repository.CompanyIntegrationRepository;
import com.bookflow.automation.entity.CompanyIntegration;
import com.bookflow.appointment.dto.request.UpdateAppointmentRequest;
import com.bookflow.automation.whatsapp.SelfServiceCancellations;
import com.bookflow.catalog.entity.Catalog;
import com.bookflow.catalog.entity.CatalogStatus;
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
import com.bookflow.schedule.entity.Schedule;
import com.bookflow.schedule.entity.ScheduleDay;
import com.bookflow.schedule.entity.ScheduleStatus;
import com.bookflow.schedule.repository.ScheduleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Lógica de la API que usa n8n (bot de WhatsApp). Todas las operaciones reciben
 * el companyId de la API key, nunca del cuerpo de la petición.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class IntegrationApiService {

    /** No se ofrecen horarios que empiecen en menos de estos minutos. */
    static final int MIN_LEAD_MINUTES = 30;
    static final int MAX_SLOTS = 60;

    private final CompanyRepository companyRepository;
    private final CatalogRepository catalogRepository;
    private final EmployeeRepository employeeRepository;
    private final ScheduleRepository scheduleRepository;
    private final AppointmentRepository appointmentRepository;
    private final AutomationAppointmentRepository automationAppointmentRepository;
    private final ClientRepository clientRepository;
    private final AppointmentService appointmentService;
    private final AutomationProperties properties;
    private final SelfServiceCancellations selfServiceCancellations;
    private final CompanyProfileRepository profileRepository;
    private final CompanyIntegrationRepository integrationRepository;
    private final AppointmentRatingRepository ratingRepository;

    @Transactional(readOnly = true)
    public ContextResponse context(Long companyId) {
        Company company = companyRepository.findById(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Empresa no encontrada"));

        LocalDateTime now = LocalDateTime.now(properties.zoneId());
        Optional<CompanyProfile> profile = profileRepository.findById(companyId);

        return new ContextResponse(
            company.getId(),
            company.getBusinessName(),
            company.getPhone(),
            properties.getTimezone(),
            now.toLocalDate(),
            now.toLocalTime().withSecond(0).withNano(0),
            catalogRepository.findAllByCompanyIdAndStatus(companyId, CatalogStatus.ACTIVE)
                .stream()
                .sorted(Comparator.comparing(Catalog::getName))
                .map(IntegrationApiService::toServiceItem)
                .toList(),
            employeeRepository.findAllByCompanyIdAndStatus(companyId, EmployeeStatus.ACTIVE)
                .stream()
                .sorted(Comparator.comparing(Employee::getName))
                .map(IntegrationApiService::toEmployeeItem)
                .toList(),
            profile.map(CompanyProfile::getDepositInstructions).orElse(null),
            company.getAddress(),
            profile.map(CompanyProfile::getBusinessHours).orElse(null),
            profile.map(CompanyProfile::getWhatsappNumber).orElse(null)
        );
    }

    @Transactional(readOnly = true)
    public AvailabilityResponse availability(
        Long companyId,
        LocalDate date,
        List<Long> catalogIds,
        Long employeeId,
        int stepMinutes
    ) {
        List<Catalog> catalogs = findActiveCatalogs(companyId, catalogIds);
        int duration = catalogs.stream().mapToInt(Catalog::getDurationMinutes).sum();

        List<Slot> slots = findSlots(companyId, date, duration, catalogIds, employeeId, stepMinutes);

        return new AvailabilityResponse(
            date,
            duration,
            catalogs.stream().map(IntegrationApiService::toServiceItem).toList(),
            slots.size() > MAX_SLOTS ? slots.subList(0, MAX_SLOTS) : slots
        );
    }

    @Transactional(readOnly = true)
    public Optional<ClientItem> findClientByPhone(Long companyId, String phone) {
        return findClient(companyId, phone).map(this::toClientItem);
    }

    public BookedAppointment createAppointment(Long companyId, CreateAppointmentRequest request) {
        List<Catalog> catalogs = findActiveCatalogs(companyId, request.catalogIds());
        int duration = catalogs.stream().mapToInt(Catalog::getDurationMinutes).sum();

        Long employeeId = request.employeeId();
        if (employeeId == null) {
            employeeId = findSlots(companyId, request.date(), duration, request.catalogIds(), null, 5)
                .stream()
                .filter(slot -> slot.startTime().equals(request.startTime()))
                .map(Slot::employeeId)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                    "No hay ningún profesional disponible a esa hora."
                ));
        }

        Client client = findClient(companyId, request.phone())
            .orElseGet(() -> createClient(companyId, request.name(), request.phone()));

        var create = new com.bookflow.appointment.dto.request.CreateAppointmentRequest();
        create.setClientId(client.getId());
        create.setEmployeeId(employeeId);
        create.setAppointmentDate(request.date());
        create.setStartTime(request.startTime());
        create.setNotes(request.notes() == null || request.notes().isBlank()
            ? "Agendada por WhatsApp"
            : "WhatsApp: " + request.notes());
        create.setServices(request.catalogIds().stream().map(id -> {
            AppointmentServiceRequest item = new AppointmentServiceRequest();
            item.setCatalogId(id);
            return item;
        }).toList());

        // Reutiliza todas las validaciones del flujo normal (horario, solapes, empresa).
        // El cliente agenda solo: si el servicio exige abono, la cita queda con el abono
        // pendiente y el negocio lo registra en caja cuando lo reciba.
        AppointmentResponse created = appointmentService.createWithPendingDeposit(companyId, create);

        Appointment appointment = appointmentRepository.findByIdAndCompanyId(created.getId(), companyId)
            .orElseThrow();
        appointment.setSource(AppointmentSource.WHATSAPP);
        appointment.setDepositDueAt(depositDueAt(companyId, appointment));

        return toBookedAppointment(appointment);
    }

    @Transactional(readOnly = true)
    public List<BookedAppointment> upcomingAppointments(Long companyId, String phone) {
        Optional<Client> client = findClient(companyId, phone);
        if (client.isEmpty()) {
            return List.of();
        }
        LocalDate today = LocalDate.now(properties.zoneId());
        return automationAppointmentRepository
            .findUpcomingByClient(companyId, client.get().getId(), AppointmentStatus.SCHEDULED, today)
            .stream()
            .map(this::toBookedAppointment)
            .toList();
    }

    /** Profesional activo de la empresa con ese número de WhatsApp, si lo hay. */
    @Transactional(readOnly = true)
    public Optional<EmployeeItem> findEmployeeByPhone(Long companyId, String phone) {
        String country = properties.getDefaultCountryCode();
        if (PhoneNumbers.toWhatsapp(phone, country) == null) {
            return Optional.empty();
        }
        return employeeRepository.findAllByCompanyIdAndStatus(companyId, EmployeeStatus.ACTIVE)
            .stream()
            .filter(e -> PhoneNumbers.sameNumber(e.getPhone(), phone, country))
            .min(Comparator.comparing(Employee::getId))
            .map(IntegrationApiService::toEmployeeItem);
    }

    /** Citas programadas de un profesional entre dos fechas (incluidas), en orden. */
    @Transactional(readOnly = true)
    public List<AgendaItem> employeeAgenda(Long companyId, Long employeeId, LocalDate from, LocalDate to) {
        return automationAppointmentRepository
            .findAgendaByEmployee(companyId, employeeId, AppointmentStatus.SCHEDULED, from, to)
            .stream()
            .map(a -> new AgendaItem(
                a.getId(),
                a.getAppointmentDate(),
                a.getStartTime(),
                a.getEndTime(),
                (a.getClient().getFirstName() + " " + a.getClient().getLastName()).trim(),
                a.getClient().getPhone(),
                a.getServices().stream().map(i -> i.getCatalog().getName()).toList()
            ))
            .toList();
    }

    public void cancelAppointment(Long companyId, Long appointmentId, String phone) {
        Appointment appointment = appointmentRepository.findByIdAndCompanyId(appointmentId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("No se encontró la cita."));

        // El cliente solo puede cancelar sus propias citas.
        if (!PhoneNumbers.sameNumber(
            appointment.getClient().getPhone(), phone, properties.getDefaultCountryCode()
        )) {
            throw new ResourceNotFoundException("No se encontró la cita.");
        }
        if (appointment.getStatus() != AppointmentStatus.SCHEDULED) {
            throw new IllegalArgumentException("Solo se pueden cancelar citas programadas.");
        }

        selfServiceCancellations.mark(appointmentId);
        try {
            appointmentService.cancel(companyId, appointmentId);
        } catch (IllegalArgumentException e) {
            if (AppointmentServiceImpl.CANNOT_CANCEL_PAID.equals(e.getMessage())) {
                throw new IllegalArgumentException(
                    "ya tiene un pago o abono registrado. Escríbele al negocio para revisarla."
                );
            }
            throw e;
        }
    }

    /** Cita programada del cliente que se puede mover, o vacío si no es suya. */
    @Transactional(readOnly = true)
    public Optional<MoveInfo> appointmentToMove(Long companyId, Long appointmentId, String phone) {
        return appointmentRepository.findByIdAndCompanyId(appointmentId, companyId)
            .filter(a -> a.getStatus() == AppointmentStatus.SCHEDULED)
            .filter(a -> PhoneNumbers.sameNumber(a.getClient().getPhone(), phone, properties.getDefaultCountryCode()))
            .map(a -> new MoveInfo(
                a.getId(),
                a.getServices().stream().map(i -> i.getCatalog().getId()).toList(),
                a.getServices().stream().mapToInt(AppointmentItem::getDurationMinutes).sum(),
                a.getEmployee().getId(),
                a.getEmployee().getName(),
                a.getAppointmentDate(),
                a.getStartTime(),
                a.getServices().stream().map(i -> i.getCatalog().getName()).toList()
            ));
    }

    /**
     * El cliente mueve su cita a otro día u hora, con el mismo profesional y los mismos servicios.
     * Es la misma cita: sus pagos y abonos siguen con ella (no se cancela ni se crea otra).
     */
    public BookedAppointment rescheduleAppointment(
        Long companyId, Long appointmentId, String phone, LocalDate date, LocalTime startTime
    ) {
        Appointment appointment = appointmentRepository.findByIdAndCompanyId(appointmentId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("No se encontró la cita."));
        if (!PhoneNumbers.sameNumber(
            appointment.getClient().getPhone(), phone, properties.getDefaultCountryCode()
        )) {
            throw new ResourceNotFoundException("No se encontró la cita.");
        }
        if (appointment.getStatus() != AppointmentStatus.SCHEDULED) {
            throw new IllegalArgumentException("Solo se pueden cambiar citas programadas.");
        }

        UpdateAppointmentRequest update = new UpdateAppointmentRequest();
        update.setClientId(appointment.getClient().getId());
        update.setEmployeeId(appointment.getEmployee().getId());
        update.setAppointmentDate(date);
        update.setStartTime(startTime);
        update.setNotes(appointment.getNotes());
        update.setServices(appointment.getServices().stream().map(i -> {
            AppointmentServiceRequest item = new AppointmentServiceRequest();
            item.setCatalogId(i.getCatalog().getId());
            return item;
        }).toList());

        // El bot ya le confirma el cambio al cliente: el aviso automático sobra.
        selfServiceCancellations.mark(appointmentId);
        appointmentService.update(companyId, appointmentId, update);

        Appointment moved = appointmentRepository.findByIdAndCompanyId(appointmentId, companyId).orElseThrow();
        LocalDateTime start = LocalDateTime.of(moved.getAppointmentDate(), moved.getStartTime());
        if (moved.getDepositDueAt() != null && moved.getDepositDueAt().isAfter(start)) {
            // El plazo del abono nunca pasa de la hora de la cita.
            moved.setDepositDueAt(start);
        }
        return toBookedAppointment(moved);
    }

    /**
     * Si en este momento no atiende ningún profesional (según sus horarios), cuándo abren.
     * Vacío si están atendiendo, si el negocio apagó el aviso o si no hay horarios cargados.
     */
    @Transactional(readOnly = true)
    public Optional<LocalDateTime> closedUntil(Long companyId) {
        boolean enabled = integrationRepository.findByCompanyId(companyId)
            .map(CompanyIntegration::isAfterHoursNotice)
            .orElse(false);
        if (!enabled) {
            return Optional.empty();
        }
        List<Schedule> schedules = employeeRepository.findAllByCompanyIdAndStatus(companyId, EmployeeStatus.ACTIVE)
            .stream()
            .flatMap(e -> scheduleRepository.findAllByEmployeeIdAndStatus(e.getId(), ScheduleStatus.ACTIVE).stream())
            .toList();
        return nextOpening(schedules, LocalDateTime.now(properties.zoneId()));
    }

    /** Vacío si alguien atiende en {@code now}; si no, la próxima hora de apertura (7 días). */
    static Optional<LocalDateTime> nextOpening(List<Schedule> schedules, LocalDateTime now) {
        if (schedules.isEmpty()) {
            return Optional.empty();
        }
        LocalDateTime best = null;
        for (int i = 0; i <= 7; i++) {
            LocalDate date = now.toLocalDate().plusDays(i);
            ScheduleDay day = ScheduleDay.valueOf(date.getDayOfWeek().name());
            for (Schedule s : schedules) {
                if (s.getDayOfWeek() != day) {
                    continue;
                }
                LocalDateTime start = LocalDateTime.of(date, s.getStartTime());
                LocalDateTime end = LocalDateTime.of(date, s.getEndTime());
                if (!now.isBefore(start) && now.isBefore(end)) {
                    return Optional.empty();
                }
                if (start.isAfter(now) && (best == null || start.isBefore(best))) {
                    best = start;
                }
            }
            if (best != null) {
                break;
            }
        }
        return Optional.ofNullable(best);
    }

    /** Guarda la calificación (1 a 5) de una cita; si ya tenía, la reemplaza. */
    public void rateAppointment(Long companyId, Long appointmentId, int score) {
        Appointment appointment = appointmentRepository.findByIdAndCompanyId(appointmentId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("No se encontró la cita."));
        AppointmentRating rating = ratingRepository.findByAppointmentId(appointmentId).orElseGet(AppointmentRating::new);
        rating.setCompanyId(companyId);
        rating.setAppointmentId(appointmentId);
        rating.setEmployeeId(appointment.getEmployee() == null ? null : appointment.getEmployee().getId());
        rating.setScore((short) Math.max(1, Math.min(5, score)));
        if (rating.getCreatedAt() == null) {
            rating.setCreatedAt(LocalDateTime.now(properties.zoneId()));
        }
        ratingRepository.save(rating);
    }

    public void commentRating(Long appointmentId, String comment) {
        ratingRepository.findByAppointmentId(appointmentId).ifPresent(r -> {
            String c = comment.trim();
            r.setComment(c.length() > 500 ? c.substring(0, 500) : c);
            ratingRepository.save(r);
        });
    }

    // ----------------------------------------------------------------------

    List<Slot> findSlots(
        Long companyId,
        LocalDate date,
        int durationMinutes,
        List<Long> catalogIds,
        Long employeeId,
        int stepMinutes
    ) {
        return findSlots(companyId, date, durationMinutes, catalogIds, employeeId, stepMinutes, null);
    }

    /** {@code movingAppointmentId}: la cita que se está moviendo no ocupa su propio horario. */
    List<Slot> findSlots(
        Long companyId,
        LocalDate date,
        int durationMinutes,
        List<Long> catalogIds,
        Long employeeId,
        int stepMinutes,
        Long movingAppointmentId
    ) {
        LocalDateTime now = LocalDateTime.now(properties.zoneId());
        if (date.isBefore(now.toLocalDate())) {
            return List.of();
        }
        if (durationMinutes <= 0) {
            throw new IllegalArgumentException("Selecciona al menos un servicio.");
        }
        int step = Math.max(5, Math.min(stepMinutes, 120));
        LocalTime earliest = date.equals(now.toLocalDate())
            ? now.toLocalTime().plusMinutes(MIN_LEAD_MINUTES)
            : LocalTime.MIN;
        if (date.equals(now.toLocalDate()) && earliest.isBefore(now.toLocalTime())) {
            // Pasó la medianoche al sumar el margen: ya no hay horarios hoy.
            return List.of();
        }

        List<Employee> employees;
        if (employeeId != null) {
            employees = employeeRepository.findByIdAndCompanyId(employeeId, companyId)
                .filter(e -> e.getStatus() == EmployeeStatus.ACTIVE)
                .map(List::of)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró el profesional."));
            if (!employees.get(0).offersAll(catalogIds)) {
                throw new IllegalArgumentException(
                    employees.get(0).getName() + " no ofrece ese servicio."
                );
            }
        } else {
            // "Me da igual": solo entre los que hacen todos los servicios pedidos.
            employees = employeeRepository.findAllByCompanyIdAndStatus(companyId, EmployeeStatus.ACTIVE)
                .stream()
                .filter(e -> e.offersAll(catalogIds))
                .toList();
        }

        ScheduleDay day = ScheduleDay.valueOf(date.getDayOfWeek().name());
        List<Slot> slots = new ArrayList<>();

        for (Employee employee : employees) {
            List<Appointment> busy = appointmentRepository
                .findAllByEmployeeIdAndAppointmentDate(employee.getId(), date)
                .stream()
                .filter(a -> a.getStatus() != AppointmentStatus.CANCELLED)
                .filter(a -> !a.getId().equals(movingAppointmentId))
                .toList();

            for (Schedule schedule : scheduleRepository.findAllByEmployeeIdAndDayOfWeekAndStatus(
                employee.getId(), day, ScheduleStatus.ACTIVE
            )) {
                slots.addAll(slotsInRange(
                    employee, schedule.getStartTime(), schedule.getEndTime(),
                    durationMinutes, step, earliest, busy
                ));
            }
        }

        slots.sort(Comparator.comparing(Slot::startTime).thenComparing(Slot::employeeName));
        return slots;
    }

    static List<Slot> slotsInRange(
        Employee employee,
        LocalTime rangeStart,
        LocalTime rangeEnd,
        int durationMinutes,
        int step,
        LocalTime earliest,
        List<Appointment> busy
    ) {
        List<Slot> result = new ArrayList<>();
        LocalTime start = rangeStart;
        while (true) {
            LocalTime end = start.plusMinutes(durationMinutes);
            // end <= start significa que se pasó de medianoche.
            if (!end.isAfter(start) || end.isAfter(rangeEnd)) {
                break;
            }
            if (!start.isBefore(earliest) && !overlaps(start, end, busy)) {
                result.add(new Slot(employee.getId(), employee.getName(), start, end));
            }
            LocalTime next = start.plusMinutes(step);
            if (!next.isAfter(start)) {
                break;
            }
            start = next;
        }
        return result;
    }

    private static boolean overlaps(LocalTime start, LocalTime end, List<Appointment> busy) {
        return busy.stream().anyMatch(a ->
            start.isBefore(a.getEndTime()) && end.isAfter(a.getStartTime())
        );
    }

    private static EmployeeItem toEmployeeItem(Employee e) {
        return new EmployeeItem(
            e.getId(), e.getName(), e.getPosition(), e.getServiceIds().stream().sorted().toList()
        );
    }

    private List<Catalog> findActiveCatalogs(Long companyId, List<Long> catalogIds) {
        if (catalogIds == null || catalogIds.isEmpty()) {
            throw new IllegalArgumentException("Selecciona al menos un servicio.");
        }
        return catalogIds.stream()
            .map(id -> catalogRepository.findByIdAndCompanyId(id, companyId)
                .filter(c -> c.getStatus() == CatalogStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException(
                    "No se encontró el servicio con id: " + id
                )))
            .toList();
    }

    private Optional<Client> findClient(Long companyId, String phone) {
        String country = properties.getDefaultCountryCode();
        if (PhoneNumbers.toWhatsapp(phone, country) == null) {
            return Optional.empty();
        }
        return clientRepository.findAllByCompanyIdAndStatus(companyId, ClientStatus.ACTIVE)
            .stream()
            .filter(c -> PhoneNumbers.sameNumber(c.getPhone(), phone, country))
            .min(Comparator.comparing(Client::getId));
    }

    private Client createClient(Long companyId, String fullName, String phone) {
        Company company = companyRepository.getReferenceById(companyId);
        String name = fullName.trim().replaceAll("\\s+", " ");
        int space = name.indexOf(' ');

        Client client = new Client();
        client.setCompany(company);
        client.setFirstName(truncate(space > 0 ? name.substring(0, space) : name, 100));
        client.setLastName(truncate(space > 0 ? name.substring(space + 1) : "", 100));
        client.setDocumentType("CC");
        client.setPhone(PhoneNumbers.toWhatsapp(phone, properties.getDefaultCountryCode()));
        client.setStatus(ClientStatus.ACTIVE);
        return clientRepository.save(client);
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    private ClientItem toClientItem(Client client) {
        return new ClientItem(
            client.getId(),
            (client.getFirstName() + " " + client.getLastName()).trim(),
            client.getPhone(),
            PhoneNumbers.toWhatsapp(client.getPhone(), properties.getDefaultCountryCode())
        );
    }

    private BookedAppointment toBookedAppointment(Appointment appointment) {
        BigDecimal total = appointment.getServices().stream()
            .map(AppointmentItem::getPrice)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new BookedAppointment(
            appointment.getId(),
            appointment.getAppointmentDate(),
            appointment.getStartTime(),
            appointment.getEndTime(),
            appointment.getStatus().name(),
            appointment.getEmployee().getName(),
            appointment.getServices().stream().map(i -> i.getCatalog().getName()).toList(),
            total,
            AppointmentResponseBuilder.calculateRequiredDeposit(appointment),
            appointment.getDepositDueAt()
        );
    }

    /**
     * Plazo para pagar el abono: ahora más las horas que configuró el negocio, sin pasar
     * de la hora de la cita. Null si no exige abono o si el negocio no cancela por abono.
     */
    private LocalDateTime depositDueAt(Long companyId, Appointment appointment) {
        if (AppointmentResponseBuilder.calculateRequiredDeposit(appointment).signum() <= 0) {
            return null;
        }
        int hours = profileRepository.findById(companyId)
            .map(CompanyProfile::getDepositCancelHours)
            .orElse(CompanyProfile.DEFAULT_DEPOSIT_CANCEL_HOURS);
        if (hours <= 0) {
            return null;
        }
        LocalDateTime due = LocalDateTime.now(properties.zoneId()).plusHours(hours).withSecond(0).withNano(0);
        LocalDateTime start = LocalDateTime.of(appointment.getAppointmentDate(), appointment.getStartTime());
        return due.isAfter(start) ? start : due;
    }

    private static ServiceItem toServiceItem(Catalog catalog) {
        return new ServiceItem(
            catalog.getId(),
            catalog.getName(),
            catalog.getPrice(),
            catalog.getDurationMinutes(),
            catalog.isDepositRequired() ? catalog.getDepositAmount() : null
        );
    }
}
