package com.bookflow.automation.whatsapp;

import com.bookflow.automation.dto.ChatDtos.ChatReply;
import com.bookflow.automation.dto.ChatDtos.ChatRequest;
import com.bookflow.automation.dto.ChatDtos.Option;
import com.bookflow.automation.dto.ChatDtos.OutgoingMessage;
import com.bookflow.automation.entity.CompanyIntegration;
import com.bookflow.automation.repository.CompanyIntegrationRepository;
import com.bookflow.automation.service.WhatsappMenuBotService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Procesa en segundo plano lo que llega del webhook de Evolution: mensajes del cliente
 * (van al bot por menús y la respuesta sale por el mismo número) y cambios de conexión.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WhatsappInboundService {

    private final CompanyIntegrationRepository integrationRepository;
    private final WhatsappMenuBotService menuBot;
    private final WhatsappNotifier notifier;
    private final TransactionTemplate transactionTemplate;

    @Async
    public void onMessage(InboundMessage message) {
        Optional<CompanyIntegration> found = integrationRepository.findByWhatsappInstance(message.instance())
            .filter(ci -> ci.isBotEnabled() && ci.getWhatsappProvider() != WhatsappProviderType.NONE);
        if (found.isEmpty()) {
            return;
        }
        CompanyIntegration integration = found.get();
        Long companyId = integration.getCompany().getId();

        ChatReply reply;
        try {
            reply = menuBot.handle(companyId, new ChatRequest(message.phone(), message.name(), message.text(), null));
        } catch (RuntimeException e) {
            log.warn("Bot WhatsApp: no se pudo responder (empresa {}): {}", companyId, e.getMessage());
            notifier.send(integration, message.phone(),
                "Uy, tuvimos un problema. Escribe *menu* para empezar de nuevo.");
            return;
        }

        for (String text : render(reply)) {
            if (!notifier.send(integration, message.phone(), text)) {
                break;
            }
        }
    }

    /** Alguien del negocio le escribió al cliente desde el celular: el bot se calla en ese chat. */
    @Async
    public void onAgentMessage(String instance, String phone) {
        integrationRepository.findByWhatsappInstance(instance)
            .filter(CompanyIntegration::isBotEnabled)
            .ifPresent(ci -> menuBot.pauseForAgent(ci.getCompany().getId(), phone));
    }

    @Async
    public void onConnectionUpdate(String instance, WhatsappStatus status) {
        transactionTemplate.executeWithoutResult(tx ->
            integrationRepository.findByWhatsappInstance(instance).ifPresent(ci -> {
                ci.setWhatsappStatus(status);
                if (status == WhatsappStatus.DISCONNECTED) {
                    ci.setWhatsappConnectedNumber(null);
                }
            })
        );
    }

    /**
     * Con la API no oficial los botones y listas interactivas no son confiables, así que
     * las opciones se mandan como texto numerado ("1. Agendar cita") y el cliente responde con el número.
     */
    static List<String> render(ChatReply reply) {
        List<String> out = new ArrayList<>();
        if (reply == null || reply.messages() == null) {
            return out;
        }
        for (OutgoingMessage m : reply.messages()) {
            String text = m.text() == null ? "" : m.text();
            switch (m.type()) {
                case "buttons" -> {
                    StringBuilder sb = new StringBuilder(text).append("\n");
                    List<Option> options = m.options() == null ? List.of() : m.options();
                    for (int i = 0; i < options.size(); i++) {
                        sb.append("\n").append(i + 1).append(". ").append(options.get(i).title());
                    }
                    sb.append("\n\n_Responde con el número de la opción._");
                    out.add(sb.toString());
                }
                // El texto de la lista ya viene numerado desde el bot.
                case "list" -> out.add(text + "\n\n_Responde con el número de la opción._");
                default -> out.add(text);
            }
        }
        return out;
    }

    /** Mensaje de texto ya normalizado. {@code phone} solo dígitos con indicativo. */
    public record InboundMessage(String instance, String messageId, String phone, String name, String text) {
    }
}
