package com.bookflow.automation.whatsapp;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Webhook global de Evolution API: {@code POST /api/v1/webhooks/whatsapp/{token}}.
 * Es público (lo llama el servidor de Evolution), por eso exige el token secreto en la URL.
 * Responde 200 de inmediato y procesa en segundo plano.
 */
@RestController
@RequestMapping(WebhookSecurityConfig.BASE)
@RequiredArgsConstructor
public class EvolutionWebhookController {

    private static final int SEEN_CAPACITY = 2000;

    private final WhatsappProperties properties;
    private final WhatsappInboundService inbound;

    /** Evolution reintenta si tardamos: se ignoran ids de mensaje ya vistos. */
    private final Set<String> seen = Collections.newSetFromMap(Collections.synchronizedMap(
        new LinkedHashMap<>(256, 0.75f, false) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                return size() > SEEN_CAPACITY;
            }
        }
    ));

    @PostMapping({"/{token}", "/{token}/{event}"})
    public ResponseEntity<Void> receive(@PathVariable String token, @RequestBody(required = false) JsonNode body) {
        if (!validToken(token)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        if (body == null) {
            return ResponseEntity.ok().build();
        }

        String event = EvolutionWebhookParser.eventName(body);
        if (event.equals("messages.upsert")) {
            EvolutionWebhookParser.message(body, Instant.now()).ifPresentOrElse(message -> {
                if (message.messageId() == null || seen.add(message.instance() + ":" + message.messageId())) {
                    inbound.onMessage(message);
                }
            }, () -> EvolutionWebhookParser.agentMessage(body)
                .ifPresent(agent -> inbound.onAgentMessage(agent.instance(), agent.phone())));
        } else if (event.equals("connection.update")) {
            String instance = body.path("instance").asText(null);
            if (instance != null) {
                EvolutionWebhookParser.connectionState(body)
                    .ifPresent(state -> inbound.onConnectionUpdate(instance, state));
            }
        }
        return ResponseEntity.ok().build();
    }

    private boolean validToken(String token) {
        String expected = properties.getWebhookToken();
        if (expected == null || expected.isBlank() || token == null) {
            return false;
        }
        return MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.UTF_8),
            token.getBytes(StandardCharsets.UTF_8)
        );
    }
}
