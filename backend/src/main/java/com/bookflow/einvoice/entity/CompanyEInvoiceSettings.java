package com.bookflow.einvoice.entity;

import com.bookflow.company.entity.Company;
import com.bookflow.einvoice.provider.EInvoiceDocumentKind;
import com.bookflow.einvoice.provider.EInvoiceProviderType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Facturación electrónica de un negocio: su resolución DIAN, numeración e IVA. */
@Entity
@Table(name = "company_einvoice_settings")
@Getter
@Setter
public class CompanyEInvoiceSettings {

    @Id
    @Column(name = "company_id")
    private Long companyId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", foreignKey = @ForeignKey(name = "fk_einvoice_settings_company"))
    private Company company;

    @Column(nullable = false)
    private boolean enabled;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EInvoiceProviderType provider = EInvoiceProviderType.NONE;

    @Enumerated(EnumType.STRING)
    @Column(name = "document_kind", nullable = false, length = 20)
    private EInvoiceDocumentKind documentKind = EInvoiceDocumentKind.INVOICE;

    @Column(name = "provider_account_id", length = 80)
    private String providerAccountId;

    @Column(name = "resolution_number", length = 40)
    private String resolutionNumber;

    @Column(length = 10)
    private String prefix;

    @Column(name = "range_from")
    private Long rangeFrom;

    @Column(name = "range_to")
    private Long rangeTo;

    @Column(name = "next_number")
    private Long nextNumber;

    @Column(name = "resolution_valid_to")
    private LocalDate resolutionValidTo;

    @Column(name = "vat_responsible", nullable = false)
    private boolean vatResponsible;

    @Column(name = "vat_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal vatRate = new BigDecimal("19.00");

    @Column(name = "send_email", nullable = false)
    private boolean sendEmail = true;

    @Column(name = "pos_terminal", length = 40)
    private String posTerminal;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = LocalDateTime.now();
    }
}
