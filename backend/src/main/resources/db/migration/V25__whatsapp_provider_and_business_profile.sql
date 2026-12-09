-- Perfil del negocio editable desde "Configuración del negocio".
-- Va en su propia tabla para no cargar el logo cada vez que se lee la empresa.
CREATE TABLE company_profiles (
    company_id      BIGINT       PRIMARY KEY,
    whatsapp_number VARCHAR(30),
    business_hours  VARCHAR(500),
    description     VARCHAR(500),
    logo_data_url   TEXT,
    updated_at      TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_company_profile_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
);

-- WhatsApp por API no oficial (Evolution API) y preferencias de avisos por empresa.
ALTER TABLE company_integrations
    ADD COLUMN whatsapp_provider         VARCHAR(20) NOT NULL DEFAULT 'NONE',
    ADD COLUMN whatsapp_instance         VARCHAR(80),
    ADD COLUMN whatsapp_status           VARCHAR(20) NOT NULL DEFAULT 'DISCONNECTED',
    ADD COLUMN whatsapp_connected_number VARCHAR(30),
    ADD COLUMN whatsapp_enabled          BOOLEAN     NOT NULL DEFAULT FALSE,
    ADD COLUMN notify_created            BOOLEAN     NOT NULL DEFAULT TRUE,
    ADD COLUMN notify_rescheduled        BOOLEAN     NOT NULL DEFAULT TRUE,
    ADD COLUMN notify_cancelled          BOOLEAN     NOT NULL DEFAULT TRUE,
    ADD COLUMN remind_client             BOOLEAN     NOT NULL DEFAULT TRUE,
    ADD COLUMN remind_employee           BOOLEAN     NOT NULL DEFAULT TRUE,
    ADD COLUMN reminder_hours_before     INTEGER     NOT NULL DEFAULT 24,
    ADD COLUMN bot_enabled               BOOLEAN     NOT NULL DEFAULT TRUE,
    ADD CONSTRAINT uk_company_integration_whatsapp_instance UNIQUE (whatsapp_instance),
    ADD CONSTRAINT ck_company_integration_reminder_hours CHECK (reminder_hours_before BETWEEN 1 AND 72);
