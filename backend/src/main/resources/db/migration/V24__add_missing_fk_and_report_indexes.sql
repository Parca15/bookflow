-- Índices que faltaban para las consultas más frecuentes.
-- PostgreSQL no crea índices automáticamente en las llaves foráneas, así que
-- cargar los servicios de una cita o las citas de un cliente recorría toda la tabla.

-- Servicios de cada cita (se leen en cada listado de citas, reportes y caja)
CREATE INDEX IF NOT EXISTS idx_appointment_items_appointment_id
    ON appointment_items (appointment_id);

-- Historial de un cliente
CREATE INDEX IF NOT EXISTS idx_appointments_client_id
    ON appointments (client_id);

-- Horario del empleado al validar una cita nueva
CREATE INDEX IF NOT EXISTS idx_schedules_employee_day
    ON schedules (employee_id, day_of_week);

-- Reportes y dashboard: pagos por rango de fecha
CREATE INDEX IF NOT EXISTS idx_payments_payment_date
    ON payments (payment_date);

-- Reportes y dashboard: gastos de la empresa por rango de fecha
CREATE INDEX IF NOT EXISTS idx_expenses_company_date
    ON expenses (company_id, expense_date);

-- Historial de cajas ordenado por fecha de apertura
CREATE INDEX IF NOT EXISTS idx_cash_registers_company_opening
    ON cash_registers (company_id, opening_date DESC);
