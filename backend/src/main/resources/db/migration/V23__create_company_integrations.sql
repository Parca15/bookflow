-- Integración con n8n / WhatsApp: una configuración por empresa.
-- La API key nunca se guarda en claro: solo su hash SHA-256 y un prefijo para identificarla.
CREATE TABLE company_integrations (
    id                       BIGSERIAL PRIMARY KEY,
    company_id               BIGINT       NOT NULL,
    enabled                  BOOLEAN      NOT NULL DEFAULT FALSE,
    api_key_hash             VARCHAR(64),
    api_key_prefix           VARCHAR(16),
    api_key_created_at       TIMESTAMP,
    whatsapp_phone_number_id VARCHAR(40),
    created_at               TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_company_integration_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE,
    CONSTRAINT uk_company_integration_company UNIQUE (company_id),
    CONSTRAINT uk_company_integration_api_key UNIQUE (api_key_hash)
);

-- Origen de la cita (APP o WHATSAPP) y control de recordatorios ya enviados.
ALTER TABLE appointments
    ADD COLUMN source           VARCHAR(20) NOT NULL DEFAULT 'APP',
    ADD COLUMN reminder_sent_at TIMESTAMP;

CREATE INDEX idx_appointment_reminder_pending
    ON appointments (appointment_date, status)
    WHERE reminder_sent_at IS NULL;

-- Estado de la conversación del bot de WhatsApp por menús (una fila por cliente y negocio).
CREATE TABLE whatsapp_sessions (
    id         BIGSERIAL PRIMARY KEY,
    company_id BIGINT      NOT NULL,
    phone      VARCHAR(30) NOT NULL,
    state      VARCHAR(30) NOT NULL,
    data       TEXT,
    updated_at TIMESTAMP   NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_whatsapp_session_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE,
    CONSTRAINT uk_whatsapp_session_company_phone UNIQUE (company_id, phone)
);
