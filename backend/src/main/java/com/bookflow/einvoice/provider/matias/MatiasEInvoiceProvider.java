package com.bookflow.einvoice.provider.matias;

import com.bookflow.einvoice.config.EInvoiceProperties;
import com.bookflow.einvoice.provider.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;

/**
 * MATIAS API en modalidad "casa de software": una sola cuenta de Bookflow emite en nombre de
 * cada negocio, que se identifica con su {@code client_uuid}. Cada negocio conserva su propio
 * NIT, certificado y resolución de numeración.
 */
@Slf4j
@Component
public class MatiasEInvoiceProvider implements ElectronicInvoiceProvider {

    private final EInvoiceProperties properties;
    private final RestClient client;
    private final ObjectMapper objectMapper;

    @Autowired
    public MatiasEInvoiceProvider(EInvoiceProperties properties, ObjectMapper objectMapper) {
        this(properties, objectMapper, defaultClient(properties));
    }

    MatiasEInvoiceProvider(EInvoiceProperties properties, ObjectMapper objectMapper, RestClient client) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.client = client;
    }

    private static RestClient defaultClient(EInvoiceProperties properties) {
        EInvoiceProperties.Matias matias = properties.getMatias();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(matias.getConnectTimeoutSeconds()));
        factory.setReadTimeout(Duration.ofSeconds(matias.getReadTimeoutSeconds()));
        String url = matias.getUrl();
        return RestClient.builder()
            .requestFactory(factory)
            .baseUrl(url == null ? "" : url.replaceAll("/+$", ""))
            .defaultHeader("Authorization", "Bearer " + matias.getToken())
            .defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE)
            .build();
    }

    @Override
    public EInvoiceProviderType type() {
        return EInvoiceProviderType.MATIAS;
    }

    @Override
    public boolean configured() {
        EInvoiceProperties.Matias matias = properties.getMatias();
        return matias.getUrl() != null && !matias.getUrl().isBlank()
            && matias.getToken() != null && !matias.getToken().isBlank();
    }

    @Override
    public boolean requiresAccountId() {
        return true;
    }

    @Override
    public boolean supports(EInvoiceDocumentKind kind) {
        return true;
    }

    @Override
    public ElectronicInvoiceResult issue(ElectronicDocument document) {
        if (!configured()) {
            throw new EInvoiceProviderException("MATIAS API no está configurado en el servidor.");
        }
        try {
            JsonNode body = client.post()
                .uri(uri -> uri.path("/invoice").queryParam("client_uuid", document.providerAccountId()).build())
                .contentType(MediaType.APPLICATION_JSON)
                .body(MatiasPayloadMapper.toPayload(document, properties))
                .retrieve()
                .body(JsonNode.class);
            return MatiasPayloadMapper.parseResponse(body);
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            if (status == 401 || status == 403) {
                throw new EInvoiceProviderException(
                    "MATIAS API rechazó el token de Bookflow. Revisa MATIAS_API_TOKEN.", e);
            }
            if (status == 422 || status == 400) {
                // Error de validación de datos: es un rechazo corregible, no una caída.
                return new ElectronicInvoiceResult(EInvoiceStatus.REJECTED, null, null, null,
                    MatiasPayloadMapper.errorMessage(readJson(e.getResponseBodyAsString())));
            }
            log.warn("MATIAS API respondió {} al emitir {}", status, document.fullNumber());
            throw new EInvoiceProviderException("El proveedor de facturación respondió con error " + status + ".", e);
        } catch (RestClientException e) {
            log.warn("No se pudo contactar a MATIAS API: {}", e.getMessage());
            throw new EInvoiceProviderException("No se pudo contactar al proveedor de facturación electrónica.", e);
        }
    }

    private JsonNode readJson(String raw) {
        try {
            return objectMapper.readTree(raw == null || raw.isBlank() ? "{}" : raw);
        } catch (Exception ex) {
            return objectMapper.createObjectNode().put("message", "Datos inválidos para la DIAN.");
        }
    }
}
