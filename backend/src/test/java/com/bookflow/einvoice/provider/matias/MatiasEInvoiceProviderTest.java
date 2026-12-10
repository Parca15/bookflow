package com.bookflow.einvoice.provider.matias;

import com.bookflow.einvoice.config.EInvoiceProperties;
import com.bookflow.einvoice.provider.*;
import com.bookflow.einvoice.provider.ElectronicDocument.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class MatiasEInvoiceProviderTest {

    private EInvoiceProperties props;
    private MockRestServiceServer server;
    private MatiasEInvoiceProvider provider;

    @BeforeEach
    void setUp() {
        props = new EInvoiceProperties();
        props.getMatias().setUrl("https://sandbox.test/api/ubl2.1");
        props.getMatias().setToken("pat");
        props.setSoftwareName("Bookflow");
        RestClient.Builder builder = RestClient.builder().baseUrl("https://sandbox.test/api/ubl2.1");
        server = MockRestServiceServer.bindTo(builder).build();
        provider = new MatiasEInvoiceProvider(props, new ObjectMapper(), builder.build());
    }

    static ElectronicDocument document(EInvoiceDocumentKind kind, boolean taxed) {
        BigDecimal rate = taxed ? new BigDecimal("19.00") : BigDecimal.ZERO;
        BigDecimal base = taxed ? new BigDecimal("42016.81") : new BigDecimal("50000.00");
        BigDecimal tax = taxed ? new BigDecimal("7983.19") : new BigDecimal("0.00");
        return new ElectronicDocument(
            kind, "client-uuid", "18760000001", "FE", 101, "BF-55",
            LocalDateTime.of(2026, 12, 9, 18, 30, 5),
            new Customer(IdentificationType.CC, "1020304", "Ana Pérez", "ana@example.com", "300 123 4567", null, false),
            List.of(new Line("SRV-1", "Corte", BigDecimal.ONE, base, base, rate, tax)),
            taxed ? List.of(new TaxTotal(rate, base, tax)) : List.of(),
            new Totals(base, taxed ? base : BigDecimal.ZERO, base.add(tax), BigDecimal.ZERO, new BigDecimal("50000.00")),
            PaymentMeans.CARD,
            "Cita #55",
            true,
            kind == EInvoiceDocumentKind.POS ? new PointOfSale("Caja", "CAJA-1", "Calle 1") : null
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void payloadDeFacturaConIva() {
        Map<String, Object> body = MatiasPayloadMapper.toPayload(document(EInvoiceDocumentKind.INVOICE, true), props);

        assertEquals("18760000001", body.get("resolution_number"));
        assertEquals("FE", body.get("prefix"));
        assertEquals("101", body.get("document_number"));
        assertEquals("2026-12-09", body.get("date"));
        assertEquals("18:30:05", body.get("time"));
        assertEquals(7, body.get("type_document_id"));
        Map<String, Object> customer = (Map<String, Object>) body.get("customer");
        assertEquals("1020304", customer.get("dni"));
        assertEquals(3, customer.get("identity_document_id"));
        assertEquals("3001234567", customer.get("mobile"));
        Map<String, Object> payment = ((List<Map<String, Object>>) body.get("payments")).get(0);
        assertEquals(48, payment.get("means_payment_id"));
        assertEquals("50000.00", payment.get("value_paid"));
        Map<String, Object> line = ((List<Map<String, Object>>) body.get("lines")).get(0);
        assertEquals("42016.81", line.get("line_extension_amount"));
        Map<String, Object> lineTax = ((List<Map<String, Object>>) line.get("tax_totals")).get(0);
        assertEquals("19.00", lineTax.get("percent"));
        assertEquals("7983.19", lineTax.get("tax_amount"));
        assertTrue(body.containsKey("tax_totals"));
        assertFalse(body.containsKey("point_of_sale"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void payloadDePosSinIva() {
        Map<String, Object> body = MatiasPayloadMapper.toPayload(document(EInvoiceDocumentKind.POS, false), props);

        assertEquals(20, body.get("type_document_id"));
        assertFalse(body.containsKey("tax_totals"));
        Map<String, Object> line = ((List<Map<String, Object>>) body.get("lines")).get(0);
        assertFalse(line.containsKey("tax_totals"));
        Map<String, Object> pos = (Map<String, Object>) body.get("point_of_sale");
        assertEquals("CAJA-1", pos.get("terminal_number"));
        assertEquals("BF-55", pos.get("sales_code"));
        assertEquals("Bookflow", ((Map<String, Object>) body.get("software_manufacturer")).get("software_name"));
    }

    @Test
    void aceptadaPorLaDian() {
        server.expect(requestTo("https://sandbox.test/api/ubl2.1/invoice?client_uuid=client-uuid"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(jsonPath("$.document_number").value("101"))
            .andRespond(withSuccess("""
                {"success":true,"XmlDocumentKey":"cufe-123",
                 "response":{"IsValid":"true","StatusCode":"00","StatusDescription":"Procesado Correctamente."},
                 "qr":{"qrDian":"https://catalogo-vpfe.dian.gov.co/document/searchqr?documentkey=cufe-123"},
                 "pdf":{"url":"https://files.test/fe101.pdf"}}
                """, MediaType.APPLICATION_JSON));

        ElectronicInvoiceResult result = provider.issue(document(EInvoiceDocumentKind.INVOICE, false));

        assertEquals(EInvoiceStatus.ACCEPTED, result.status());
        assertEquals("cufe-123", result.documentKey());
        assertTrue(result.qr().contains("cufe-123"));
        assertEquals("https://files.test/fe101.pdf", result.pdfUrl());
        server.verify();
    }

    @Test
    void rechazadaPorLaDian_traeElMotivo() {
        server.expect(requestTo("https://sandbox.test/api/ubl2.1/invoice?client_uuid=client-uuid"))
            .andRespond(withSuccess("""
                {"success":true,"XmlDocumentKey":"cufe-x",
                 "response":{"IsValid":"false","StatusCode":"99",
                   "ErrorMessage":{"string":["Regla: FAD06, Rechazo: Número de documento no válido"]}}}
                """, MediaType.APPLICATION_JSON));

        ElectronicInvoiceResult result = provider.issue(document(EInvoiceDocumentKind.INVOICE, false));

        assertEquals(EInvoiceStatus.REJECTED, result.status());
        assertTrue(result.message().contains("FAD06"));
    }

    @Test
    void errorDeValidacion_esRechazoCorregible() {
        server.expect(requestTo("https://sandbox.test/api/ubl2.1/invoice?client_uuid=client-uuid"))
            .andRespond(withStatus(HttpStatus.UNPROCESSABLE_ENTITY)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"message\":\"Datos inválidos\",\"errors\":{\"customer.email\":[\"El correo es obligatorio\"]}}"));

        ElectronicInvoiceResult result = provider.issue(document(EInvoiceDocumentKind.INVOICE, false));

        assertEquals(EInvoiceStatus.REJECTED, result.status());
        assertTrue(result.message().contains("correo"));
    }

    @Test
    void caidaDelProveedor_lanzaExcepcion() {
        server.expect(requestTo("https://sandbox.test/api/ubl2.1/invoice?client_uuid=client-uuid"))
            .andRespond(withServerError());

        assertThrows(EInvoiceProviderException.class,
            () -> provider.issue(document(EInvoiceDocumentKind.INVOICE, false)));
    }

    @Test
    void sinCredenciales_noEstaConfigurado() {
        props.getMatias().setToken("");
        assertFalse(provider.configured());
        assertThrows(EInvoiceProviderException.class,
            () -> provider.issue(document(EInvoiceDocumentKind.INVOICE, false)));
    }
}
