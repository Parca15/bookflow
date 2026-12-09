package com.bookflow.settings.entity;

import com.bookflow.company.entity.Company;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** Datos del negocio que no van en {@code companies}: horario, descripción, logo y WhatsApp de contacto. */
@Entity
@Table(name = "company_profiles")
@Getter
@Setter
public class CompanyProfile {

    @Id
    @Column(name = "company_id")
    private Long companyId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", foreignKey = @ForeignKey(name = "fk_company_profile_company"))
    private Company company;

    @Column(name = "whatsapp_number", length = 30)
    private String whatsappNumber;

    @Column(name = "business_hours", length = 500)
    private String businessHours;

    @Column(length = 500)
    private String description;

    /** Imagen en data URL (png/jpeg/webp), máximo ~300 KB. */
    @Column(name = "logo_data_url", columnDefinition = "TEXT")
    private String logoDataUrl;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = LocalDateTime.now();
    }
}
