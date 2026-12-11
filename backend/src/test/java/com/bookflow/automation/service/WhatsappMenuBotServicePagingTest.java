package com.bookflow.automation.service;

import com.bookflow.automation.config.AutomationProperties;
import com.bookflow.automation.dto.ChatDtos.ChatReply;
import com.bookflow.automation.dto.ChatDtos.ChatRequest;
import com.bookflow.automation.dto.ChatDtos.Option;
import com.bookflow.automation.dto.ChatDtos.OutgoingMessage;
import com.bookflow.automation.dto.IntegrationDtos.ContextResponse;
import com.bookflow.automation.dto.IntegrationDtos.ServiceItem;
import com.bookflow.automation.entity.WhatsappSession;
import com.bookflow.automation.repository.WhatsappSessionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Con más de 10 servicios el bot pagina la lista: antes los demás no se podían agendar. */
class WhatsappMenuBotServicePagingTest {

    private final IntegrationApiService api = mock(IntegrationApiService.class);
    private final WhatsappSessionRepository sessions = mock(WhatsappSessionRepository.class);
    private final WhatsappSession session = new WhatsappSession();
    private WhatsappMenuBotService bot;

    @BeforeEach
    void setUp() {
        List<ServiceItem> services = IntStream.rangeClosed(1, 15)
            .mapToObj(i -> new ServiceItem((long) i, "Servicio " + i, BigDecimal.valueOf(1000), 30, null))
            .toList();
        when(api.context(anyLong())).thenReturn(new ContextResponse(1L, "Salón", "300", "America/Bogota",
            LocalDate.now(), LocalTime.NOON, services, List.of(), null, null, null, null));
        when(api.findEmployeeByPhone(anyLong(), anyString())).thenReturn(Optional.empty());
        when(api.closedUntil(anyLong())).thenReturn(Optional.empty());
        session.setCompanyId(1L);
        when(sessions.findByCompanyIdAndPhone(anyLong(), anyString())).thenReturn(Optional.of(session));
        when(sessions.save(any())).thenAnswer(inv -> inv.getArgument(0));
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        bot = new WhatsappMenuBotService(api, sessions, new AutomationProperties(), mapper,
            mock(ApplicationEventPublisher.class));
    }

    private List<Option> say(String selectionId) {
        ChatReply reply = bot.handle(1L, new ChatRequest("3001112233", "Ana", null, selectionId));
        List<OutgoingMessage> messages = reply.messages();
        List<Option> options = messages.get(messages.size() - 1).options();
        return options == null ? List.of() : new ArrayList<>(options);
    }

    @Test
    void servicesBeyondTheTenthCanBeReached() {
        bot.handle(1L, new ChatRequest("3001112233", "Ana", "hola", null));

        List<Option> first = say("m:book");
        assertThat(first).hasSize(10);
        assertThat(first.get(9).id()).isEqualTo("svc:more");
        assertThat(first.get(8).title()).isEqualTo("Servicio 9");

        List<Option> second = say("svc:more");
        assertThat(second).extracting(Option::title)
            .contains("Servicio 10", "Servicio 15")
            .doesNotContain("Servicio 1");
        assertThat(second.get(second.size() - 1).id()).isEqualTo("svc:more");

        List<Option> wrapped = say("svc:more");
        assertThat(wrapped.get(0).title()).isEqualTo("Servicio 1");
    }
}
