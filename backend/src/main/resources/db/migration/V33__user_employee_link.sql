-- Vincula un usuario con rol Empleado a su ficha de empleado, para que solo vea
-- y complete sus propias citas y sus propios clientes.
ALTER TABLE users ADD COLUMN employee_id BIGINT;

ALTER TABLE users
    ADD CONSTRAINT fk_user_employee
    FOREIGN KEY (employee_id) REFERENCES employees(id) ON DELETE SET NULL;

-- Una ficha de empleado solo puede pertenecer a un usuario.
CREATE UNIQUE INDEX uk_users_employee_id ON users (employee_id) WHERE employee_id IS NOT NULL;

-- Vínculo inicial: usuarios con rol Empleado cuyo email coincide con el de una
-- ficha de empleado de la misma empresa (solo si la coincidencia es única).
UPDATE users u
SET employee_id = e.id
FROM employees e, roles r
WHERE r.id = u.role_id
  AND r.name = 'EMPLOYEE'
  AND u.employee_id IS NULL
  AND e.company_id = u.company_id
  AND e.email IS NOT NULL
  AND LOWER(TRIM(e.email)) = LOWER(TRIM(u.email))
  AND (SELECT COUNT(*) FROM employees e2
       WHERE e2.company_id = u.company_id
         AND LOWER(TRIM(e2.email)) = LOWER(TRIM(u.email))) = 1;
