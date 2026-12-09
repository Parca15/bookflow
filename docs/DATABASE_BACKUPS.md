# Copias de seguridad de la base de datos

BookFlow guarda su base PostgreSQL en Neon (plan gratuito). Este documento explica
qué protección da Neon por sí solo, cómo funcionan las copias automáticas que
agrega el workflow `.github/workflows/db-backup.yml` y cómo restaurar.

## Qué cubre Neon gratis y qué no

El plan Free de Neon incluye *instant restore* y *Time Travel*, pero su
**ventana de historial es de 6 horas como máximo** (y limitada a 1 GB de historial).
Sirve para deshacer un error de hace un rato, por ejemplo un `DELETE` sin `WHERE`,
pero no protege contra:

- un error que se descubre al día siguiente;
- que se borre el proyecto o la rama de Neon, o se pierda el acceso a la cuenta;
- cambios en el plan gratuito de Neon.

Por eso hacemos además una copia diaria fuera de Neon.
Fuente: [Neon, History window](https://neon.com/docs/postgres/backup-restore/history-window).

## Cómo funcionan las copias automáticas

Todos los días a las **08:00 UTC (03:00 hora de Colombia)** GitHub Actions:

1. Instala `pg_dump` de la misma versión que el servidor de Neon.
2. Hace `pg_dump` en formato *custom* (comprimido).
3. **Verifica la copia** restaurándola en un Postgres temporal. Si no restaura,
   el workflow falla y GitHub te avisa por correo.
4. Escribe en el resumen de la ejecución cuántas filas tiene cada tabla.
5. **Cifra** el archivo con GPG (AES-256) usando `BACKUP_PASSPHRASE`.
   El repositorio es público, así que nada sale sin cifrar.
6. Lo sube a **Cloudflare R2** (10 GB gratis al mes, sin costo de descarga) junto
   con su checksum SHA-256.
7. Aplica la retención:
   - `daily/`: últimos **14 días**;
   - `monthly/`: la copia del día 1 de cada mes, durante **12 meses**.
   - Nunca borra la copia más reciente de cada carpeta.

También se puede lanzar a mano en **Actions → DB Backup → Run workflow**.

> GitHub desactiva los workflows programados de un repositorio público tras
> 60 días sin actividad en él. Si el repo queda quieto tanto tiempo, GitHub avisa por
> correo y basta con reactivarlo en la pestaña Actions.

## Configuración (una sola vez)

### 1. Cadena de conexión de Neon

En la consola de Neon → **Connect**, desactiva **Connection pooling** y copia la
cadena `postgresql://...`. `pg_dump` debe usar la conexión directa (host sin
`-pooler`), no la del pooler.

Lo ideal es usar un rol de solo lectura. En el SQL Editor de Neon:

```sql
CREATE ROLE bookflow_backup WITH LOGIN PASSWORD '<clave-larga>';
GRANT pg_read_all_data TO bookflow_backup;
```

y usar ese usuario en la cadena. Si Neon rechaza el `GRANT` o prefieres no crearlo, sirve el usuario actual (`neondb_owner`).

### 2. Bucket en Cloudflare R2

Usa la misma cuenta de Cloudflare donde está el frontend.

1. Panel de Cloudflare → **R2 Object Storage**. La primera vez pide activar R2 y puede pedir
   un medio de pago; no cobra mientras no pases de 10 GB al mes.
2. **Create bucket** → nombre `bookflow-backups`, clase *Standard*. Déjalo **privado**
   (sin dominio público ni `r2.dev`).
3. **R2 → Manage API tokens → Create API token**: permiso *Object Read & Write*,
   limitado al bucket `bookflow-backups`. Guarda el **Access Key ID** y el
   **Secret Access Key** (solo se muestra una vez).
4. El endpoint aparece en la misma pantalla:
   `https://<account_id>.r2.cloudflarestorage.com`. La región es siempre `auto`.

### 3. Secrets en GitHub

En **Settings → Secrets and variables → Actions → New repository secret**:

| Secret | Valor |
|---|---|
| `NEON_BACKUP_DATABASE_URL` | Cadena del paso 1, terminada en `?sslmode=require` |
| `BACKUP_PASSPHRASE` | Frase larga y aleatoria (p. ej. `openssl rand -base64 32`). **Guárdala también en tu gestor de contraseñas: sin ella las copias no se pueden abrir.** |
| `BACKUP_S3_ACCESS_KEY_ID` | *Access Key ID* del paso 2 |
| `BACKUP_S3_SECRET_ACCESS_KEY` | *Secret Access Key* del paso 2 |
| `BACKUP_S3_ENDPOINT` | Endpoint del paso 2 |
| `BACKUP_S3_REGION` | `auto` |
| `BACKUP_S3_BUCKET` | `bookflow-backups` |

### 4. Probar

**Actions → DB Backup → Run workflow**. Debe terminar en verde, mostrar la tabla de
filas en el resumen y dejar un archivo `daily/bookflow-<fecha>.dump.gpg` en el bucket.

## Restaurar

### Opción A: error de hace menos de 6 horas

Usa el *instant restore* de Neon: consola → **Backup & Restore**, elige el
momento y restaura. Es lo más rápido y no necesita las copias.

### Opción B: desde una copia diaria o mensual

Requisitos en tu máquina: `gpg`, `pg_restore` (de la misma versión de Postgres
que Neon o más nueva) y la CLI de AWS si vas a descargar del bucket.

1. **Crea una rama nueva en Neon** (consola → Branches → New branch) y copia su
   cadena de conexión directa. Así restauras sin tocar producción y puedes revisar
   los datos antes.
2. Ejecuta:

   ```bash
   export BACKUP_PASSPHRASE='...'
   export AWS_ACCESS_KEY_ID='...' AWS_SECRET_ACCESS_KEY='...'
   export AWS_DEFAULT_REGION='auto'
   export S3_ENDPOINT='https://<account_id>.r2.cloudflarestorage.com'

   # Ver qué copias hay
   aws s3 ls --endpoint-url "$S3_ENDPOINT" s3://bookflow-backups/daily/

   scripts/db/restore-backup.sh \
     s3://bookflow-backups/daily/bookflow-2026-12-09T080000Z.dump.gpg \
     'postgresql://<usuario>:<clave>@<host-de-la-rama>/neondb?sslmode=require'
   ```

   El script comprueba el checksum, descifra, muestra el contenido y pide escribir
   `RESTAURAR` antes de tocar la base. La restauración corre en una sola
   transacción: si algo falla, no queda a medias.
3. Revisa los datos en la rama. Si están bien, tienes dos caminos:
   - apuntar el backend a la rama (cambiar `DB_URL` y reiniciar), o
   - en Neon, marcar la rama como *default/primary*, o restaurar la rama principal
     desde ella.

También puedes descargar el archivo `.dump.gpg` desde el panel de R2 y
pasar la ruta local al script en lugar de `s3://...`.

### Restaurar en local (docker compose)

```bash
docker compose -f docker/docker-compose.yml up -d postgres
BACKUP_PASSPHRASE='...' scripts/db/restore-backup.sh ./bookflow-<fecha>.dump.gpg \
  'postgresql://bookflow:bookflow123@localhost:5432/bookflow'
```

## Ensayo recomendado

Una vez al mes, restaura la última copia mensual en una rama temporal de Neon o en
local y comprueba que la aplicación arranca contra ella. El workflow ya verifica
que cada copia restaura, pero el ensayo también confirma que la frase y las claves
que guardaste siguen funcionando.
