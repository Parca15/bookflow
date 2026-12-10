-- Anular un pago (solo administradores). El pago no se borra: queda marcado como
-- anulado, con quién, cuándo y por qué, y deja de sumar en caja y reportes.
ALTER TABLE payments
    ADD COLUMN voided_at   TIMESTAMP,
    ADD COLUMN voided_by   VARCHAR(150),
    ADD COLUMN void_reason TEXT;
