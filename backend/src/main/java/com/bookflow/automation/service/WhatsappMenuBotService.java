package com.bookflow.automation.service;

import com.bookflow.automation.config.AutomationProperties;
import com.bookflow.automation.dto.ChatDtos.ChatReply;
import com.bookflow.automation.dto.ChatDtos.ChatRequest;
import com.bookflow.automation.dto.ChatDtos.Option;
import com.bookflow.automation.dto.ChatDtos.OutgoingMessage;
import com.bookflow.automation.dto.IntegrationDtos.AgendaItem;
import com.bookflow.automation.dto.IntegrationDtos.BookedAppointment;
import com.bookflow.automation.dto.IntegrationDtos.ClientItem;
import com.bookflow.automation.dto.IntegrationDtos.ContextResponse;
import com.bookflow.automation.dto.IntegrationDtos.CreateAppointmentRequest;
import com.bookflow.automation.dto.IntegrationDtos.EmployeeItem;
import com.bookflow.automation.dto.IntegrationDtos.MoveInfo;
import com.bookflow.automation.dto.IntegrationDtos.ServiceItem;
import com.bookflow.automation.dto.IntegrationDtos.Slot;
import com.bookflow.automation.entity.WhatsappSession;
import com.bookflow.automation.repository.WhatsappSessionRepository;
import com.bookflow.automation.whatsapp.HumanHandoffRequested;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Bot de WhatsApp por menús, sin IA. Guarda en qué paso va cada cliente
 * (tabla whatsapp_sessions) y responde con botones y listas de WhatsApp.
 *
 * Flujo para agendar: servicio, profesional, día, hora, nombre (si es cliente
 * nuevo) y confirmación. También muestra y cancela las próximas citas.
 * El cliente puede tocar las opciones o escribir su número; "menu" vuelve al inicio.
 *
 * Si quien escribe es un profesional de la empresa (su teléfono está en Empleados),
 * el menú le muestra sus propias citas de hoy, mañana o la semana.
 *
 * El cliente puede pedir hablar con una persona (opción del menú o escribiendo "asesor").
 * Desde ahí el bot no le responde durante {@link #HANDOFF_HOURS} horas sin actividad,
 * o hasta que escriba "menu" o el negocio lo devuelva al bot desde la app.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class WhatsappMenuBotService {

    static final int SESSION_MINUTES = 30;
    static final int DAYS_AHEAD = 14;
    static final int MAX_ROWS = 10;
    static final int SLOTS_PER_PAGE = 9;
    static final int AGENDA_DAYS = 7;
    static final int HANDOFF_HOURS = 12;
    /** Tiempo para responder la calificación después de que se completa la cita. */
    static final int RATING_HOURS = 48;

    private static final Locale ES = Locale.forLanguageTag("es-CO");
    private static final DateTimeFormatter DAY_TITLE = DateTimeFormatter.ofPattern("EEE d MMM", ES);
    private static final DateTimeFormatter DAY_LONG = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ES);
    private static final Set<String> RESET_WORDS = Set.of(
        "menu", "menú", "inicio", "hola", "buenas", "0", "volver", "salir"
    );

    private final IntegrationApiService api;
    private final WhatsappSessionRepository sessionRepository;
    private final AutomationProperties properties;
    private static final Set<String> BACK_TO_BOT_WORDS = Set.of("menu", "menú", "bot");
    private static final Set<String> HUMAN_WORDS = Set.of(
        "asesor", "asesora", "asesoria", "asesoría", "humano", "humana", "persona", "agente", "operador"
    );

    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher events;

    public enum Step {
        MENU, SERVICE, EMPLOYEE, DAY, TIME, NAME, CONFIRM, CANCEL_PICK, CANCEL_CONFIRM,
        MOVE_PICK, MOVE_CONFIRM,
        /** Se le pidió calificar la cita (1 a 5); {@code RATING_COMMENT}: puede dejar un comentario. */
        RATING, RATING_COMMENT,
        /** Atiende una persona del negocio: el bot no responde. */
        HUMAN
    }

    /** Lo que el cliente va eligiendo. Se guarda como JSON en la sesión. */
    @Data
    static class Draft {
        Long catalogId;
        Long employeeId;            // null = le da igual
        LocalDate date;
        LocalTime startTime;
        Long slotEmployeeId;
        String name;
        int slotPage;
        int servicePage;
        Long appointmentId;
        // Cambiar una cita: mismos servicios y profesional, otro día u hora.
        boolean moving;
        List<Long> moveCatalogIds = new ArrayList<>();
        int moveDuration;
        List<String> options = new ArrayList<>();   // ids en el orden mostrado, para respuestas con número
    }

    public ChatReply handle(Long companyId, ChatRequest request) {
        String phone = PhoneNumbers.toWhatsapp(request.phone(), properties.getDefaultCountryCode());
        if (phone == null) {
            throw new IllegalArgumentException("Teléfono inválido.");
        }

        WhatsappSession session = sessionRepository.findByCompanyIdAndPhone(companyId, phone)
            .orElseGet(() -> newSession(companyId, phone));

        LocalDateTime now = LocalDateTime.now(properties.zoneId());
        String text = request.text() == null ? "" : request.text().trim();
        if (request.name() != null && !request.name().isBlank()) {
            session.setContactName(truncate(request.name().trim(), 120));
        }

        boolean withHuman = Step.HUMAN.name().equals(session.getState());
        if (withHuman && session.getUpdatedAt() != null
            && session.getUpdatedAt().isAfter(now.minusHours(HANDOFF_HOURS))
            && !BACK_TO_BOT_WORDS.contains(normalize(text))) {
            // Una persona del negocio atiende este chat: el bot no responde.
            session.setUpdatedAt(now);
            sessionRepository.save(session);
            return new ChatReply(List.of());
        }

        // Calificación pendiente: un número del 1 al 5 la responde; cualquier otra cosa sigue al bot.
        if (Step.RATING.name().equals(session.getState()) && session.getUpdatedAt() != null
            && session.getUpdatedAt().isAfter(now.minusHours(RATING_HOURS))) {
            Integer score = ratingFrom(text);
            Draft pending = readDraft(session.getData());
            if (score != null && pending.getAppointmentId() != null) {
                Conversation c = new Conversation(companyId, phone, request.name(), pending);
                c.onRating(score);
                return save(session, c, now);
            }
        }

        boolean expired = withHuman
            || Step.RATING.name().equals(session.getState())
            || session.getUpdatedAt() == null
            || session.getUpdatedAt().isBefore(now.minusMinutes(SESSION_MINUTES));

        Draft draft = expired ? new Draft() : readDraft(session.getData());
        Step step = expired ? Step.MENU : Step.valueOf(session.getState());

        String choice = resolveChoice(request.selectionId(), text, draft);

        Conversation c = new Conversation(companyId, phone, request.name(), draft);

        if (step != Step.NAME && request.selectionId() == null && c.wantsHuman(text)) {
            c.startHandoff();
        } else if (expired || RESET_WORDS.contains(normalize(text)) && request.selectionId() == null) {
            if (expired) {
                c.afterHoursNotice();
            }
            c.showMenu(true);
        } else {
            c.handle(step, choice, text);
        }
        return save(session, c, now);
    }

    private ChatReply save(WhatsappSession session, Conversation c, LocalDateTime now) {
        if (c.next == Step.HUMAN) {
            if (session.getHandoffAt() == null) {
                session.setHandoffAt(now);
            }
            events.publishEvent(new HumanHandoffRequested(c.companyId, c.phone, session.getContactName()));
        } else {
            session.setHandoffAt(null);
        }
        session.setState(c.next.name());
        session.setData(writeDraft(c.draft));
        session.setUpdatedAt(now);
        sessionRepository.save(session);

        return new ChatReply(c.out);
    }

    // ------------------------------------------------------------------ conversación

    /** Estado de una sola respuesta del bot. */
    private class Conversation {

        final Long companyId;
        final String phone;
        final String profileName;
        final Draft draft;
        final List<OutgoingMessage> out = new ArrayList<>();
        Step next = Step.MENU;
        ContextResponse context;
        Optional<EmployeeItem> staff;

        Conversation(Long companyId, String phone, String profileName, Draft draft) {
            this.companyId = companyId;
            this.phone = phone;
            this.profileName = profileName == null ? "" : profileName.trim();
            this.draft = draft;
        }

        ContextResponse context() {
            if (context == null) {
                context = api.context(companyId);
            }
            return context;
        }

        void handle(Step step, String choice, String text) {
            switch (step) {
                case MENU -> onMenu(choice);
                case SERVICE -> onService(choice);
                case EMPLOYEE -> onEmployee(choice);
                case DAY -> onDay(choice);
                case TIME -> onTime(choice);
                case NAME -> onName(choice, text);
                case CONFIRM -> onConfirm(choice);
                case CANCEL_PICK -> onCancelPick(choice);
                case CANCEL_CONFIRM -> onCancelConfirm(choice);
                case MOVE_PICK -> onMovePick(choice);
                case MOVE_CONFIRM -> onMoveConfirm(choice);
                case RATING_COMMENT -> onRatingComment(text);
                case HUMAN, RATING -> showMenu(true);
            }
        }

        /** El profesional de la empresa que está escribiendo, si es uno. */
        Optional<EmployeeItem> staff() {
            if (staff == null) {
                staff = api.findEmployeeByPhone(companyId, phone);
            }
            return staff;
        }

        // ---- menú

        void showMenu(boolean greet) {
            if (staff().isPresent()) {
                showStaffMenu(greet);
                return;
            }
            showClientMenu(greet);
        }

        void showClientMenu(boolean greet) {
            reset(draft);
            String hello = greet
                ? "¡Hola" + (profileName.isBlank() ? "" : " " + firstWord(profileName)) + "! Bienvenido a "
                    + context().companyName() + ". ¿Qué quieres hacer?"
                : "¿Qué quieres hacer?";
            buttons(hello, List.of(
                new Option("m:book", "Agendar cita"),
                new Option("m:list", "Mis citas"),
                new Option("m:move", "Cambiar mi cita"),
                new Option("m:cancel", "Cancelar cita"),
                new Option("m:info", "Horarios y ubicación"),
                new Option("m:human", "Hablar con un asesor")
            ));
            next = Step.MENU;
        }

        void onMenu(String choice) {
            if (choice == null) {
                showMenu(true);
                return;
            }
            if (choice.startsWith("s:") && staff().isPresent()) {
                onStaffMenu(choice);
                return;
            }
            switch (choice) {
                case "m:book" -> {
                    draft.setServicePage(0);
                    askService();
                }
                case "m:list" -> showMyAppointments();
                case "m:cancel" -> askCancel();
                case "m:move" -> askMove();
                case "m:info" -> showInfo();
                case "m:human" -> startHandoff();
                default -> showMenu(false);
            }
        }

        // ---- información y asesor

        void showInfo() {
            text(infoText(context()));
            showMenu(false);
        }

        /** Pidió hablar con una persona (y no es un empleado del negocio). */
        boolean wantsHuman(String text) {
            return asksForHuman(text) && staff().isEmpty();
        }

        void startHandoff() {
            reset(draft);
            String hours = context().businessHours();
            Optional<LocalDateTime> closed = closedUntil();
            text("Listo 🙌 Le avisé al equipo de *" + context().companyName() + "*. "
                + (closed.isPresent()
                    ? "Ahora estamos fuera del horario de atención; una persona te escribirá por este chat "
                        + endSentence(whenOpen(closed.get(), LocalDate.now(properties.zoneId())))
                    : "Una persona te escribirá por este chat lo antes posible.")
                + (hours == null || hours.isBlank() ? "" : "\n\n🕒 Horario de atención: " + hours.trim())
                + "\n\nMientras tanto no te responderé automáticamente. Si quieres volver al menú, escribe *menu*.");
            next = Step.HUMAN;
        }

        // ---- fuera de horario

        Optional<LocalDateTime> closedHint;

        Optional<LocalDateTime> closedUntil() {
            if (closedHint == null) {
                closedHint = api.closedUntil(companyId);
            }
            return closedHint;
        }

        /** Al empezar la conversación fuera de horario, el cliente sabe que nadie está atendiendo. */
        void afterHoursNotice() {
            if (staff().isPresent()) {
                return;
            }
            closedUntil().ifPresent(open -> text(afterHoursText(open, LocalDate.now(properties.zoneId()))));
        }

        // ---- cambiar la cita

        void askMove() {
            List<BookedAppointment> appointments = api.upcomingAppointments(companyId, phone);
            if (appointments.isEmpty()) {
                text("No tienes citas programadas para cambiar.");
                showMenu(false);
                return;
            }
            if (appointments.size() == 1) {
                onMovePick("appt:" + appointments.get(0).id());
                return;
            }
            List<Option> rows = appointments.stream().limit(MAX_ROWS)
                .map(a -> new Option("appt:" + a.id(),
                    truncate(capitalize(DAY_TITLE.format(a.date())) + " " + hour(a.startTime()), 24),
                    truncate(String.join(", ", a.services()) + " con " + a.employeeName(), 72)))
                .toList();
            list("¿Cuál cita quieres cambiar?", "Ver citas", rows);
            next = Step.MOVE_PICK;
        }

        void onMovePick(String choice) {
            Long id = idFrom(choice, "appt:");
            Optional<MoveInfo> info = id == null ? Optional.empty() : api.appointmentToMove(companyId, id, phone);
            if (info.isEmpty()) {
                retry(this::askMove);
                return;
            }
            MoveInfo m = info.get();
            draft.setAppointmentId(m.id());
            draft.setMoving(true);
            draft.setMoveCatalogIds(new ArrayList<>(m.catalogIds()));
            draft.setMoveDuration(m.durationMinutes());
            draft.setEmployeeId(m.employeeId());
            text("Vamos a cambiar tu cita de " + String.join(", ", m.services()) + " con " + m.employeeName()
                + " (" + DAY_LONG.format(m.date()) + " a las " + hour(m.startTime()) + ").");
            askDay();
        }

        void askMoveConfirm() {
            buttons("¿Cambio tu cita para el " + DAY_LONG.format(draft.getDate()) + " a las "
                    + hour(draft.getStartTime()) + " con " + employeeName(draft.getSlotEmployeeId()) + "?",
                List.of(new Option("ok", "Sí, cambiarla"), new Option("no", "No")));
            next = Step.MOVE_CONFIRM;
        }

        void onMoveConfirm(String choice) {
            if ("no".equals(choice)) {
                text("Listo, tu cita sigue como estaba.");
                showMenu(false);
                return;
            }
            if (!"ok".equals(choice)) {
                retry(this::askMoveConfirm);
                return;
            }
            boolean stillFree = slots(draft.getDate()).stream().anyMatch(s ->
                s.startTime().equals(draft.getStartTime()) && s.employeeId().equals(draft.getSlotEmployeeId())
            );
            if (!stillFree) {
                text("Ese horario se acaba de ocupar. Elige otro, por favor.");
                draft.setSlotPage(0);
                askTime();
                return;
            }
            try {
                BookedAppointment moved = api.rescheduleAppointment(
                    companyId, draft.getAppointmentId(), phone, draft.getDate(), draft.getStartTime());
                text("✅ Listo, tu cita quedó para el " + DAY_LONG.format(moved.date()) + " a las "
                    + hour(moved.startTime()) + " con " + moved.employeeName() + ".");
                showMenu(false);
            } catch (IllegalArgumentException | ResourceNotFoundException e) {
                text("No pude cambiar tu cita: " + e.getMessage());
                showMenu(false);
            }
        }

        // ---- calificación

        void onRating(int score) {
            api.rateAppointment(companyId, draft.getAppointmentId(), score);
            if (score <= 3) {
                text("Gracias por contarnos 🙏 Sentimos que no haya sido una gran experiencia. "
                    + "Si quieres, escríbenos aquí qué pasó y se lo haremos saber al equipo.");
                draft.setOptions(new ArrayList<>());
                next = Step.RATING_COMMENT;
            } else {
                text("¡Gracias por tu calificación! " + "⭐".repeat(score) + " Nos alegra que te haya ido bien. "
                    + "Cuando quieras agendar otra cita, escribe *menu*.");
                next = Step.MENU;
            }
        }

        void onRatingComment(String text) {
            if (text == null || text.isBlank()) {
                showMenu(true);
                return;
            }
            api.commentRating(draft.getAppointmentId(), text);
            text("Gracias, ya se lo pasamos al equipo. Escribe *menu* cuando quieras agendar.");
            next = Step.MENU;
        }

        // ---- profesionales

        void showStaffMenu(boolean greet) {
            reset(draft);
            String hello = greet
                ? "¡Hola " + firstWord(staff().get().name()) + "! 👋 ¿Qué citas quieres ver?"
                : "¿Qué más quieres ver?";
            buttons(hello, List.of(
                new Option("s:today", "Mis citas de hoy"),
                new Option("s:tomorrow", "Mis citas de mañana"),
                new Option("s:week", "Próximos " + AGENDA_DAYS + " días"),
                new Option("s:client", "Agendar como cliente")
            ));
            next = Step.MENU;
        }

        void onStaffMenu(String choice) {
            LocalDate today = LocalDate.now(properties.zoneId());
            switch (choice) {
                case "s:today" -> showAgenda(today, today, "hoy");
                case "s:tomorrow" -> showAgenda(today.plusDays(1), today.plusDays(1), "mañana");
                case "s:week" -> showAgenda(today, today.plusDays(AGENDA_DAYS - 1),
                    "los próximos " + AGENDA_DAYS + " días");
                case "s:client" -> showClientMenu(false);
                default -> showStaffMenu(false);
            }
        }

        void showAgenda(LocalDate from, LocalDate to, String label) {
            List<AgendaItem> items = api.employeeAgenda(companyId, staff().get().id(), from, to);
            if (items.isEmpty()) {
                text("No tienes citas programadas para " + label + ".");
            } else {
                text(agendaText(items, from.equals(to), label));
            }
            showStaffMenu(false);
        }

        // ---- agendar

        void askService() {
            List<ServiceItem> services = context().services();
            if (services.isEmpty()) {
                text("Por ahora no hay servicios disponibles para agendar. Escríbenos al "
                    + context().companyPhone() + ".");
                next = Step.MENU;
                return;
            }
            draft.setCatalogId(null);
            // WhatsApp muestra hasta 10 filas: con más servicios se pagina con "Más servicios".
            boolean paged = services.size() > MAX_ROWS;
            int perPage = paged ? MAX_ROWS - 1 : MAX_ROWS;
            int from = draft.getServicePage() * perPage;
            if (from >= services.size()) {
                from = 0;
                draft.setServicePage(0);
            }
            List<Option> rows = new ArrayList<>();
            services.stream().skip(from).limit(perPage)
                .map(s -> new Option("svc:" + s.id(), s.name(),
                    money(s.price()) + " · " + s.durationMinutes() + " min"
                        + (hasDeposit(s) ? " · abono " + money(s.depositAmount()) : "")))
                .forEach(rows::add);
            if (paged) {
                boolean last = from + perPage >= services.size();
                rows.add(last
                    ? new Option("svc:more", "Ver los primeros", "Volver al inicio de la lista")
                    : new Option("svc:more", "Más servicios", "Ver el resto de servicios"));
            }
            list("¿Qué servicio quieres?", "Ver servicios", rows);
            next = Step.SERVICE;
        }

        void onService(String choice) {
            if ("svc:more".equals(choice)) {
                List<ServiceItem> services = context().services();
                int perPage = MAX_ROWS - 1;
                int nextFrom = (draft.getServicePage() + 1) * perPage;
                draft.setServicePage(nextFrom >= services.size() ? 0 : draft.getServicePage() + 1);
                askService();
                return;
            }
            Long id = idFrom(choice, "svc:");
            if (id == null || context().services().stream().noneMatch(s -> s.id().equals(id))) {
                retry(this::askService);
                return;
            }
            draft.setCatalogId(id);
            askEmployee();
        }

        void askEmployee() {
            List<EmployeeItem> employees = employeesFor(draft.getCatalogId());
            if (employees.isEmpty() && !context().employees().isEmpty()) {
                text("Por ahora nadie del equipo tiene ese servicio en su agenda. Escríbenos al "
                    + context().companyPhone() + " y te ayudamos.");
                showMenu(false);
                return;
            }
            if (employees.size() <= 1) {
                draft.setEmployeeId(employees.isEmpty() ? null : employees.get(0).id());
                askDay();
                return;
            }
            List<Option> rows = new ArrayList<>();
            rows.add(new Option("emp:0", "Me da igual", "El primero disponible"));
            employees.stream().limit(MAX_ROWS - 1)
                .forEach(e -> rows.add(new Option("emp:" + e.id(), e.name())));
            list("¿Con quién quieres tu cita?", "Ver profesionales", rows);
            next = Step.EMPLOYEE;
        }

        void onEmployee(String choice) {
            Long id = idFrom(choice, "emp:");
            if (id == null || (id != 0 && employeesFor(draft.getCatalogId()).stream()
                .noneMatch(e -> e.id().equals(id)))) {
                retry(this::askEmployee);
                return;
            }
            draft.setEmployeeId(id == 0 ? null : id);
            askDay();
        }

        void askDay() {
            LocalDate today = LocalDate.now(properties.zoneId());
            List<Option> rows = new ArrayList<>();
            for (int i = 0; i < DAYS_AHEAD && rows.size() < MAX_ROWS; i++) {
                LocalDate day = today.plusDays(i);
                int count = distinctTimes(slots(day)).size();
                if (count > 0) {
                    String title = i == 0 ? "Hoy" : i == 1 ? "Mañana" : capitalize(DAY_TITLE.format(day));
                    rows.add(new Option("day:" + day, title,
                        capitalize(DAY_LONG.format(day)) + " · " + count + " horarios"));
                }
            }
            if (rows.isEmpty()) {
                text("No encontré horarios libres en los próximos " + DAYS_AHEAD
                    + " días. Escríbenos al " + context().companyPhone() + " y te ayudamos.");
                showMenu(false);
                return;
            }
            list("¿Qué día te queda bien?", "Ver días", rows);
            next = Step.DAY;
        }

        void onDay(String choice) {
            if (choice == null || !choice.startsWith("day:")) {
                retry(this::askDay);
                return;
            }
            draft.setDate(LocalDate.parse(choice.substring(4)));
            draft.setSlotPage(0);
            askTime();
        }

        void askTime() {
            List<Slot> times = distinctTimes(slots(draft.getDate()));
            if (times.isEmpty()) {
                text("Ese día ya no tiene horarios libres.");
                askDay();
                return;
            }
            int from = draft.getSlotPage() * SLOTS_PER_PAGE;
            if (from >= times.size()) {
                from = 0;
                draft.setSlotPage(0);
            }
            List<Option> rows = new ArrayList<>();
            times.stream().skip(from).limit(SLOTS_PER_PAGE).forEach(s -> rows.add(new Option(
                "slot:" + s.startTime() + "|" + s.employeeId(),
                hour(s.startTime()),
                draft.getEmployeeId() == null ? "Con " + s.employeeName() : null
            )));
            if (from + SLOTS_PER_PAGE < times.size()) {
                rows.add(new Option("more", "Más horarios", "Ver horas más tarde"));
            }
            list("Horarios libres el " + DAY_LONG.format(draft.getDate()) + ":", "Ver horarios", rows);
            next = Step.TIME;
        }

        void onTime(String choice) {
            if ("more".equals(choice)) {
                draft.setSlotPage(draft.getSlotPage() + 1);
                askTime();
                return;
            }
            if (choice == null || !choice.startsWith("slot:")) {
                retry(this::askTime);
                return;
            }
            String[] parts = choice.substring(5).split("\\|");
            draft.setStartTime(LocalTime.parse(parts[0]));
            draft.setSlotEmployeeId(Long.valueOf(parts[1]));
            if (draft.isMoving()) {
                askMoveConfirm();
                return;
            }

            Optional<ClientItem> client = api.findClientByPhone(companyId, phone);
            if (client.isPresent()) {
                draft.setName(client.get().name());
                askConfirm();
            } else {
                askName();
            }
        }

        void askName() {
            if (!profileName.isBlank()) {
                buttons("¿A nombre de quién agendamos la cita? Elige la opción o escribe el nombre completo.",
                    List.of(new Option("name:profile", truncate("Usar " + firstWord(profileName), 20))));
            } else {
                text("¿A nombre de quién agendamos la cita? Escribe el nombre completo.");
                draft.setOptions(new ArrayList<>());
            }
            next = Step.NAME;
        }

        void onName(String choice, String text) {
            String name = "name:profile".equals(choice) ? profileName : text;
            if (name == null || name.trim().length() < 2) {
                retry(this::askName);
                return;
            }
            draft.setName(truncate(name.trim().replaceAll("\\s+", " "), 120));
            askConfirm();
        }

        void askConfirm() {
            ServiceItem service = service(draft.getCatalogId());
            buttons(
                "Revisa tu cita:\n"
                    + "• " + service.name() + " (" + money(service.price()) + ")\n"
                    + "• " + capitalize(DAY_LONG.format(draft.getDate())) + " a las " + hour(draft.getStartTime()) + "\n"
                    + "• Con " + employeeName(draft.getSlotEmployeeId()) + "\n"
                    + "• A nombre de " + draft.getName()
                    + (hasDeposit(service)
                        ? "\n• Abono para reservar: " + money(service.depositAmount())
                        : ""),
                List.of(new Option("ok", "Confirmar"), new Option("no", "Cancelar"))
            );
            next = Step.CONFIRM;
        }

        void onConfirm(String choice) {
            if ("no".equals(choice)) {
                text("Listo, no agendé nada.");
                showMenu(false);
                return;
            }
            if (!"ok".equals(choice)) {
                retry(this::askConfirm);
                return;
            }
            // Se revisa antes de crear: si la creación falla dentro de la transacción,
            // la transacción queda marcada para rollback y se perdería la sesión.
            boolean stillFree = slots(draft.getDate()).stream().anyMatch(s ->
                s.startTime().equals(draft.getStartTime()) && s.employeeId().equals(draft.getSlotEmployeeId())
            );
            if (!stillFree) {
                text("Ese horario se acaba de ocupar. Elige otro, por favor.");
                draft.setSlotPage(0);
                askTime();
                return;
            }
            try {
                BookedAppointment booked = api.createAppointment(companyId, new CreateAppointmentRequest(
                    phone, draft.getName(), List.of(draft.getCatalogId()), draft.getDate(),
                    draft.getStartTime(), draft.getSlotEmployeeId(), null
                ));
                text("✅ ¡Cita agendada! " + capitalize(DAY_LONG.format(booked.date())) + " a las "
                    + hour(booked.startTime()) + " con " + booked.employeeName()
                    + ". Si necesitas cambiarla o cancelarla, escribe *menu*.");
                if (booked.depositRequired() != null && booked.depositRequired().signum() > 0) {
                    text(depositMessage(booked.depositRequired(), context(), booked.depositDueAt(),
                        LocalDate.now(properties.zoneId())));
                }
                next = Step.MENU;
            } catch (IllegalArgumentException | ResourceNotFoundException e) {
                text("Ese horario se acaba de ocupar. Elige otro, por favor.");
                draft.setSlotPage(0);
                askTime();
            }
        }

        // ---- consultar y cancelar

        void showMyAppointments() {
            List<BookedAppointment> appointments = api.upcomingAppointments(companyId, phone);
            if (appointments.isEmpty()) {
                text("No tienes citas programadas.");
            } else {
                StringBuilder sb = new StringBuilder("Tus próximas citas:");
                for (BookedAppointment a : appointments) {
                    sb.append("\n• ").append(capitalize(DAY_LONG.format(a.date())))
                        .append(" ").append(hour(a.startTime()))
                        .append(" · ").append(String.join(", ", a.services()))
                        .append(" con ").append(a.employeeName());
                }
                text(sb.toString());
            }
            showMenu(false);
        }

        void askCancel() {
            List<BookedAppointment> appointments = api.upcomingAppointments(companyId, phone);
            if (appointments.isEmpty()) {
                text("No tienes citas programadas para cancelar.");
                showMenu(false);
                return;
            }
            List<Option> rows = appointments.stream().limit(MAX_ROWS)
                .map(a -> new Option("appt:" + a.id(),
                    truncate(capitalize(DAY_TITLE.format(a.date())) + " " + hour(a.startTime()), 24),
                    truncate(String.join(", ", a.services()) + " con " + a.employeeName(), 72)))
                .toList();
            list("¿Cuál cita quieres cancelar?", "Ver citas", rows);
            next = Step.CANCEL_PICK;
        }

        void onCancelPick(String choice) {
            Long id = idFrom(choice, "appt:");
            if (id == null) {
                retry(this::askCancel);
                return;
            }
            draft.setAppointmentId(id);
            buttons("¿Seguro que quieres cancelar esa cita?",
                List.of(new Option("ok", "Sí, cancelar"), new Option("no", "No")));
            next = Step.CANCEL_CONFIRM;
        }

        void onCancelConfirm(String choice) {
            boolean owned = draft.getAppointmentId() != null
                && api.upcomingAppointments(companyId, phone).stream()
                    .anyMatch(a -> a.id().equals(draft.getAppointmentId()));
            if ("ok".equals(choice) && !owned) {
                text("Esa cita ya no está programada.");
                showMenu(false);
            } else if ("ok".equals(choice)) {
                try {
                    api.cancelAppointment(companyId, draft.getAppointmentId(), phone);
                    text("Tu cita fue cancelada.");
                } catch (IllegalArgumentException | ResourceNotFoundException e) {
                    text("No pude cancelar esa cita: " + e.getMessage());
                }
                showMenu(false);
            } else if ("no".equals(choice)) {
                text("Perfecto, tu cita sigue en pie.");
                showMenu(false);
            } else {
                buttons("¿Seguro que quieres cancelar esa cita?",
                    List.of(new Option("ok", "Sí, cancelar"), new Option("no", "No")));
                next = Step.CANCEL_CONFIRM;
            }
        }

        // ---- utilidades

        void retry(Runnable ask) {
            text("No entendí tu respuesta. Toca una opción o escribe su número (o *menu* para volver, "
                + "o *asesor* para hablar con una persona).");
            ask.run();
        }

        List<Slot> slots(LocalDate date) {
            if (draft.isMoving()) {
                return api.findSlots(companyId, date, draft.getMoveDuration(), draft.getMoveCatalogIds(),
                    draft.getEmployeeId(), 30, draft.getAppointmentId());
            }
            int duration = service(draft.getCatalogId()).durationMinutes();
            return api.findSlots(
                companyId, date, duration, List.of(draft.getCatalogId()), draft.getEmployeeId(), 30
            );
        }

        /** Profesionales que hacen ese servicio (los que no tienen ninguno marcado hacen todos). */
        List<EmployeeItem> employeesFor(Long catalogId) {
            return context().employees().stream().filter(e -> e.offers(catalogId)).toList();
        }

        ServiceItem service(Long id) {
            return context().services().stream().filter(s -> s.id().equals(id)).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Servicio no disponible."));
        }

        String employeeName(Long id) {
            return context().employees().stream().filter(e -> e.id().equals(id))
                .map(EmployeeItem::name).findFirst().orElse("el profesional");
        }

        void text(String body) {
            out.add(OutgoingMessage.text(body));
        }

        void buttons(String body, List<Option> options) {
            draft.setOptions(options.stream().map(Option::id).toList());
            out.add(OutgoingMessage.buttons(body, options));
        }

        void list(String body, String buttonText, List<Option> options) {
            draft.setOptions(options.stream().map(Option::id).toList());
            List<Option> clean = options.stream().map(o -> new Option(
                o.id(), truncate(o.title(), 24), o.description() == null ? null : truncate(o.description(), 72)
            )).toList();
            StringBuilder numbered = new StringBuilder(body);
            for (int i = 0; i < clean.size(); i++) {
                numbered.append("\n").append(i + 1).append(". ").append(clean.get(i).title());
            }
            out.add(OutgoingMessage.list(numbered.toString(), buttonText, clean));
        }
    }

    // ------------------------------------------------------------------ helpers

    /** Convierte la respuesta del cliente en el id de una opción (botón, fila o número). */
    static String resolveChoice(String selectionId, String text, Draft draft) {
        if (selectionId != null && !selectionId.isBlank()) {
            return selectionId;
        }
        String t = text == null ? "" : text.trim();
        if (t.matches("\\d{1,2}")) {
            int n = Integer.parseInt(t);
            if (n >= 1 && n <= draft.getOptions().size()) {
                return draft.getOptions().get(n - 1);
            }
        }
        String lower = normalize(t);
        if (Set.of("si", "sí", "confirmar", "confirmo", "ok", "dale").contains(lower)) {
            return "ok";
        }
        if (Set.of("no", "cancelar").contains(lower) && draft.getOptions().contains("no")) {
            return "no";
        }
        return null;
    }

    static boolean hasDeposit(ServiceItem service) {
        return service.depositAmount() != null && service.depositAmount().signum() > 0;
    }

    /** Mensaje con el valor del abono y cómo pagarlo. */
    static String depositMessage(BigDecimal amount, ContextResponse context, LocalDateTime dueAt, LocalDate today) {
        String instructions = context.depositInstructions();
        String how = instructions != null && !instructions.isBlank()
            ? "Puedes pagarlo así:\n" + instructions.trim()
            : "Escríbenos al " + context.companyPhone() + " para coordinar el pago.";
        String deadline = dueAt == null ? "" : "\n⏳ Si no recibimos el abono antes de "
            + (dueAt.toLocalDate().equals(today) ? "hoy" : dueAt.toLocalDate().equals(today.plusDays(1))
                ? "mañana" : "el " + DAY_LONG.format(dueAt.toLocalDate()))
            + " a las " + hour(dueAt.toLocalTime()) + ", la cita se cancela automáticamente.";
        return "💳 Este servicio requiere un abono de " + money(amount) + " para reservar tu cita. "
            + how
            + "\nCuando lo pagues, envíanos el comprobante por este chat."
            + deadline;
    }

    /** "5", "4 estrellas", "⭐⭐⭐": la calificación de 1 a 5, o null si no lo es. */
    static Integer ratingFrom(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        long stars = t.codePoints().filter(cp -> cp == 0x2B50 || cp == 0x1F31F).count();
        if (stars >= 1 && stars <= 5 && t.replaceAll("[\\s\\u2B50\\uFE0F\\x{1F31F}]", "").isEmpty()) {
            return (int) stars;
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^([1-5])(\\s*(/\\s*5|estrellas?|de 5))?[.!]?$")
            .matcher(normalize(t));
        return m.matches() ? Integer.parseInt(m.group(1)) : null;
    }

    /** "mañana a las 8:00 a. m.", "hoy a las 2:00 p. m.", "el lunes 14 de diciembre a las…". */
    static String whenOpen(LocalDateTime open, LocalDate today) {
        String day = open.toLocalDate().equals(today) ? "hoy"
            : open.toLocalDate().equals(today.plusDays(1)) ? "mañana"
            : "el " + DAY_LONG.format(open.toLocalDate());
        return day + " a las " + hour(open.toLocalTime());
    }

    static String afterHoursText(LocalDateTime open, LocalDate today) {
        return "🌙 En este momento estamos fuera del horario de atención. Volvemos "
            + endSentence(whenOpen(open, today)) + " Igual puedes agendar, cambiar o cancelar tu cita aquí mismo.";
    }

    /** Agrega el punto final si la frase no termina ya en punto ("8:00 a. m."). */
    static String endSentence(String s) {
        return s.endsWith(".") ? s : s + ".";
    }

    /**
     * Se le pide al cliente calificar su cita: la próxima respuesta con un número del 1 al 5
     * queda guardada. No interrumpe si el cliente está en medio de otra conversación con el bot.
     * Devuelve true si quedó esperando la calificación.
     */
    public boolean expectRating(Long companyId, String rawPhone, Long appointmentId) {
        String phone = PhoneNumbers.toWhatsapp(rawPhone, properties.getDefaultCountryCode());
        if (phone == null) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now(properties.zoneId());
        WhatsappSession session = sessionRepository.findByCompanyIdAndPhone(companyId, phone)
            .orElseGet(() -> newSession(companyId, phone));
        boolean busy = session.getUpdatedAt() != null
            && (Step.HUMAN.name().equals(session.getState())
                && session.getUpdatedAt().isAfter(now.minusHours(HANDOFF_HOURS))
                || !Step.MENU.name().equals(session.getState())
                && !Step.RATING.name().equals(session.getState())
                && session.getUpdatedAt().isAfter(now.minusMinutes(SESSION_MINUTES)));
        if (busy) {
            return false;
        }
        Draft draft = new Draft();
        draft.setAppointmentId(appointmentId);
        session.setState(Step.RATING.name());
        session.setData(writeDraft(draft));
        session.setUpdatedAt(now);
        sessionRepository.save(session);
        return true;
    }

    /** "quiero hablar con un asesor", "Persona", "agente por favor"... */
    static boolean asksForHuman(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        for (String word : text.toLowerCase(ES).split("[^\\p{L}]+")) {
            if (HUMAN_WORDS.contains(word)) {
                return true;
            }
        }
        String n = normalize(text);
        return n.contains("hablar con alguien") || n.contains("hablar con una persona");
    }

    /** Dirección, horario, contacto y servicios con precio. */
    static String infoText(ContextResponse ctx) {
        StringBuilder sb = new StringBuilder("*").append(ctx.companyName()).append("*");
        if (ctx.address() != null && !ctx.address().isBlank()) {
            sb.append("\n📍 ").append(ctx.address().trim());
        }
        if (ctx.businessHours() != null && !ctx.businessHours().isBlank()) {
            sb.append("\n🕒 ").append(ctx.businessHours().trim());
        }
        String phone = ctx.contactWhatsapp() != null && !ctx.contactWhatsapp().isBlank()
            ? ctx.contactWhatsapp() : ctx.companyPhone();
        if (phone != null && !phone.isBlank()) {
            sb.append("\n📞 ").append(phone.trim());
        }
        if (ctx.services() != null && !ctx.services().isEmpty()) {
            sb.append("\n\n*Servicios*");
            ctx.services().stream().limit(15).forEach(s -> sb.append("\n• ").append(s.name())
                .append(" · ").append(money(s.price()))
                .append(s.durationMinutes() == null ? "" : " · " + s.durationMinutes() + " min"));
        }
        return sb.toString();
    }

    /**
     * Alguien del negocio le escribió al cliente desde el celular: el bot se calla en ese chat
     * para no interrumpir la conversación.
     */
    public void pauseForAgent(Long companyId, String rawPhone) {
        String phone = PhoneNumbers.toWhatsapp(rawPhone, properties.getDefaultCountryCode());
        if (phone == null) {
            return;
        }
        WhatsappSession session = sessionRepository.findByCompanyIdAndPhone(companyId, phone)
            .orElseGet(() -> newSession(companyId, phone));
        session.setState(Step.HUMAN.name());
        session.setData(null);
        session.setUpdatedAt(LocalDateTime.now(properties.zoneId()));
        sessionRepository.save(session);
    }

    /** Agenda del profesional: una línea por cita, agrupada por día si abarca varios. */
    static String agendaText(List<AgendaItem> items, boolean singleDay, String label) {
        StringBuilder sb = new StringBuilder("📋 Tus citas de ").append(label);
        if (singleDay) {
            sb.append(" (").append(DAY_LONG.format(items.get(0).date())).append(")");
        }
        sb.append(": ").append(items.size()).append(items.size() == 1 ? " cita" : " citas");
        LocalDate day = null;
        for (AgendaItem a : items) {
            if (!singleDay && !a.date().equals(day)) {
                day = a.date();
                sb.append("\n\n*").append(capitalize(DAY_LONG.format(day))).append("*");
            } else if (singleDay && day == null) {
                day = a.date();
                sb.append("\n");
            }
            sb.append("\n• ").append(hour(a.startTime()));
            if (a.endTime() != null) {
                sb.append(" a ").append(hour(a.endTime()));
            }
            sb.append(" · ").append(a.clientName());
            if (a.clientPhone() != null && !a.clientPhone().isBlank()) {
                sb.append(" (").append(a.clientPhone().trim()).append(")");
            }
            if (a.services() != null && !a.services().isEmpty()) {
                sb.append("\n   ✂️ ").append(String.join(", ", a.services()));
            }
        }
        return sb.toString();
    }

    /** Si hay varios profesionales libres a la misma hora, muestra la hora una sola vez. */
    static List<Slot> distinctTimes(List<Slot> slots) {
        Map<LocalTime, Slot> byTime = new LinkedHashMap<>();
        for (Slot slot : slots) {
            byTime.putIfAbsent(slot.startTime(), slot);
        }
        return new ArrayList<>(byTime.values());
    }

    private static Long idFrom(String choice, String prefix) {
        if (choice == null || !choice.startsWith(prefix)) {
            return null;
        }
        try {
            return Long.valueOf(choice.substring(prefix.length()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void reset(Draft d) {
        d.setCatalogId(null);
        d.setEmployeeId(null);
        d.setDate(null);
        d.setStartTime(null);
        d.setSlotEmployeeId(null);
        d.setName(null);
        d.setSlotPage(0);
        d.setServicePage(0);
        d.setAppointmentId(null);
        d.setMoving(false);
        d.setMoveCatalogIds(new ArrayList<>());
        d.setMoveDuration(0);
        d.setOptions(new ArrayList<>());
    }

    static String normalize(String text) {
        return text == null ? "" : text.trim().toLowerCase(ES).replaceAll("[!¡.?¿,]", "");
    }

    static String hour(LocalTime time) {
        int h = time.getHour();
        int h12 = (h + 11) % 12 + 1;
        return h12 + ":" + String.format("%02d", time.getMinute()) + (h < 12 ? " a. m." : " p. m.");
    }

    private static String money(BigDecimal value) {
        NumberFormat format = NumberFormat.getCurrencyInstance(ES);
        format.setMaximumFractionDigits(0);
        return format.format(value);
    }

    private static String capitalize(String s) {
        return s == null || s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String firstWord(String s) {
        String trimmed = s.trim();
        int space = trimmed.indexOf(' ');
        return space > 0 ? trimmed.substring(0, space) : trimmed;
    }

    static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private WhatsappSession newSession(Long companyId, String phone) {
        WhatsappSession session = new WhatsappSession();
        session.setCompanyId(companyId);
        session.setPhone(phone);
        session.setState(Step.MENU.name());
        return session;
    }

    private Draft readDraft(String json) {
        if (json == null || json.isBlank()) {
            return new Draft();
        }
        try {
            return objectMapper.readValue(json, Draft.class);
        } catch (JsonProcessingException e) {
            return new Draft();
        }
    }

    private String writeDraft(Draft draft) {
        try {
            return objectMapper.writeValueAsString(draft);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo guardar la sesión del bot", e);
        }
    }
}
