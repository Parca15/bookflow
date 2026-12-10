-- Abono obligatorio por servicio.
-- Si deposit_required es TRUE, al agendar ese servicio hay que dejar un abono de deposit_amount.
ALTER TABLE catalog
    ADD COLUMN deposit_required BOOLEAN       NOT NULL DEFAULT FALSE,
    ADD COLUMN deposit_amount   NUMERIC(12,2),
    ADD CONSTRAINT ck_catalog_deposit CHECK (
        deposit_required = FALSE
        OR (deposit_amount IS NOT NULL AND deposit_amount > 0 AND deposit_amount <= price)
    );

-- Copia del abono exigido al momento de agendar, igual que el precio y la duración,
-- para que la cita no cambie si después cambia el servicio.
ALTER TABLE appointment_items
    ADD COLUMN deposit_amount NUMERIC(12,2);

-- Datos de pago que el bot de WhatsApp le envía al cliente cuando el servicio exige abono
-- (por ejemplo "Nequi 300 123 4567 a nombre de ...").
ALTER TABLE company_profiles
    ADD COLUMN deposit_instructions VARCHAR(500);

-- Horas que tiene el cliente para pagar el abono de una cita agendada por WhatsApp.
-- Pasado ese tiempo sin abono, la cita se cancela sola. 0 = no cancelar nunca.
ALTER TABLE company_profiles
    ADD COLUMN deposit_cancel_hours INTEGER NOT NULL DEFAULT 2,
    ADD CONSTRAINT ck_company_profile_deposit_cancel_hours CHECK (deposit_cancel_hours BETWEEN 0 AND 72);

-- Hasta cuándo puede pagarse el abono de la cita antes de cancelarla sola (null = no se cancela).
ALTER TABLE appointments
    ADD COLUMN deposit_due_at TIMESTAMP;

CREATE INDEX idx_appointments_deposit_due_at
    ON appointments (deposit_due_at)
    WHERE deposit_due_at IS NOT NULL;
