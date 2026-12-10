# Database Setup - Neon PostgreSQL

## URLs de Producción

| Servicio | URL |
|----------|-----|
| Frontend | https://bookflow.h6cy6knypg.workers.dev |
| Backend | https://bookflow-api-ohio.onrender.com |
| Database | Neon PostgreSQL (pooler) |

## Credenciales

| Campo | Valor |
|-------|-------|
| Email | `admin@bookflow.com` |
| Contraseña | `Admin123` |

---

## Primer Setup - Crear usuario Admin

Ve al **SQL Editor** de Neon y ejecuta el siguiente SQL completo:

```sql
-- =============================================
-- BookFlow: Setup inicial de base de datos
-- =============================================

-- 1. Limpiar datos existentes (si existieran)
DELETE FROM users WHERE email = 'admin@bookflow.com';
DELETE FROM companies WHERE business_name = 'BookFlow Demo';

-- 2. Crear empresa
WITH new_company AS (
  INSERT INTO companies (business_name, document_number, document_type, email, phone, address, status)
  VALUES ('BookFlow Demo', '123456789', 'NIT', 'admin@bookflow.com', '+1234567890', '123 Main St', 'ACTIVE')
  RETURNING id
)
-- 3. Crear usuario admin (contraseña: Admin123)
INSERT INTO users (company_id, email, password, full_name, role_id, status)
SELECT id, 'admin@bookflow.com', '$2b$10$7QodKYcWWnD4IUNfUnYUtOGz/gBQO0R8m3QqbltPckOTMLHkc300G', 'Administrador', 2, 'ACTIVE'
FROM new_company;

-- 4. Verificar que se creó correctamente
SELECT u.id, u.email, u.full_name, r.name as role, c.business_name
FROM users u
JOIN roles r ON u.role_id = r.id
JOIN companies c ON u.company_id = c.id
WHERE u.email = 'admin@bookflow.com';
```

### Resultado esperado del SELECT final:

| id | email | full_name | role | business_name |
|----|-------|-----------|------|---------------|
| 1 | admin@bookflow.com | Administrador | ADMIN | BookFlow Demo |

---

## Verificar datos

Si algo sale mal, ejecuta estos queries para diagnosticar:

```sql
-- Ver todas las empresas
SELECT * FROM companies;

-- Ver todos los usuarios
SELECT * FROM users;

-- Ver todos los roles
SELECT * FROM roles;

-- Ver permisos del ADMIN (role_id = 2)
SELECT rp.module FROM role_permissions rp WHERE rp.role_id = 2;
```

---

## Variables de Entorno en Render

| Variable | Valor |
|----------|-------|
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `DB_URL` | `jdbc:postgresql://<host-de-neon>/neondb?sslmode=require` |
| `DB_USERNAME` | Usuario de Neon |
| `DB_PASSWORD` | Contraseña de Neon (configurar solo en el panel de Render) |
| `JWT_SECRET` | Cadena aleatoria de al menos 32 caracteres, por ejemplo `openssl rand -base64 48` |

> Nunca escribas estos valores en el repositorio. En `render.yaml` están marcados con `sync: false`, así que se configuran desde el panel de Render.
| `CORS_ORIGINS` | `https://bookflow.h6cy6knypg.workers.dev,http://localhost:5173` |

---

## Variables de Entorno en Cloudflare Pages

| Variable | Valor |
|----------|-------|
| `API_ORIGIN` (variable del Worker, opcional) | `https://bookflow-api-ohio.onrender.com` |
| `PROXY_SHARED_SECRET` (secreto del Worker, opcional) | el mismo valor que en Render |

El frontend ya no llama a Render directo: el Worker (`frontend/worker/index.js`,
configurado en `frontend/wrangler.jsonc`) sirve la app y reenvía `/api/*` a Render.
Así la sesión viaja en una cookie HttpOnly de primera parte. `VITE_API_URL` ya no se usa.
