package com.bookflow.einvoice.service;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentItem;
import com.bookflow.client.entity.Client;
import com.bookflow.common.exception.BusinessException;
import com.bookflow.company.entity.Company;
import com.bookflow.einvoice.entity.CompanyEInvoiceSettings;
import com.bookflow.einvoice.provider.EInvoiceDocumentKind;
import com.bookflow.einvoice.provider.ElectronicDocument;
import com.bookflow.einvoice.provider.ElectronicDocument.*;
import com.bookflow.payment.entity.Payment;
import com.bookflow.payment.entity.PaymentMethod;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Arma el documento electrónico de una cita: líneas por servicio, cupón repartido entre
 * las líneas y el IVA sacado del precio (los precios del catálogo son precio final al
 * público). Todo cuadra al centavo con lo que se le cobró al cliente.
 */
public final class ElectronicDocumentBuilder {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private ElectronicDocumentBuilder() {
    }

    public static ElectronicDocument build(
        Appointment appointment,
        Company company,
        CompanyEInvoiceSettings settings,
        List<Payment> payments,
        long number,
        LocalDateTime issuedAt,
        String cashierName
    ) {
        List<AppointmentItem> items = appointment.getServices().stream()
            .filter(i -> i.getPrice() != null && i.getPrice().signum() > 0)
            .toList();
        if (items.isEmpty()) {
            throw new BusinessException("La cita no tiene servicios con precio para facturar.");
        }

        BigDecimal rate = settings.isVatResponsible() && settings.getVatRate() != null
            ? settings.getVatRate().setScale(2, RoundingMode.HALF_UP)
            : BigDecimal.ZERO;
        List<BigDecimal> grossAmounts = applyDiscount(items, appointment.getCouponDiscountAmount());
        BigDecimal grossTotal = grossAmounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (grossTotal.signum() <= 0) {
            throw new BusinessException("El total de la cita es cero: no hay nada que facturar.");
        }

        List<Line> lines = new ArrayList<>();
        BigDecimal sumBase = BigDecimal.ZERO;
        BigDecimal sumTax = BigDecimal.ZERO;
        for (int i = 0; i < items.size(); i++) {
            AppointmentItem item = items.get(i);
            BigDecimal gross = grossAmounts.get(i);
            BigDecimal base = rate.signum() > 0
                ? gross.divide(BigDecimal.ONE.add(rate.divide(HUNDRED)), 2, RoundingMode.HALF_UP)
                : gross.setScale(2, RoundingMode.HALF_UP);
            BigDecimal tax = base.multiply(rate).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            sumBase = sumBase.add(base);
            sumTax = sumTax.add(tax);
            lines.add(new Line(
                item.getCatalog() != null ? "SRV-" + item.getCatalog().getId() : "SRV-" + (i + 1),
                item.getCatalog() != null ? item.getCatalog().getName() : "Servicio",
                BigDecimal.ONE,
                base,
                base,
                rate,
                tax
            ));
        }

        List<TaxTotal> taxTotals = rate.signum() > 0
            ? List.of(new TaxTotal(rate, sumBase, sumTax))
            : List.of();
        BigDecimal taxInclusive = sumBase.add(sumTax);
        BigDecimal payable = grossTotal.setScale(2, RoundingMode.HALF_UP);
        Totals totals = new Totals(
            sumBase,
            rate.signum() > 0 ? sumBase : BigDecimal.ZERO.setScale(2),
            taxInclusive,
            payable.subtract(taxInclusive),
            payable
        );

        String reference = "BF-" + appointment.getId();
        PointOfSale pos = settings.getDocumentKind() == EInvoiceDocumentKind.POS
            ? new PointOfSale(cashierName, settings.getPosTerminal(), company.getAddress())
            : null;

        return new ElectronicDocument(
            settings.getDocumentKind(),
            settings.getProviderAccountId(),
            settings.getResolutionNumber(),
            settings.getPrefix(),
            number,
            reference,
            issuedAt,
            customer(appointment.getClient(), company),
            lines,
            taxTotals,
            totals,
            dominantMeans(payments),
            "Cita #" + appointment.getId(),
            settings.isSendEmail(),
            pos
        );
    }

    /** Reparte el descuento del cupón en proporción al precio; la última línea absorbe el residuo. */
    static List<BigDecimal> applyDiscount(List<AppointmentItem> items, BigDecimal discount) {
        BigDecimal total = items.stream().map(AppointmentItem::getPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal d = discount == null ? BigDecimal.ZERO : discount.min(total).max(BigDecimal.ZERO);
        List<BigDecimal> result = new ArrayList<>();
        BigDecimal assigned = BigDecimal.ZERO;
        for (int i = 0; i < items.size(); i++) {
            BigDecimal price = items.get(i).getPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal share = i == items.size() - 1
                ? d.subtract(assigned)
                : d.multiply(price).divide(total, 2, RoundingMode.HALF_UP);
            assigned = assigned.add(share);
            result.add(price.subtract(share).setScale(2, RoundingMode.HALF_UP));
        }
        return result;
    }

    static Customer customer(Client client, Company company) {
        String fallbackEmail = company.getEmail();
        if (client == null || client.getDocumentNumber() == null || client.getDocumentNumber().isBlank()) {
            return new Customer(IdentificationType.CONSUMIDOR_FINAL, null, "Consumidor final",
                client != null && hasText(client.getEmail()) ? client.getEmail() : fallbackEmail,
                null, null, false);
        }
        IdentificationType type = identificationType(client.getDocumentType());
        String name = (nz(client.getFirstName()) + " " + nz(client.getLastName())).trim();
        return new Customer(
            type,
            client.getDocumentNumber(),
            name,
            hasText(client.getEmail()) ? client.getEmail() : fallbackEmail,
            client.getPhone(),
            client.getAddress(),
            type == IdentificationType.NIT
        );
    }

    static IdentificationType identificationType(String documentType) {
        if (documentType == null) {
            return IdentificationType.CC;
        }
        return switch (documentType.trim().toUpperCase(Locale.ROOT)) {
            case "NIT", "RUT" -> IdentificationType.NIT;
            case "CE" -> IdentificationType.CE;
            case "PASSPORT", "PA", "PASAPORTE" -> IdentificationType.PASSPORT;
            case "TI" -> IdentificationType.TI;
            default -> IdentificationType.CC;
        };
    }

    /** Medio de pago con el que se pagó la mayor parte; efectivo si no hay pagos. */
    static PaymentMeans dominantMeans(List<Payment> payments) {
        if (payments == null || payments.isEmpty()) {
            return PaymentMeans.CASH;
        }
        Map<PaymentMethod, BigDecimal> byMethod = new EnumMap<>(PaymentMethod.class);
        for (Payment p : payments) {
            if (p.getPaymentMethod() != null && p.getAmount() != null) {
                byMethod.merge(p.getPaymentMethod(), p.getAmount(), BigDecimal::add);
            }
        }
        return byMethod.entrySet().stream()
            .max(Map.Entry.comparingByValue())
            .map(e -> switch (e.getKey()) {
                case CARD -> PaymentMeans.CARD;
                case TRANSFER -> PaymentMeans.TRANSFER;
                default -> PaymentMeans.CASH;
            })
            .orElse(PaymentMeans.CASH);
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
