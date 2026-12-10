-- Bot de WhatsApp: calificación después de la cita y aviso fuera del horario.
ALTER TABLE company_integrations
    ADD COLUMN ask_rating         BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN after_hours_notice BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE appointment_ratings (
    id             BIGSERIAL    PRIMARY KEY,
    company_id     BIGINT       NOT NULL,
    appointment_id BIGINT       NOT NULL,
    employee_id    BIGINT,
    score          SMALLINT     NOT NULL,
    comment        VARCHAR(500),
    created_at     TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_appointment_rating_appointment UNIQUE (appointment_id),
    CONSTRAINT ck_appointment_rating_score CHECK (score BETWEEN 1 AND 5),
    CONSTRAINT fk_appointment_rating_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE,
    CONSTRAINT fk_appointment_rating_appointment
        FOREIGN KEY (appointment_id) REFERENCES appointments (id) ON DELETE CASCADE,
    CONSTRAINT fk_appointment_rating_employee
        FOREIGN KEY (employee_id) REFERENCES employees (id) ON DELETE SET NULL
);

CREATE INDEX idx_appointment_ratings_company_created ON appointment_ratings (company_id, created_at);
