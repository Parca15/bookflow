package com.bookflow.einvoice;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.entity.AppointmentItem;
import com.bookflow.catalog.entity.Catalog;
import com.bookflow.client.entity.Client;
import com.bookflow.common.exception.BusinessException;
import com.bookflow.company.entity.Company;
import com.bookflow.einvoice.entity.CompanyEInvoiceSettings;
import com.bookflow.einvoice.provider.EInvoiceDocumentKind;
import com.bookflow.einvoice.provider.ElectronicDocument;
import com.bookflow.einvoice.provider.ElectronicDocument.IdentificationType;
import com.bookflow.einvoice.provider.ElectronicDocument.PaymentMeans;
import com.bookflow.einvoice.service.ElectronicDocumentBuilder;
import com.bookflow.payment.entity.Payment;
import com.bookflow.payment.entity.PaymentMethod;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ElectronicDocumentBuilderTest {

    private Appointment appointment;
    private Company company;
    private CompanyEInvoiceSettings settings;
    private final LocalDateTime now = LocalDateTime.of(2026, 12, 9, 18, 30);

    @BeforeEach
    void setUp() {
        company = new Company();
        company.setId(1L);
        company.setEmail("salon@example.com");
        company.setAddress("Calle 1 # 2-3");

        Client client = new Client();
        client.setFirstName("Ana");
        client.setLastName("Pérez");
        client.setDocumentType("CC");
        client.setDocumentNumber("1.020.304");
        client.setEmail("ana@example.com");

        appointment = new Appointment();
        appointment.setId(55L);
        appointment.setCompany(company);
        appointment.setClient(client);
        appointment.setServices(new ArrayList<>(List.of(item(1L, "Corte", "30000"), item(2L, "Barba", "20000"))));

        settings = new CompanyEInvoiceSettings();
        settings.setDocumentKind(EInvoiceDocumentKind.INVOICE);
        settings.setProviderAccountId("uuid-1");
        settings.setResolutionNumber("18760000001");
        settings.setPrefix("FE");
    }

    private static AppointmentItem item(Long catalogId, String name, String price) {
        Catalog catalog = new Catalog();
        catalog.setId(catalogId);
        catalog.setName(name);
        AppointmentItem item = new AppointmentItem();
        item.setCatalog(catalog);
        item.setPrice(new BigDecimal(price));
        return item;
    }

    private ElectronicDocument build(List<Payment> payments) {
        return ElectronicDocumentBuilder.build(appointment, company, settings, payments, 101, now, "Caja");
    }

    @Test
    void sinIva_laBaseEsElPrecioYNoHayImpuestos() {
        ElectronicDocument doc = build(List.of());

        assertEquals("FE101", doc.fullNumber());
        assertEquals(2, doc.lines().size());
        assertTrue(doc.taxTotals().isEmpty());
        assertEquals(new BigDecimal("50000.00"), doc.totals().lineExtension());
        assertEquals(new BigDecimal("0.00"), doc.totals().taxExclusive());
        assertEquals(new BigDecimal("50000.00"), doc.totals().payable());
        assertEquals(0, doc.totals().rounding().signum());
        assertEquals("SRV-1", doc.lines().get(0).code());
        assertEquals("Corte", doc.lines().get(0).description());
    }

    @Test
    void conIva_seSacaDelPrecioYElTotalEsLoCobrado() {
        settings.setVatResponsible(true);
        settings.setVatRate(new BigDecimal("19"));
        appointment.setServices(new ArrayList<>(List.of(item(1L, "Corte", "25000"), item(2L, "Cejas", "13333"))));

        ElectronicDocument doc = build(List.of());

        BigDecimal payable = doc.totals().payable();
        assertEquals(new BigDecimal("38333.00"), payable);
        ElectronicDocument.Line first = doc.lines().get(0);
        assertEquals(new BigDecimal("21008.40"), first.lineBase());
        assertEquals(new BigDecimal("3991.60"), first.taxAmount());
        assertEquals(1, doc.taxTotals().size());
        // base + IVA + redondeo = exactamente lo cobrado
        assertEquals(payable, doc.totals().taxInclusive().add(doc.totals().rounding()));
        assertEquals(doc.totals().lineExtension(), doc.totals().taxExclusive());
        assertTrue(doc.totals().rounding().abs().compareTo(new BigDecimal("0.05")) <= 0);
    }

    @Test
    void elCuponSeRepartePorLineas() {
        appointment.setCouponDiscountAmount(new BigDecimal("10000"));

        ElectronicDocument doc = build(List.of());

        assertEquals(new BigDecimal("24000.00"), doc.lines().get(0).lineBase());
        assertEquals(new BigDecimal("16000.00"), doc.lines().get(1).lineBase());
        assertEquals(new BigDecimal("40000.00"), doc.totals().payable());
    }

    @Test
    void clienteSinDocumento_esConsumidorFinal() {
        appointment.getClient().setDocumentNumber(null);
        appointment.getClient().setEmail(null);

        ElectronicDocument doc = build(List.of());

        assertEquals(IdentificationType.CONSUMIDOR_FINAL, doc.customer().identificationType());
        assertEquals("salon@example.com", doc.customer().email());
    }

    @Test
    void elMedioDePagoEsElDeMayorMonto() {
        Payment cash = new Payment();
        cash.setPaymentMethod(PaymentMethod.CASH);
        cash.setAmount(new BigDecimal("10000"));
        Payment card = new Payment();
        card.setPaymentMethod(PaymentMethod.CARD);
        card.setAmount(new BigDecimal("40000"));

        assertEquals(PaymentMeans.CARD, build(List.of(cash, card)).paymentMeans());
        assertEquals(PaymentMeans.CASH, build(List.of()).paymentMeans());
    }

    @Test
    void posLlevaDatosDeCaja() {
        settings.setDocumentKind(EInvoiceDocumentKind.POS);
        settings.setPosTerminal("CAJA-1");

        ElectronicDocument doc = build(List.of());

        assertNotNull(doc.pointOfSale());
        assertEquals("CAJA-1", doc.pointOfSale().terminal());
        assertEquals("Caja", doc.pointOfSale().cashierName());
    }

    @Test
    void totalEnCero_noSeFactura() {
        appointment.setCouponDiscountAmount(new BigDecimal("999999"));
        assertThrows(BusinessException.class, () -> build(List.of()));
    }
}
