package com.bookflow.automation.entity;

import com.bookflow.automation.whatsapp.WhatsappProviderType;
import com.bookflow.automation.whatsapp.WhatsappStatus;
import com.bookflow.company.entity.Company;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Configuración de WhatsApp de una empresa: integración n8n (API key) y envío directo
 * por el proveedor no oficial (Evolution API), con sus preferencias de avisos.
 */
@Entity
@Table(name = "company_integrations")
@Getter
@Setter
public class CompanyIntegration {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "company_id",
        nullable = false,
        unique = true,
        foreignKey = @ForeignKey(name = "fk_company_integration_company")
    )
    private Company company;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "api_key_hash", length = 64, unique = true)
    private String apiKeyHash;

    @Column(name = "api_key_prefix", length = 16)
    private String apiKeyPrefix;

    @Column(name = "api_key_created_at")
    private LocalDateTime apiKeyCreatedAt;

    @Column(name = "whatsapp_phone_number_id", length = 40)
    private String whatsappPhoneNumberId;

    // ---- WhatsApp directo (Evolution API)

    @Enumerated(EnumType.STRING)
    @Column(name = "whatsapp_provider", nullable = false, length = 20)
    private WhatsappProviderType whatsappProvider = WhatsappProviderType.NONE;

    @Column(name = "whatsapp_instance", length = 80, unique = true)
    private String whatsappInstance;

    @Enumerated(EnumType.STRING)
    @Column(name = "whatsapp_status", nullable = false, length = 20)
    private WhatsappStatus whatsappStatus = WhatsappStatus.DISCONNECTED;

    @Column(name = "whatsapp_connected_number", length = 30)
    private String whatsappConnectedNumber;

    /** Interruptor general de los avisos directos por WhatsApp. */
    @Column(name = "whatsapp_enabled", nullable = false)
    private boolean whatsappEnabled;

    @Column(name = "notify_created", nullable = false)
    private boolean notifyCreated = true;

    @Column(name = "notify_rescheduled", nullable = false)
    private boolean notifyRescheduled = true;

    @Column(name = "notify_cancelled", nullable = false)
    private boolean notifyCancelled = true;

    /** Avisar al profesional cuando le agendan, le cambian o le cancelan una cita. */
    @Column(name = "notify_employee", nullable = false)
    private boolean notifyEmployee = true;

    @Column(name = "remind_client", nullable = false)
    private boolean remindClient = true;

    @Column(name = "remind_employee", nullable = false)
    private boolean remindEmployee = true;

    @Column(name = "reminder_hours_before", nullable = false)
    private int reminderHoursBefore = 24;

    /** Pedirle al cliente una calificación de 1 a 5 cuando se completa la cita. */
    @Column(name = "ask_rating", nullable = false)
    private boolean askRating = true;

    /** Si escriben cuando no hay nadie atendiendo, el bot lo dice y cuándo abren. */
    @Column(name = "after_hours_notice", nullable = false)
    private boolean afterHoursNotice = true;

    @Column(name = "bot_enabled", nullable = false)
    private boolean botEnabled = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /** Hay una sesión creada en el proveedor y el negocio tiene los avisos encendidos. */
    public boolean directWhatsappActive() {
        return whatsappEnabled
            && whatsappProvider != WhatsappProviderType.NONE
            && whatsappInstance != null;
    }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
