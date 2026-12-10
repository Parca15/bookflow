-- Servicios que ofrece cada empleado (varios por empleado).
-- Un empleado sin filas aquí puede hacer todos los servicios, así los negocios
-- que ya existen siguen funcionando igual hasta que marquen algo.
-- (V28 la usa la facturación electrónica, que va en otra rama.)
CREATE TABLE employee_services
(
    employee_id BIGINT NOT NULL,
    catalog_id  BIGINT NOT NULL,

    CONSTRAINT pk_employee_services PRIMARY KEY (employee_id, catalog_id),

    CONSTRAINT fk_employee_services_employee
        FOREIGN KEY (employee_id) REFERENCES employees (id) ON DELETE CASCADE,

    CONSTRAINT fk_employee_services_catalog
        FOREIGN KEY (catalog_id) REFERENCES catalog (id) ON DELETE CASCADE
);

CREATE INDEX idx_employee_services_catalog ON employee_services (catalog_id);
