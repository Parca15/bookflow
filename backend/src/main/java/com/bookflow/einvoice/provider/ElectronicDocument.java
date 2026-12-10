package com.bookflow.einvoice.provider;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Documento electrónico independiente del proveedor. Los montos ya vienen calculados y
 * cuadrados (ver {@code ElectronicDocumentBuilder}); cada proveedor solo los traduce a su API.
 *
 * @param providerAccountId identificador del negocio en la cuenta de Bookflow del proveedor
 */
public record ElectronicDocument(
    EInvoiceDocumentKind kind,
    String providerAccountId,
    String resolutionNumber,
    String prefix,
    long number,
    String referenceCode,
    LocalDateTime issuedAt,
    Customer customer,
    List<Line> lines,
    List<TaxTotal> taxTotals,
    Totals totals,
    PaymentMeans paymentMeans,
    String notes,
    boolean sendEmail,
    PointOfSale pointOfSale
) {

    /** Número completo como lo verá la DIAN, p. ej. "SETP990001". */
    public String fullNumber() {
        return (prefix == null ? "" : prefix) + number;
    }

    public enum IdentificationType { CC, CE, NIT, PASSPORT, TI, CONSUMIDOR_FINAL }

    public enum PaymentMeans { CASH, CARD, TRANSFER }

    public record Customer(
        IdentificationType identificationType,
        String identification,
        String name,
        String email,
        String phone,
        String address,
        boolean legalEntity
    ) {
    }

    /**
     * @param unitPrice     precio unitario sin IVA
     * @param lineBase      base gravable de la línea (cantidad × precio sin IVA)
     * @param taxRate       porcentaje de IVA (0 si el negocio no es responsable de IVA)
     * @param taxAmount     IVA de la línea
     */
    public record Line(
        String code,
        String description,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal lineBase,
        BigDecimal taxRate,
        BigDecimal taxAmount
    ) {
        public boolean taxed() {
            return taxRate != null && taxRate.signum() > 0;
        }
    }

    public record TaxTotal(BigDecimal rate, BigDecimal taxableAmount, BigDecimal taxAmount) {
    }

    /**
     * @param lineExtension suma de las bases de las líneas
     * @param taxExclusive  base gravada (solo líneas con IVA)
     * @param taxInclusive  bases + IVA
     * @param rounding      ajuste al peso para que el total sea exactamente lo cobrado
     * @param payable       total a pagar = taxInclusive + rounding
     */
    public record Totals(
        BigDecimal lineExtension,
        BigDecimal taxExclusive,
        BigDecimal taxInclusive,
        BigDecimal rounding,
        BigDecimal payable
    ) {
    }

    public record PointOfSale(String cashierName, String terminal, String address) {
    }
}
