package com.bookflow.invoice.entity;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.einvoice.provider.EInvoiceDocumentKind;
import com.bookflow.einvoice.provider.EInvoiceProviderType;
import com.bookflow.einvoice.provider.EInvoiceStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "invoices",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_invoice_appointment",
            columnNames = "appointment_id"
        ),
        @UniqueConstraint(
            name = "uk_invoice_number",
            columnNames = "invoice_number"
        )
    }
)
@Getter
@Setter
public class Invoice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "appointment_id",
        nullable = false,
        foreignKey = @ForeignKey(
            name = "fk_invoice_appointment"
        )
    )
    private Appointment appointment;

    @Column(
        name = "invoice_number",
        nullable = false,
        length = 30
    )
    private String invoiceNumber;

    @Column(
        name = "issue_date",
        nullable = false
    )
    private LocalDateTime issueDate;

    @Column(
        nullable = false,
        precision = 12,
        scale = 2
    )
    private BigDecimal subtotal;

    @Column(
        nullable = false,
        precision = 12,
        scale = 2
    )
    private BigDecimal total;

    @Enumerated(EnumType.STRING)
    @Column(
        nullable = false,
        length = 20
    )
    private InvoiceStatus status;

    // ------------------------------------------------ facturación electrónica DIAN

    @Enumerated(EnumType.STRING)
    @Column(name = "einvoice_status", nullable = false, length = 20)
    private EInvoiceStatus einvoiceStatus = EInvoiceStatus.NOT_SENT;

    @Enumerated(EnumType.STRING)
    @Column(name = "einvoice_provider", length = 20)
    private EInvoiceProviderType einvoiceProvider;

    @Enumerated(EnumType.STRING)
    @Column(name = "einvoice_kind", length = 20)
    private EInvoiceDocumentKind einvoiceKind;

    /** Prefijo + consecutivo de la resolución DIAN, p. ej. "FE1024". */
    @Column(name = "einvoice_number", length = 30)
    private String einvoiceNumber;

    /** Empresa dueña del consecutivo (para que sea único por negocio). */
    @Column(name = "einvoice_company_id")
    private Long einvoiceCompanyId;

    /** CUFE (factura) o CUDE (POS). */
    @Column(name = "einvoice_key", length = 120)
    private String einvoiceKey;

    @Column(name = "einvoice_qr", columnDefinition = "TEXT")
    private String einvoiceQr;

    @Column(name = "einvoice_pdf_url", length = 500)
    private String einvoicePdfUrl;

    @Column(name = "einvoice_message", length = 1000)
    private String einvoiceMessage;

    @Column(name = "einvoice_sent_at")
    private LocalDateTime einvoiceSentAt;
}
