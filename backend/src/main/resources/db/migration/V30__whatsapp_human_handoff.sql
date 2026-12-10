-- Bot de WhatsApp: el cliente puede pedir hablar con una persona. Mientras tanto
-- el bot no le responde (estado HUMAN en whatsapp_sessions).
ALTER TABLE whatsapp_sessions
    ADD COLUMN handoff_at   TIMESTAMP,
    ADD COLUMN contact_name VARCHAR(120);

CREATE INDEX idx_whatsapp_sessions_company_state ON whatsapp_sessions (company_id, state);
