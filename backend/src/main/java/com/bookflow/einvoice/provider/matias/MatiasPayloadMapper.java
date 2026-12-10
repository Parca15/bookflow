package com.bookflow.einvoice.provider.matias;

import com.bookflow.einvoice.config.EInvoiceProperties;
import com.bookflow.einvoice.provider.EInvoiceDocumentKind;
import com.bookflow.einvoice.provider.EInvoiceStatus;
import com.bookflow.einvoice.provider.ElectronicDocument;
import com.bookflow.einvoice.provider.ElectronicInvoiceResult;
import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Traduce un {@link ElectronicDocument} al JSON de {@code POST /invoice} de MATIAS API
 * (https://docs.matias-api.com) y su respuesta a un {@link ElectronicInvoiceResult}.
 * Los ids (tipo de documento, identificación, medios de pago) son los de las tablas de
 * MATIAS, no los códigos DIAN.
 */
final class MatiasPayloadMapper {

    /** Documento del adquirente "consumidor final" que fija la DIAN. */
    static final String FINAL_CONSUMER_ID = "222222222222";

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final String IVA_TAX_ID = "1";

    private MatiasPayloadMapper() {
    }

    static Map<String, Object> toPayload(ElectronicDocument doc, EInvoiceProperties props) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("resolution_number", doc.resolutionNumber());
        if (doc.prefix() != null && !doc.prefix().isBlank()) {
            body.put("prefix", doc.prefix());
        }
        body.put("document_number", String.valueOf(doc.number()));
        body.put("date", doc.issuedAt().format(DATE));
        body.put("time", doc.issuedAt().format(TIME));
        body.put("operation_type_id", 1);
        body.put("type_document_id", doc.kind() == EInvoiceDocumentKind.POS
            ? props.getMatias().getPosTypeId()
            : props.getMatias().getInvoiceTypeId());
        body.put("graphic_representation", 1);
        body.put("send_email", doc.sendEmail() ? 1 : 0);
        if (doc.notes() != null && !doc.notes().isBlank()) {
            body.put("notes", doc.notes());
        }

        body.put("customer", customer(doc.customer()));
        body.put("payments", List.of(Map.of(
            "payment_method_id", 1, // contado
            "means_payment_id", meansPaymentId(doc.paymentMeans()),
            "value_paid", money(doc.totals().payable())
        )));
        body.put("lines", doc.lines().stream().map(MatiasPayloadMapper::line).toList());

        Map<String, Object> totals = new LinkedHashMap<>();
        totals.put("line_extension_amount", money(doc.totals().lineExtension()));
        totals.put("tax_exclusive_amount", money(doc.totals().taxExclusive()));
        totals.put("tax_inclusive_amount", money(doc.totals().taxInclusive()));
        totals.put("payable_rounding_amount", money(doc.totals().rounding()));
        totals.put("payable_amount", money(doc.totals().payable()));
        body.put("legal_monetary_totals", totals);

        if (!doc.taxTotals().isEmpty()) {
            body.put("tax_totals", doc.taxTotals().stream()
                .map(t -> tax(t.rate(), t.taxableAmount(), t.taxAmount()))
                .toList());
        }

        if (doc.kind() == EInvoiceDocumentKind.POS) {
            ElectronicDocument.PointOfSale pos = doc.pointOfSale();
            Map<String, Object> pointOfSale = new LinkedHashMap<>();
            pointOfSale.put("cashier_name", pos == null ? "" : nz(pos.cashierName()));
            pointOfSale.put("terminal_number", pos == null ? "" : nz(pos.terminal()));
            pointOfSale.put("cashier_type", "Caja principal");
            pointOfSale.put("sales_code", doc.referenceCode());
            pointOfSale.put("address", pos == null ? "" : nz(pos.address()));
            pointOfSale.put("sub_total", money(doc.totals().lineExtension()));
            body.put("point_of_sale", pointOfSale);
            body.put("software_manufacturer", Map.of(
                "owner_name", nz(props.getSoftwareOwner()),
                "company_name", nz(props.getSoftwareCompany()),
                "software_name", nz(props.getSoftwareName())
            ));
        }
        return body;
    }

    static ElectronicInvoiceResult parseResponse(JsonNode body) {
        if (body == null || body.isMissingNode() || body.isNull()) {
            return new ElectronicInvoiceResult(EInvoiceStatus.REJECTED, null, null, null,
                "El proveedor respondió sin contenido.");
        }
        JsonNode response = body.path("response");
        boolean valid = "true".equalsIgnoreCase(response.path("IsValid").asText())
            && "00".equals(response.path("StatusCode").asText());
        String key = text(body.path("XmlDocumentKey"));
        if (key == null) {
            key = text(response.path("XmlDocumentKey"));
        }
        String qr = text(body.path("qr").path("qrDian"));
        if (qr == null) {
            qr = text(body.path("qr").path("url"));
        }
        String pdf = text(body.path("pdf").path("url"));

        if (valid) {
            return new ElectronicInvoiceResult(EInvoiceStatus.ACCEPTED, key, qr, pdf,
                text(response.path("StatusDescription")));
        }
        return new ElectronicInvoiceResult(EInvoiceStatus.REJECTED, key, qr, pdf, errorMessage(body));
    }

    /** Junta los mensajes de error de la DIAN o de la validación de MATIAS en un texto legible. */
    static String errorMessage(JsonNode body) {
        List<String> parts = new ArrayList<>();
        JsonNode response = body.path("response");
        collect(response.path("ErrorMessage"), parts);
        if (parts.isEmpty()) {
            collect(body.path("errors"), parts);
        }
        if (parts.isEmpty()) {
            String description = text(response.path("StatusDescription"));
            if (description != null) {
                parts.add(description);
            }
        }
        if (parts.isEmpty()) {
            String message = text(body.path("message"));
            parts.add(message != null ? message : "La DIAN rechazó el documento.");
        }
        String joined = String.join(" | ", parts);
        return joined.length() > 1000 ? joined.substring(0, 997) + "..." : joined;
    }

    private static void collect(JsonNode node, List<String> out) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return;
        }
        if (node.isValueNode()) {
            String value = node.asText();
            if (!value.isBlank()) {
                out.add(value);
            }
            return;
        }
        node.forEach(child -> collect(child, out));
    }

    private static Map<String, Object> customer(ElectronicDocument.Customer c) {
        Map<String, Object> customer = new LinkedHashMap<>();
        boolean finalConsumer = c.identificationType() == ElectronicDocument.IdentificationType.CONSUMIDOR_FINAL;
        customer.put("identity_document_id", identityDocumentId(c.identificationType()));
        customer.put("type_organization_id", c.legalEntity() ? 1 : 2);
        customer.put("dni", finalConsumer ? FINAL_CONSUMER_ID : digits(c.identification()));
        customer.put("company_name", finalConsumer ? "Consumidor final" : c.name());
        customer.put("email", nz(c.email()));
        if (c.phone() != null && !c.phone().isBlank()) {
            customer.put("mobile", digits(c.phone()));
        }
        if (c.address() != null && !c.address().isBlank()) {
            customer.put("address", c.address());
        }
        return customer;
    }

    private static Map<String, Object> line(ElectronicDocument.Line l) {
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("invoiced_quantity", quantity(l.quantity()));
        line.put("base_quantity", quantity(l.quantity()));
        line.put("line_extension_amount", money(l.lineBase()));
        line.put("free_of_charge_indicator", false);
        line.put("description", l.description());
        line.put("code", l.code());
        line.put("type_item_identifications_id", "4"); // estándar de adopción del contribuyente
        line.put("reference_price_id", "1");
        line.put("price_amount", money(l.unitPrice()));
        if (l.taxed()) {
            line.put("tax_totals", List.of(tax(l.taxRate(), l.lineBase(), l.taxAmount())));
        }
        return line;
    }

    private static Map<String, Object> tax(BigDecimal rate, BigDecimal taxable, BigDecimal amount) {
        Map<String, Object> tax = new LinkedHashMap<>();
        tax.put("tax_id", IVA_TAX_ID);
        tax.put("tax_amount", money(amount));
        tax.put("taxable_amount", money(taxable));
        tax.put("percent", money(rate));
        return tax;
    }

    /** Tabla de tipos de identificación de MATIAS (no son los códigos DIAN 13/31/22...). */
    static int identityDocumentId(ElectronicDocument.IdentificationType type) {
        return switch (type) {
            case TI -> 2;
            case CE -> 5;
            case NIT -> 6;
            case PASSPORT -> 7;
            case CC, CONSUMIDOR_FINAL -> 3;
        };
    }

    /** Medios de pago (tabla DIAN): 10 efectivo, 48 tarjeta crédito, 47 transferencia. */
    static int meansPaymentId(ElectronicDocument.PaymentMeans means) {
        if (means == null) {
            return 10;
        }
        return switch (means) {
            case CASH -> 10;
            case CARD -> 48;
            case TRANSFER -> 47;
        };
    }

    static String money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String quantity(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static String digits(String value) {
        return value == null ? "" : value.replaceAll("\\D", "");
    }

    private static String nz(String value) {
        return value == null ? "" : value;
    }

    private static String text(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String value = node.asText();
        return value == null || value.isBlank() ? null : value;
    }
}
