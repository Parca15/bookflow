package com.bookflow.automation.whatsapp;

import com.bookflow.automation.whatsapp.WhatsappInboundService.InboundMessage;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.Iterator;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/** Lee los eventos del webhook global de Evolution API v2. */
final class EvolutionWebhookParser {

    /** Mensajes más viejos que esto (p. ej. la sincronización al vincular) no se responden. */
    static final long MAX_AGE_SECONDS = 300;

    private EvolutionWebhookParser() {
    }

    /** "messages.upsert", "MESSAGES_UPSERT" y "messages-upsert" quedan igual. */
    static String eventName(JsonNode body) {
        return body.path("event").asText("").toLowerCase(Locale.ROOT).replace('_', '.').replace('-', '.');
    }

    static Optional<InboundMessage> message(JsonNode body, Instant now) {
        String instance = body.path("instance").asText(null);
        JsonNode data = body.path("data");
        // Algunas versiones mandan un arreglo de mensajes.
        if (data.isArray()) {
            data = data.isEmpty() ? data.path(0) : data.get(0);
        }
        JsonNode key = data.path("key");
        if (instance == null || key.path("fromMe").asBoolean(false)) {
            return Optional.empty();
        }

        String phone = phoneFrom(key, data);
        if (phone == null) {
            return Optional.empty();
        }

        long ts = data.path("messageTimestamp").asLong(0);
        if (ts > 0 && now.getEpochSecond() - ts > MAX_AGE_SECONDS) {
            return Optional.empty();
        }

        JsonNode content = data.path("message");
        String text = textOf(content);
        if (text == null || text.isBlank()) {
            // Audio, sticker, foto sin texto, ubicación…: el bot igual contesta (con el menú
            // si la conversación empieza), así que cualquier primer mensaje recibe respuesta.
            if (!isUserContent(content)) {
                return Optional.empty();
            }
            text = "";
        }
        return Optional.of(new InboundMessage(
            instance,
            key.path("id").asText(null),
            phone,
            data.path("pushName").asText(null),
            text.length() > 4096 ? text.substring(0, 4096) : text
        ));
    }

    /**
     * Mensaje que el negocio le escribió a un cliente desde el celular o la app de escritorio.
     * Los que manda el bot (por la API) llegan con origen "web" y se ignoran.
     */
    static Optional<AgentMessage> agentMessage(JsonNode body) {
        String instance = body.path("instance").asText(null);
        JsonNode data = body.path("data");
        if (data.isArray()) {
            data = data.isEmpty() ? data.path(0) : data.get(0);
        }
        JsonNode key = data.path("key");
        if (instance == null || !key.path("fromMe").asBoolean(false)) {
            return Optional.empty();
        }
        String source = data.path("source").asText("").toLowerCase(Locale.ROOT);
        if (!Set.of("android", "ios", "desktop").contains(source)) {
            return Optional.empty();
        }
        String phone = phoneFrom(key, data);
        return phone == null ? Optional.empty() : Optional.of(new AgentMessage(instance, phone));
    }

    record AgentMessage(String instance, String phone) {
    }

    static Optional<WhatsappStatus> connectionState(JsonNode body) {
        String state = body.path("data").path("state").asText(null);
        return state == null ? Optional.empty() : Optional.of(EvolutionWhatsappProvider.mapState(state));
    }

    /**
     * Número del cliente. Ignora grupos y estados. Si WhatsApp manda un identificador
     * anónimo (@lid), usa el número real que Evolution agrega en remoteJidAlt / senderPn.
     */
    static String phoneFrom(JsonNode key, JsonNode data) {
        String jid = key.path("remoteJid").asText("");
        if (jid.endsWith("@g.us") || jid.endsWith("@broadcast") || jid.endsWith("@newsletter")) {
            return null;
        }
        if (jid.endsWith("@s.whatsapp.net")) {
            return digits(jid);
        }
        for (String candidate : new String[]{
            key.path("remoteJidAlt").asText(""),
            key.path("senderPn").asText(""),
            data.path("senderPn").asText(""),
        }) {
            if (candidate.endsWith("@s.whatsapp.net")) {
                return digits(candidate);
            }
        }
        return null;
    }

    static String textOf(JsonNode message) {
        if (message == null || message.isMissingNode()) {
            return null;
        }
        String[][] paths = {
            {"conversation"},
            {"extendedTextMessage", "text"},
            {"buttonsResponseMessage", "selectedDisplayText"},
            {"listResponseMessage", "title"},
            {"templateButtonReplyMessage", "selectedDisplayText"},
            {"imageMessage", "caption"},
            {"videoMessage", "caption"},
            {"documentMessage", "caption"},
            {"documentWithCaptionMessage", "message", "documentMessage", "caption"},
            {"ephemeralMessage", "message", "conversation"},
            {"ephemeralMessage", "message", "extendedTextMessage", "text"},
        };
        for (String[] path : paths) {
            JsonNode node = message;
            for (String p : path) {
                node = node.path(p);
            }
            if (node.isTextual() && !node.asText().isBlank()) {
                return node.asText().trim();
            }
        }
        return null;
    }

    /** Mensajes que no escribe el cliente: reacciones, borrados, ediciones, votos, llaves de cifrado. */
    private static final Set<String> NOT_USER_CONTENT = Set.of(
        "protocolMessage", "reactionMessage", "senderKeyDistributionMessage", "messageContextInfo",
        "pollUpdateMessage", "editedMessage", "keepInChatMessage", "pinInChatMessage", "encReactionMessage"
    );

    /** true si el mensaje trae algo que mandó el cliente (audio, sticker, imagen, contacto, etc.). */
    static boolean isUserContent(JsonNode message) {
        if (message == null || !message.isObject()) {
            return false;
        }
        Iterator<String> names = message.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            if (name.endsWith("Message") && !NOT_USER_CONTENT.contains(name)) {
                return true;
            }
        }
        return false;
    }

    private static String digits(String jid) {
        String d = jid.split("@")[0].split(":")[0].replaceAll("\\D", "");
        return d.isEmpty() ? null : d;
    }
}
