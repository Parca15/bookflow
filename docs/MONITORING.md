# Monitoreo y avisos de errores (gratis)

Todo llega a tu correo. Nada de esto cuesta dinero y la app funciona igual si todavía
no lo configuras: sin las claves, Sentry queda apagado y los workflows solo avisan.

| Qué falla | Quién se entera | Cómo te avisa |
|---|---|---|
| Error inesperado en la API (500) | Sentry (proyecto Spring Boot) | Correo por cada error nuevo |
| Error de JavaScript en el navegador | Sentry (proyecto React) | Correo por cada error nuevo |
| La API se cae o no responde | cron-job.org (el mismo ping del keep-alive) | Correo al fallar y al volver |
| El frontend no carga | cron-job.org (un segundo cronjob) | Correo al fallar y al volver |
| Falla un deploy del backend | Render | Correo de Render |
| Falla el build del frontend | GitHub Actions (`deploy-watch.yml`) | Issue «alerta» + correo de GitHub |
| Falla la copia de seguridad diaria | GitHub Actions (`alerts.yml`) | Issue «alerta» + correo de GitHub |
| Fallan los tests en `main` | GitHub Actions (`alerts.yml`) | Issue «alerta» + correo de GitHub |

Los issues de alerta se cierran solos cuando el mismo workflow vuelve a salir bien.

## 1. Sentry: errores del backend y del frontend

Plan **Developer** (gratis): 1 usuario y unos 5.000 errores al mes, de sobra para Bookflow.

1. Crea una cuenta en <https://sentry.io/signup/> (puedes entrar con GitHub).
2. Crea **dos proyectos**:
   - Plataforma **Spring Boot**, nombre `bookflow-api`.
   - Plataforma **React**, nombre `bookflow-web`.
   - En «Alert frequency» deja **Alert me on every new issue**: así te llega un correo
     la primera vez que aparece cada error (no uno por cada repetición).
3. Copia el **DSN** de cada proyecto (Settings > Projects > *proyecto* > Client Keys (DSN)).
   Tiene la forma `https://<clave>@o<número>.ingest.us.sentry.io/<número>`.
4. Backend: en Render, servicio `bookflow-api` > **Environment**, agrega
   `SENTRY_DSN` = DSN de `bookflow-api`. Render redespliega solo.
5. Frontend: en Cloudflare, Workers & Pages > `bookflow` > **Settings > Build >
   Variables and secrets**, agrega la variable de build `VITE_SENTRY_DSN` = DSN de
   `bookflow-web`. Luego **Retry build** (o haz cualquier push a `main`).

El DSN no es una contraseña: solo permite *enviar* errores a tu proyecto, por eso va en
el código del navegador. Aun así no lo subas al repositorio; así lo cambias sin un commit.

### Qué se envía y qué no

- **Backend:** solo los errores no controlados (los que hoy devuelven 500 y se registran
  con `log.error`), con su traza completa y el commit desplegado (`RENDER_GIT_COMMIT`).
  Los errores esperados (404, validación, login fallido, límite de intentos) no se envían.
- **Frontend:** errores de JavaScript, promesas sin `catch` y lo que atrapa el
  `ErrorBoundary` («Algo salió mal»), con el commit que construyó Cloudflare.
- **Nunca:** cookies, cabeceras, IP, cuerpo de las peticiones, ni el token de sesión.
  `frontend/src/monitoring.js` además borra cualquier `Bearer ...`, `token=...` o
  `password=...` que aparezca en un mensaje o una URL.
- Sin trazas de rendimiento ni grabación de sesiones, para no gastar la cuota.
- Sentry se descarga en segundo plano cuando la app ya cargó (unos 33 KB comprimidos),
  así que no hace más lento el primer render. La CSP (`frontend/public/_headers`) permite
  enviar a `*.ingest.sentry.io`, `*.ingest.us.sentry.io` y `*.ingest.de.sentry.io`.

Para probarlo: en la consola del navegador de la app en producción escribe
`setTimeout(() => { throw new Error('Prueba Sentry') })` y en un minuto debería aparecer
en `bookflow-web` y llegarte el correo.

## 2. Caídas: cron-job.org

Ya usas cron-job.org para el keep-alive (ver [DEPLOY_RENDER.md](DEPLOY_RENDER.md)).
El mismo servicio te avisa por correo si algo deja de responder.

1. Entra a <https://console.cron-job.org/jobs> y abre el cronjob del keep-alive
   (`/actuator/health/liveness`).
2. En **Notifications** activa:
   - **Execution of the cronjob fails** y, en «after», pon **2** fallos seguidos
     (así un despertar lento de Render no te manda un falso aviso).
   - **The cronjob succeeds after it failed before** (aviso de que volvió).
3. Crea un segundo cronjob para el frontend:
   - URL: `https://bookflow.h6cy6knypg.workers.dev` (o tu dominio).
   - Cada 30 minutos basta. Mismas notificaciones.

> UptimeRobot ya no sirve en su plan gratis: desde noviembre de 2024 solo permite uso
> personal no comercial. Si un día quieres una página de estado pública, StatusCake o
> Better Stack tienen planes gratis que sí permiten uso comercial.

## 3. Deploys fallidos del backend: Render

Render manda un correo cuando un build o deploy falla, cuando el servicio deja de estar
sano y cuando lo suspende por fallar al arrancar.

1. Render Dashboard > **Integrations > Notifications**.
2. Destino: **Email**. Default Service Notifications: **Only failure notifications**
   (o «All notifications»). No lo pongas en «None».

## 4. Build del frontend, copias y CI: GitHub

- `.github/workflows/deploy-watch.yml` corre con cada push a `main`: espera el check
  «Workers Builds» que Cloudflare pone en el commit, falla si el build de Cloudflare falló
  y luego comprueba que el frontend y la API respondan.
- `.github/workflows/alerts.yml` mira el resultado de **DB Backup**, **CI** (solo `main`)
  y **Deploy watch**. Si alguno falla abre un issue con la etiqueta `alerta`, asignado a
  ti; si vuelve a fallar lo comenta; cuando sale bien lo cierra.

Variables del repositorio (Settings > Secrets and variables > Actions > **Variables**):

| Variable | Valor |
|---|---|
| `BACKEND_URL` | `https://bookflow-api-ohio.onrender.com` (ya la usa el keep-alive) |
| `FRONTEND_URL` | `https://bookflow.h6cy6knypg.workers.dev` |

### Correos de GitHub

Para que esos issues te lleguen al correo:

1. En el repositorio, botón **Watch** > **All Activity** (o Custom > Issues).
2. En <https://github.com/settings/notifications>, en **Watching** y en **Participating**,
   marca **Email**.
3. En la misma página, **Actions** > marca **Email** y **Only notify for failed workflows**.
   Es un segundo aviso: GitHub ya te escribe cuando falla un workflow programado
   (como la copia de seguridad) que tú activaste.

## Probar los avisos

- **Copia de seguridad:** Actions > DB Backup > Run workflow con un secret mal puesto
  a propósito, o simplemente espera al próximo fallo real; el issue aparece en un minuto.
- **Sentry:** ver arriba.
- **Caídas:** en cron-job.org, «Test run» con una URL inexistente.
