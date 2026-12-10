package com.bookflow.automation.service;

import com.bookflow.automation.config.AutomationProperties;
import com.bookflow.automation.entity.WhatsappSession;
import com.bookflow.automation.repository.WhatsappSessionRepository;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.settings.service.CurrentCompanyResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;

/** Chats de WhatsApp que está atendiendo una persona (el bot está en pausa). */
@Service
@RequiredArgsConstructor
@Transactional
public class WhatsappHandoffService {

    private final WhatsappSessionRepository sessionRepository;
    private final CurrentCompanyResolver companyResolver;
    private final AutomationProperties properties;

    public record HandoffItem(
        Long id,
        String phone,
        String name,
        /** true si lo pidió el cliente; false si alguien del negocio le escribió desde el celular. */
        boolean requestedByClient,
        OffsetDateTime requestedAt,
        OffsetDateTime lastActivityAt
    ) {
    }

    @Transactional(readOnly = true)
    public List<HandoffItem> list() {
        LocalDateTime after = LocalDateTime.now(properties.zoneId())
            .minusHours(WhatsappMenuBotService.HANDOFF_HOURS);
        return sessionRepository
            .findAllByCompanyIdAndStateAndUpdatedAtAfterOrderByHandoffAtAsc(
                companyResolver.currentCompanyId(), WhatsappMenuBotService.Step.HUMAN.name(), after)
            .stream()
            .map(s -> new HandoffItem(s.getId(), s.getPhone(), s.getContactName(),
                s.getHandoffAt() != null, withZone(s.getHandoffAt()), withZone(s.getUpdatedAt())))
            .toList();
    }

    /** Con zona horaria, para que el navegador calcule bien "hace 5 minutos". */
    private OffsetDateTime withZone(LocalDateTime time) {
        return time == null ? null : time.atZone(properties.zoneId()).toOffsetDateTime();
    }

    /** El bot vuelve a atender ese chat desde el próximo mensaje del cliente. */
    public void release(Long id) {
        WhatsappSession session = sessionRepository.findByIdAndCompanyId(id, companyResolver.currentCompanyId())
            .orElseThrow(() -> new ResourceNotFoundException("No se encontró el chat."));
        session.setState(WhatsappMenuBotService.Step.MENU.name());
        session.setHandoffAt(null);
        session.setData(null);
        // Vencida a propósito: el próximo mensaje del cliente recibe el saludo y el menú.
        session.setUpdatedAt(LocalDateTime.now(properties.zoneId())
            .minusMinutes(WhatsappMenuBotService.SESSION_MINUTES + 1L));
        sessionRepository.save(session);
    }
}
