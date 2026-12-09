# Backend en Render (plan gratis) siempre despierto

El backend corre en Render con el plan Free, definido en `render.yaml`. La base de datos
está en Neon y el frontend en Cloudflare.

```
cron-job.org / GitHub Actions ──ping cada 10 min──> /actuator/health/liveness
Cloudflare (frontend) ──HTTPS──> Render (bookflow-api) ──> Neon (Postgres)
```

## Por qué hace falta un ping

Render apaga los servicios Free tras **15 minutos sin tráfico**, y despertarlos tarda
alrededor de **un minuto**. Un ping cada 10 minutos lo mantiene encendido.

Límites a tener en cuenta (diciembre 2026):

- Render da **750 horas Free por workspace al mes**. Un servicio encendido todo el mes usa
  unas 744, así que solo cabe **un** servicio Free siempre despierto por workspace. Si se
  acaban, Render suspende todos los servicios Free hasta el mes siguiente.
- Render pide no usar el plan Free para producción y puede reiniciar el servicio cuando quiera.
- Neon (plan Free) da **100 horas de cómputo (CU-hours) al mes** y se suspende tras 5 minutos
  sin consultas. Encendido 24/7 gastaría unas 186, así que se cortaría a mitad de mes.
  Por eso:
  - el ping va a `/actuator/health/liveness`, que **no consulta la base**;
  - el *health check* de Render usa la misma ruta;
  - el pool de conexiones (`application-prod.yml`) no deja conexiones abiertas
    (`minimum-idle: 0`, `idle-timeout: 60s`), para que Neon pueda dormirse.
  - `/actuator/health` sí consulta la base: úsalo para revisar a mano, no para el ping.
- Con la integración de WhatsApp activa, el backend revisa recordatorios cada 15 minutos y eso
  despierta a Neon unos 5 minutos cada vez: unas 60 CU-hours al mes, más el uso real de la app.
  Cabe en las 100 gratis, pero vigila el consumo en el panel de Neon. Si se acerca al límite,
  sube `AUTOMATION_REMINDER_CHECK_INTERVAL_MS` (por ejemplo a 1800000, cada 30 min).

## Configurar el ping (una sola vez)

### Principal: cron-job.org (gratis, cada 10 minutos)

1. Crea una cuenta en <https://cron-job.org>.
2. **Create cronjob**:
   - URL: `https://<tu-servicio>.onrender.com/actuator/health/liveness`
   - Schedule: *Every 10 minutes*.
   - En *Advanced*, timeout de 30 s o más (si el servicio estaba dormido tarda en responder).
   - Activa las notificaciones de fallo por correo si quieres enterarte cuando la API caiga.
3. Guarda y revisa en el historial que responde `200` con `{"status":"UP"}`.

### Respaldo: GitHub Actions

El workflow `.github/workflows/keep-alive.yml` hace el mismo ping cada 10 minutos.
GitHub puede retrasar los cron varios minutos, por eso es el respaldo y no el principal.

1. **Settings → Secrets and variables → Actions → Variables → New repository variable**:
   `BACKEND_URL` = `https://<tu-servicio>.onrender.com`.
2. **Actions → Keep-alive → Run workflow** para probarlo.

> GitHub desactiva los workflows programados de un repositorio público tras 60 días sin
> commits. Si pasa, GitHub avisa por correo y basta con reactivarlo en la pestaña Actions.

## Cambios en Render

Si el servicio se creó desde el Blueprint (`render.yaml`), Render aplica los cambios al
sincronizar. Si se creó a mano en el panel, cambia en **bookflow-api → Settings**:

- **Health Check Path**: `/actuator/health/liveness`.

Las variables `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` y `JWT_SECRET` se ponen en
**Environment** (no van en el repositorio). Las de n8n (`AUTOMATION_WEBHOOK_URL`,
`AUTOMATION_WEBHOOK_SECRET`) se explican en `docs/N8N_WHATSAPP.md`.

## Comprobar

```bash
curl https://<tu-servicio>.onrender.com/actuator/health/liveness   # {"status":"UP"}
curl https://<tu-servicio>.onrender.com/actuator/health            # incluye la base
```
