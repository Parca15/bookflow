package com.bookflow.automation.whatsapp;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.Map;

/**
 * Evolution API v2 (https://doc.evolution-api.com). Una instancia por empresa,
 * autenticada con la API key global del servidor de Evolution.
 */
@Slf4j
@Component
public class EvolutionWhatsappProvider implements WhatsappProvider {

    private final WhatsappProperties properties;
    private final RestClient client;

    public EvolutionWhatsappProvider(WhatsappProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(20));
        String url = properties.getEvolution().getUrl();
        this.client = RestClient.builder()
            .requestFactory(factory)
            .baseUrl(url == null ? "" : url.replaceAll("/+$", ""))
            .defaultHeader("apikey", properties.getEvolution().getApiKey())
            .build();
    }

    @Override
    public WhatsappProviderType type() {
        return WhatsappProviderType.EVOLUTION;
    }

    @Override
    public boolean configured() {
        WhatsappProperties.Evolution evo = properties.getEvolution();
        return evo.getUrl() != null && !evo.getUrl().isBlank()
            && evo.getApiKey() != null && !evo.getApiKey().isBlank();
    }

    @Override
    public String instanceName(Long companyId) {
        return properties.getEvolution().getInstancePrefix() + "-" + companyId;
    }

    @Override
    public WhatsappConnection connect(String instance) {
        requireConfigured();
        try {
            JsonNode created = client.post()
                .uri("/instance/create")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                    "instanceName", instance,
                    "qrcode", true,
                    "integration", "WHATSAPP-BAILEYS"
                ))
                .retrieve()
                .body(JsonNode.class);
            WhatsappConnection fromCreate = parseQr(created == null ? null : created.path("qrcode"));
            if (fromCreate.qrBase64() != null || fromCreate.pairingCode() != null) {
                return fromCreate;
            }
        } catch (RestClientResponseException e) {
            // 403/400 = la instancia ya existe: se pide un QR nuevo abajo.
            if (!isAlreadyExists(e)) {
                throw failure("crear la sesión de WhatsApp", e);
            }
        } catch (RestClientException e) {
            throw failure("crear la sesión de WhatsApp", e);
        }

        try {
            JsonNode body = client.get()
                .uri("/instance/connect/{instance}", instance)
                .retrieve()
                .body(JsonNode.class);
            if (body != null && "open".equals(body.path("instance").path("state").asText())) {
                return status(instance);
            }
            return parseQr(body);
        } catch (RestClientException e) {
            throw failure("generar el código QR", e);
        }
    }

    @Override
    public WhatsappConnection status(String instance) {
        requireConfigured();
        try {
            JsonNode body = client.get()
                .uri("/instance/connectionState/{instance}", instance)
                .retrieve()
                .body(JsonNode.class);
            WhatsappStatus state = mapState(body == null ? null : body.path("instance").path("state").asText(null));
            String number = state == WhatsappStatus.CONNECTED ? fetchNumber(instance) : null;
            return new WhatsappConnection(state, null, null, number);
        } catch (HttpClientErrorException.NotFound e) {
            return WhatsappConnection.of(WhatsappStatus.DISCONNECTED);
        } catch (RestClientException e) {
            throw failure("consultar el estado de WhatsApp", e);
        }
    }

    @Override
    public void disconnect(String instance) {
        requireConfigured();
        try {
            client.delete().uri("/instance/logout/{instance}", instance).retrieve().toBodilessEntity();
        } catch (RestClientResponseException e) {
            // Si ya estaba desconectada Evolution responde 400/404: no es un error para el usuario.
            if (!e.getStatusCode().is4xxClientError()) {
                throw failure("cerrar la sesión de WhatsApp", e);
            }
        } catch (RestClientException e) {
            throw failure("cerrar la sesión de WhatsApp", e);
        }
    }

    @Override
    public void sendText(String instance, String number, String text) {
        requireConfigured();
        try {
            client.post()
                .uri("/message/sendText/{instance}", instance)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("number", number, "text", text))
                .retrieve()
                .toBodilessEntity();
        } catch (RestClientException e) {
            throw failure("enviar el mensaje de WhatsApp", e);
        }
    }

    // ------------------------------------------------------------------ helpers

    private String fetchNumber(String instance) {
        try {
            JsonNode body = client.get()
                .uri(b -> b.path("/instance/fetchInstances").queryParam("instanceName", instance).build())
                .retrieve()
                .body(JsonNode.class);
            JsonNode item = body != null && body.isArray() && !body.isEmpty() ? body.get(0) : body;
            if (item == null) {
                return null;
            }
            // v2 usa ownerJid; versiones anteriores lo anidaban en instance.owner.
            String jid = item.path("ownerJid").asText(item.path("instance").path("owner").asText(""));
            String digits = jid.split("@")[0].split(":")[0].replaceAll("\\D", "");
            return digits.isEmpty() ? null : digits;
        } catch (RestClientException e) {
            log.debug("No se pudo leer el número de la instancia {}: {}", instance, e.getMessage());
            return null;
        }
    }

    static WhatsappConnection parseQr(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return WhatsappConnection.of(WhatsappStatus.CONNECTING);
        }
        String base64 = node.path("base64").asText(null);
        if (base64 != null && !base64.isBlank() && !base64.startsWith("data:")) {
            base64 = "data:image/png;base64," + base64;
        }
        String pairing = node.path("pairingCode").asText(null);
        return new WhatsappConnection(
            WhatsappStatus.CONNECTING,
            base64 == null || base64.isBlank() ? null : base64,
            pairing == null || pairing.isBlank() || "null".equals(pairing) ? null : pairing,
            null
        );
    }

    static WhatsappStatus mapState(String state) {
        if (state == null) {
            return WhatsappStatus.DISCONNECTED;
        }
        return switch (state) {
            case "open" -> WhatsappStatus.CONNECTED;
            case "connecting" -> WhatsappStatus.CONNECTING;
            default -> WhatsappStatus.DISCONNECTED;
        };
    }

    private static boolean isAlreadyExists(RestClientResponseException e) {
        HttpStatusCode code = e.getStatusCode();
        String body = e.getResponseBodyAsString();
        return (code.isSameCodeAs(HttpStatus.FORBIDDEN) || code.isSameCodeAs(HttpStatus.BAD_REQUEST)
            || code.isSameCodeAs(HttpStatus.CONFLICT))
            && body != null && body.toLowerCase().contains("already");
    }

    private void requireConfigured() {
        if (!configured()) {
            throw new WhatsappProviderException(
                "El servidor de WhatsApp no está configurado (EVOLUTION_API_URL y EVOLUTION_API_KEY)."
            );
        }
    }

    private static WhatsappProviderException failure(String action, RestClientException e) {
        String detail = e instanceof RestClientResponseException r
            ? r.getStatusCode().value() + " " + abbreviate(r.getResponseBodyAsString())
            : e.getMessage();
        log.warn("Evolution API: no se pudo {}: {}", action, detail);
        return new WhatsappProviderException("No se pudo " + action + ". Revisa que el servidor de WhatsApp esté activo.", e);
    }

    private static String abbreviate(String s) {
        if (s == null) {
            return "";
        }
        return s.length() > 300 ? s.substring(0, 300) + "…" : s;
    }
}
