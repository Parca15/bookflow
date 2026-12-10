-- Aviso por WhatsApp al profesional cuando le agendan, le cambian o le cancelan una cita.
ALTER TABLE company_integrations
    ADD COLUMN notify_employee BOOLEAN NOT NULL DEFAULT TRUE;
