package com.bookflow.automation.whatsapp;

import com.bookflow.automation.dto.AppointmentEventPayload;
import com.bookflow.automation.dto.ChatDtos.ChatReply;
import com.bookflow.automation.dto.ChatDtos.Option;
import com.bookflow.automation.dto.ChatDtos.OutgoingMessage;
import com.bookflow.automation.entity.CompanyIntegration;
import com.bookflow.automation.event.AppointmentEventType;
import com.bookflow.automation.whatsapp.WhatsappInboundService.InboundMessage;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class WhatsappUnitTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final Instant now = Instant.ofEpochSecond(1_800_000_000L);

    private JsonNode json(String s) throws Exception {
        return mapper.readTree(s);
    }

    // ------------------------------------------------------------------ webhook

    @Test
    void parsesTextMessageFromEvolution() throws Exception {
        JsonNode body = json("""
            {"event":"messages.upsert","instance":"bookflow-7","data":{
              "key":{"remoteJid":"573001112233@s.whatsapp.net","fromMe":false,"id":"ABC"},
              "pushName":"Juan Pérez","messageTimestamp":1800000000,
              "message":{"conversation":" 2 "}}}
            """);

        Optional<InboundMessage> msg = EvolutionWebhookParser.message(body, now);

        assertThat(msg).isPresent();
        assertThat(msg.get().instance()).isEqualTo("bookflow-7");
        assertThat(msg.get().phone()).isEqualTo("573001112233");
        assertThat(msg.get().name()).isEqualTo("Juan Pérez");
        assertThat(msg.get().text()).isEqualTo("2");
        assertThat(msg.get().messageId()).isEqualTo("ABC");
    }

    @Test
    void acceptsUppercaseEventNames() throws Exception {
        assertThat(EvolutionWebhookParser.eventName(json("{\"event\":\"MESSAGES_UPSERT\"}")))
            .isEqualTo("messages.upsert");
        assertThat(EvolutionWebhookParser.eventName(json("{\"event\":\"connection.update\"}")))
            .isEqualTo("connection.update");
    }

    @Test
    void ignoresOwnGroupAndOldMessages() throws Exception {
        String own = """
            {"instance":"i","data":{"key":{"remoteJid":"573001112233@s.whatsapp.net","fromMe":true},
             "message":{"conversation":"hola"}}}""";
        String group = """
            {"instance":"i","data":{"key":{"remoteJid":"1203630@g.us","fromMe":false},
             "message":{"conversation":"hola"}}}""";
        String old = """
            {"instance":"i","data":{"key":{"remoteJid":"573001112233@s.whatsapp.net","fromMe":false},
             "messageTimestamp":1799999000,"message":{"conversation":"hola"}}}""";

        assertThat(EvolutionWebhookParser.message(json(own), now)).isEmpty();
        assertThat(EvolutionWebhookParser.message(json(group), now)).isEmpty();
        assertThat(EvolutionWebhookParser.message(json(old), now)).isEmpty();
    }

    @Test
    void usesRealNumberWhenWhatsappSendsLid() throws Exception {
        JsonNode body = json("""
            {"instance":"i","data":{"key":{"remoteJid":"12345678901234@lid",
              "remoteJidAlt":"573005556677@s.whatsapp.net","fromMe":false},
             "message":{"extendedTextMessage":{"text":"menu"}}}}""");

        assertThat(EvolutionWebhookParser.message(body, now))
            .map(InboundMessage::phone).contains("573005556677");
    }

    @Test
    void anyFirstMessageReachesTheBotEvenWithoutText() throws Exception {
        String audio = """
            {"instance":"i","data":{"key":{"remoteJid":"573001112233@s.whatsapp.net","fromMe":false},
             "message":{"audioMessage":{"seconds":4},"messageContextInfo":{}}}}""";
        String sticker = """
            {"instance":"i","data":{"key":{"remoteJid":"573001112233@s.whatsapp.net","fromMe":false},
             "message":{"stickerMessage":{}}}}""";
        String video = """
            {"instance":"i","data":{"key":{"remoteJid":"573001112233@s.whatsapp.net","fromMe":false},
             "message":{"videoMessage":{"caption":"precio?"}}}}""";

        assertThat(EvolutionWebhookParser.message(json(audio), now)).map(InboundMessage::text).contains("");
        assertThat(EvolutionWebhookParser.message(json(sticker), now)).map(InboundMessage::text).contains("");
        assertThat(EvolutionWebhookParser.message(json(video), now)).map(InboundMessage::text).contains("precio?");
    }

    @Test
    void reactionsDeletesAndEditsAreNotAnswered() throws Exception {
        String reaction = """
            {"instance":"i","data":{"key":{"remoteJid":"573001112233@s.whatsapp.net","fromMe":false},
             "message":{"reactionMessage":{"text":"👍"}}}}""";
        String deleted = """
            {"instance":"i","data":{"key":{"remoteJid":"573001112233@s.whatsapp.net","fromMe":false},
             "message":{"protocolMessage":{"type":0},"messageContextInfo":{}}}}""";

        assertThat(EvolutionWebhookParser.message(json(reaction), now)).isEmpty();
        assertThat(EvolutionWebhookParser.message(json(deleted), now)).isEmpty();
    }

    @Test
    void messagesTheBusinessTypesFromThePhoneAreRecognized() throws Exception {
        String phone = """
            {"event":"messages.upsert","instance":"bookflow-1","data":{"key":{"remoteJid":"573001112233@s.whatsapp.net",
            "fromMe":true,"id":"3A1"},"source":"android","message":{"conversation":"Hola, te ayudo"}}}""";
        String bot = phone.replace("android", "web");

        assertThat(EvolutionWebhookParser.agentMessage(json(phone)))
            .contains(new EvolutionWebhookParser.AgentMessage("bookflow-1", "573001112233"));
        assertThat(EvolutionWebhookParser.agentMessage(json(bot))).isEmpty();
        // No es un mensaje del cliente: el bot no lo procesa.
        assertThat(EvolutionWebhookParser.message(json(phone), now)).isEmpty();
    }

    @Test
    void handoffNoticeHasContactLink() {
        assertThat(WhatsappMessages.handoffRequested("Laura", "573001112233"))
            .contains("Laura").contains("+573001112233").contains("https://wa.me/573001112233");
    }

    @Test
    void lidWithoutRealNumberIsIgnored() throws Exception {
        JsonNode body = json("""
            {"instance":"i","data":{"key":{"remoteJid":"12345678901234@lid","fromMe":false},
             "message":{"conversation":"hola"}}}""");

        assertThat(EvolutionWebhookParser.message(body, now)).isEmpty();
    }

    @Test
    void mapsConnectionState() throws Exception {
        assertThat(EvolutionWebhookParser.connectionState(json("{\"data\":{\"state\":\"open\"}}")))
            .contains(WhatsappStatus.CONNECTED);
        assertThat(EvolutionWebhookParser.connectionState(json("{\"data\":{\"state\":\"close\"}}")))
            .contains(WhatsappStatus.DISCONNECTED);
        assertThat(EvolutionWebhookParser.connectionState(json("{\"data\":{\"state\":\"connecting\"}}")))
            .contains(WhatsappStatus.CONNECTING);
    }

    @Test
    void parsesQrAndAddsDataUrlPrefix() throws Exception {
        WhatsappConnection c = EvolutionWhatsappProvider.parseQr(json(
            "{\"base64\":\"iVBORw0KGgo\",\"pairingCode\":\"WZYEH1YY\",\"code\":\"2@x\"}"));

        assertThat(c.state()).isEqualTo(WhatsappStatus.CONNECTING);
        assertThat(c.qrBase64()).isEqualTo("data:image/png;base64,iVBORw0KGgo");
        assertThat(c.pairingCode()).isEqualTo("WZYEH1YY");
    }

    // ------------------------------------------------------------------ bot como texto

    @Test
    void rendersButtonsAsNumberedText() {
        ChatReply reply = new ChatReply(List.of(
            OutgoingMessage.text("Hola"),
            OutgoingMessage.buttons("¿Qué quieres hacer?", List.of(
                new Option("m:book", "Agendar cita"),
                new Option("m:list", "Mis citas")
            ))
        ));

        List<String> out = WhatsappInboundService.render(reply);

        assertThat(out).hasSize(2);
        assertThat(out.get(0)).isEqualTo("Hola");
        assertThat(out.get(1)).contains("1. Agendar cita").contains("2. Mis citas")
            .contains("Responde con el número");
    }

    // ------------------------------------------------------------------ avisos

    private AppointmentEventPayload payload(String source, String employeePhone) {
        return new AppointmentEventPayload(
            "appointment.reminder", "e1", OffsetDateTime.now(),
            new AppointmentEventPayload.Company(1L, "Barbería Sol", "3000000000", null, "Calle 1 #2-3"),
            new AppointmentEventPayload.Appointment(
                10L, LocalDate.of(2026, 12, 10), LocalTime.of(15, 0), LocalTime.of(15, 30),
                "SCHEDULED", source, null,
                new AppointmentEventPayload.Person(5L, "Laura Gómez", "3001112233", "573001112233"),
                new AppointmentEventPayload.Person(6L, "Carlos Ruiz", "3009998877", employeePhone),
                List.of(new AppointmentEventPayload.Service("Corte", BigDecimal.TEN, 30)),
                BigDecimal.TEN
            )
        );
    }

    private CompanyIntegration integration() {
        CompanyIntegration ci = new CompanyIntegration();
        ci.setWhatsappEnabled(true);
        ci.setWhatsappProvider(WhatsappProviderType.EVOLUTION);
        ci.setWhatsappInstance("bookflow-1");
        return ci;
    }

    /** Proveedor falso que guarda lo enviado. */
    static class FakeProvider implements WhatsappProvider {
        final List<String[]> sent = new ArrayList<>();

        public WhatsappProviderType type() { return WhatsappProviderType.EVOLUTION; }
        public boolean configured() { return true; }
        public String instanceName(Long companyId) { return "bookflow-" + companyId; }
        public WhatsappConnection connect(String instance) { return WhatsappConnection.of(WhatsappStatus.CONNECTING); }
        public WhatsappConnection status(String instance) { return WhatsappConnection.of(WhatsappStatus.CONNECTED); }
        public void disconnect(String instance) { }
        public void sendText(String instance, String number, String text) {
            sent.add(new String[]{instance, number, text});
        }
    }

    private WhatsappNotifier notifier(FakeProvider provider) {
        return notifier(provider, new SelfServiceCancellations());
    }

    private WhatsappNotifier notifier(FakeProvider provider, SelfServiceCancellations cancellations) {
        return new WhatsappNotifier(new WhatsappProviders(List.of(provider), new WhatsappProperties()), cancellations);
    }

    @Test
    void reminderGoesToClientAndEmployee() {
        FakeProvider provider = new FakeProvider();

        int sent = notifier(provider).sendReminder(integration(), payload("APP", "573009998877"),
            LocalDate.of(2026, 12, 9));

        assertThat(sent).isEqualTo(2);
        assertThat(provider.sent.get(0)[1]).isEqualTo("573001112233");
        assertThat(provider.sent.get(0)[2]).contains("Laura").contains("mañana").contains("Carlos Ruiz")
            .contains("Calle 1 #2-3");
        assertThat(provider.sent.get(1)[1]).isEqualTo("573009998877");
        assertThat(provider.sent.get(1)[2]).contains("Carlos").contains("Laura Gómez").contains("Corte");
    }

    @Test
    void reminderRespectsCompanyPreferences() {
        FakeProvider provider = new FakeProvider();
        CompanyIntegration ci = integration();
        ci.setRemindEmployee(false);

        int sent = notifier(provider).sendReminder(ci, payload("APP", "573009998877"), LocalDate.of(2026, 12, 9));

        assertThat(sent).isEqualTo(1);
        assertThat(provider.sent).extracting(s -> s[1]).containsExactly("573001112233");
    }

    @Test
    void employeeWithoutPhoneOnlyClientIsReminded() {
        FakeProvider provider = new FakeProvider();

        int sent = notifier(provider).sendReminder(integration(), payload("APP", null), LocalDate.of(2026, 12, 9));

        assertThat(sent).isEqualTo(1);
    }

    @Test
    void nothingIsSentWhenWhatsappIsOff() {
        FakeProvider provider = new FakeProvider();
        CompanyIntegration ci = integration();
        ci.setWhatsappEnabled(false);

        assertThat(notifier(provider).sendReminder(ci, payload("APP", "573009998877"), LocalDate.now())).isZero();
        assertThat(notifier(provider).notifyEvent(ci, AppointmentEventType.CANCELLED, payload("APP", null))).isFalse();
        assertThat(provider.sent).isEmpty();
    }

    @Test
    void bookingMadeByTheBotIsNotConfirmedTwice() {
        FakeProvider provider = new FakeProvider();
        WhatsappNotifier notifier = notifier(provider);

        assertThat(notifier.notifyEvent(integration(), AppointmentEventType.CREATED, payload("WHATSAPP", null))).isFalse();
        assertThat(notifier.notifyEvent(integration(), AppointmentEventType.CREATED, payload("APP", null))).isTrue();
        assertThat(provider.sent.get(0)[2]).contains("quedó agendada");
    }

    @Test
    void cancellationMadeFromTheBotIsNotAnnouncedTwice() {
        FakeProvider provider = new FakeProvider();
        SelfServiceCancellations cancellations = new SelfServiceCancellations();
        WhatsappNotifier notifier = notifier(provider, cancellations);

        cancellations.mark(10L);
        assertThat(notifier.notifyEvent(integration(), AppointmentEventType.CANCELLED, payload("APP", null))).isFalse();
        // Si la cancela el negocio desde la app, el cliente sí recibe el aviso.
        assertThat(notifier.notifyEvent(integration(), AppointmentEventType.CANCELLED, payload("APP", null))).isTrue();
        assertThat(provider.sent).hasSize(1);
    }

    @Test
    void employeeHearsAboutNewChangedAndCancelledAppointments() {
        FakeProvider provider = new FakeProvider();
        WhatsappNotifier notifier = notifier(provider);

        // Aunque la agende el cliente por el bot, el profesional sí se entera.
        notifier.notifyEvent(integration(), AppointmentEventType.CREATED, payload("WHATSAPP", "573009998877"));
        notifier.notifyEvent(integration(), AppointmentEventType.RESCHEDULED, payload("APP", "573009998877"));
        notifier.notifyEvent(integration(), AppointmentEventType.CANCELLED, payload("APP", "573009998877"));

        List<String> toEmployee = provider.sent.stream().filter(s -> s[1].equals("573009998877"))
            .map(s -> s[2]).toList();
        assertThat(toEmployee).hasSize(3);
        assertThat(toEmployee.get(0)).contains("Carlos, tienes una cita nueva").contains("Laura Gómez (3001112233)")
            .contains("Corte").contains("3:00");
        assertThat(toEmployee.get(1)).contains("cambió");
        assertThat(toEmployee.get(2)).contains("se canceló").contains("Laura Gómez");
    }

    @Test
    void employeeIsNotRemindedRightAfterHearingAboutTheAppointment() {
        FakeProvider provider = new FakeProvider();
        WhatsappNotifier notifier = notifier(provider);

        notifier.notifyEvent(integration(), AppointmentEventType.CREATED, payload("WHATSAPP", "573009998877"));
        int sent = notifier.sendReminder(integration(), payload("APP", "573009998877"), LocalDate.of(2026, 12, 10));

        // Solo el recordatorio del cliente: el profesional acaba de recibir "tienes una cita nueva".
        assertThat(sent).isEqualTo(1);
        assertThat(provider.sent).extracting(s -> s[1]).containsExactly("573009998877", "573001112233");
    }

    @Test
    void employeeNoticesCanBeTurnedOff() {
        FakeProvider provider = new FakeProvider();
        CompanyIntegration ci = integration();
        ci.setNotifyEmployee(false);

        notifier(provider).notifyEvent(ci, AppointmentEventType.CREATED, payload("APP", "573009998877"));

        assertThat(provider.sent).extracting(s -> s[1]).containsExactly("573001112233");
    }

    @Test
    void reassignedAppointmentTellsBothProfessionals() {
        FakeProvider provider = new FakeProvider();
        AppointmentEventPayload.Person before =
            new AppointmentEventPayload.Person(7L, "Ana Pérez", "3005554433", "573005554433");

        notifier(provider).notifyEvent(integration(), AppointmentEventType.RESCHEDULED,
            payload("APP", "573009998877"), before);

        assertThat(provider.sent).extracting(s -> s[1])
            .containsExactly("573001112233", "573005554433", "573009998877");
        assertThat(provider.sent.get(1)[2]).contains("Ana").contains("pasó a Carlos Ruiz");
        assertThat(provider.sent.get(2)[2]).contains("tienes una cita nueva");
    }

    @Test
    void rescheduleMadeFromTheBotIsNotAnnouncedTwiceToTheClient() {
        FakeProvider provider = new FakeProvider();
        SelfServiceCancellations changes = new SelfServiceCancellations();
        WhatsappNotifier notifier = notifier(provider, changes);

        changes.mark(10L);
        notifier.notifyEvent(integration(), AppointmentEventType.RESCHEDULED, payload("APP", "573009998877"));

        // Solo el profesional se entera: el cliente ya lo confirmó en el chat.
        assertThat(provider.sent).extracting(s -> s[1]).containsExactly("573009998877");
    }

    @Test
    void ratingRequestNamesTheProfessional() {
        assertThat(WhatsappMessages.ratingRequest(payload("APP", null)))
            .contains("Barbería Sol").contains("Laura").contains("con Carlos").contains("*1*").contains("*5*");
    }

    @Test
    void relativeDayWording() {
        LocalDate today = LocalDate.of(2026, 12, 9);
        assertThat(WhatsappMessages.relativeDay(today, today)).isEqualTo("hoy");
        assertThat(WhatsappMessages.relativeDay(today.plusDays(1), today)).isEqualTo("mañana");
        assertThat(WhatsappMessages.relativeDay(today.plusDays(2), today)).startsWith("el viernes");
    }
}
