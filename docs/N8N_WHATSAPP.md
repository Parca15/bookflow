# n8n + WhatsApp: notificaciones y agendamiento de citas

Esta integración hace dos cosas:

1. **Notifica al cliente por WhatsApp** cuando su cita se crea, se reprograma o se cancela, y le envía un **recordatorio** antes de la cita.
2. **Deja agendar, consultar y cancelar citas desde WhatsApp** con un bot de **menús (sin IA, costo $0)**: el cliente toca botones y listas (servicio, profesional, día, hora), Bookflow consulta la base de datos para ofrecer solo horarios libres y la cita queda en la app.

Hay además un bot opcional con IA (Claude) en `bookflow-bot-whatsapp-ia.json`, por si más adelante se quiere conversación libre.

```
                 eventos de citas (X-Bookflow-Token)
 Bookflow API ───────────────────────────────────────► n8n ─► WhatsApp Cloud API ─► cliente
      ▲                                                 │
      │  API con X-Api-Key (una key por negocio)        │  mensaje entrante (webhook de Meta)
      └─────────────────────────────────────────────────┘◄──────────────────────────── cliente
```

Todo corre en el mismo VM de Oracle Cloud (ver `docs/DEPLOY_ORACLE.md`). n8n habla con el backend por la red interna de Docker (`http://backend:8080`), así que la API de integración no se publica en internet.

## Qué proveedor de WhatsApp usar

| Opción | Costo | Riesgo | Veredicto |
|---|---|---|---|
| **WhatsApp Cloud API (Meta, oficial)** | Gratis responder dentro de las 24 h desde el último mensaje del cliente. Las plantillas de *utilidad* (confirmación, recordatorio) se cobran por mensaje si se envían fuera de esa ventana. | Ninguno: es la vía oficial. | **Recomendado.** |
| Twilio / 360dialog / otros BSP | Lo mismo que Meta más un recargo por mensaje o una mensualidad. | Ninguno. | Solo si quieres soporte o un panel extra. |
| Evolution API, WAHA, Baileys (no oficiales) | Gratis. | Usan WhatsApp Web por detrás; Meta puede **bloquear el número**. | No para un negocio real. |

Precios actuales por país (Colombia tiene su propia tarifa en COP): <https://developers.facebook.com/docs/whatsapp/pricing>. Las respuestas del bot son gratis porque siempre van dentro de la ventana de 24 h que abre el cliente al escribir.

## Lo que se agregó al backend

- **Tabla `company_integrations`** (migración `V23`): por empresa guarda si la integración está activa, el hash SHA-256 de la API key y el *Phone Number ID* de WhatsApp del negocio. También agrega a `appointments` las columnas `source` (`APP` o `WHATSAPP`) y `reminder_sent_at`.
- **Eventos de citas**: un listener JPA detecta creación, reprogramación, cancelación y finalización, y después del commit envía un POST a `AUTOMATION_WEBHOOK_URL` con la cabecera `X-Bookflow-Token`. Cambios de cupón, notas o la marca de recordatorio no generan eventos.
- **Recordatorios**: cada 15 min el backend busca citas programadas que empiezan en las próximas `AUTOMATION_REMINDER_HOURS` horas (24 por defecto) y envía `appointment.reminder` una sola vez. Si la cita se reprograma, el recordatorio se vuelve a enviar.
- **API para n8n** en `/api/v1/integrations/n8n/**`, autenticada con `X-Api-Key`. La key identifica a una sola empresa, así que n8n no puede ver ni tocar datos de otro negocio.
- **Configuración por empresa** (solo `ADMIN`/`SUPER_ADMIN`) en `/api/v1/companies/{companyId}/integrations/n8n`.
- **Bot por menús** (`POST /api/v1/integrations/n8n/chat`): la lógica de la conversación vive en el backend (`WhatsappMenuBotService`) y el paso en que va cada cliente se guarda en la tabla `whatsapp_sessions` (expira a los 30 min). n8n solo reenvía el mensaje y manda la respuesta.

### Cómo se ve el bot por menús

```
Cliente: hola
Bot:     ¡Hola Mario! Bienvenido a Barbería Uno. ¿Qué quieres hacer?
         [Agendar cita] [Mis citas] [Cancelar cita]
Cliente: (toca Agendar cita)
Bot:     ¿Qué servicio quieres?          [Ver servicios ▸ Barba $15.000 · 20 min / Corte $25.000 · 30 min]
Bot:     ¿Con quién quieres tu cita?     [Me da igual / Ana / Carlos]
Bot:     ¿Qué día te queda bien?         [Hoy / Mañana / Vie 11 dic ...]  (solo días con cupo, próximos 14)
Bot:     Horarios libres el jueves 10:   [8:00 a. m. / 8:30 a. m. / ... / Más horarios]
Bot:     ¿A nombre de quién?             [Usar Mario]   (solo si es cliente nuevo)
Bot:     Revisa tu cita: Corte, jueves 10 a las 8:00 a. m. con Ana   [Confirmar] [Cancelar]
Bot:     ✅ ¡Cita agendada!
```

El cliente también puede escribir el número de la opción, "sí"/"no", o "menu" para volver al inicio. Si alguien ocupa el horario mientras el cliente confirma, el bot lo avisa y vuelve a mostrar horas libres.

### Variables de entorno del backend

| Variable | Ejemplo | Para qué |
|---|---|---|
| `AUTOMATION_WEBHOOK_URL` | `http://n8n:5678/webhook/bookflow-events` | A dónde se envían los eventos. Vacía = no se envía nada. |
| `AUTOMATION_WEBHOOK_SECRET` | `openssl rand -hex 24` | Valor de la cabecera `X-Bookflow-Token`. Sin él no se envían eventos. |
| `AUTOMATION_TIMEZONE` | `America/Bogota` | Zona horaria del negocio (el VM corre en UTC). |
| `AUTOMATION_COUNTRY_CODE` | `57` | Se antepone a celulares de 10 dígitos guardados sin indicativo. |
| `AUTOMATION_REMINDER_HOURS` | `24` | Horas de anticipación del recordatorio. |

### Evento que recibe n8n

```json
{
  "event": "appointment.created",          // .rescheduled | .cancelled | .completed | .reminder
  "eventId": "6f1c…",
  "occurredAt": "2026-12-09T10:57:34-05:00",
  "company": { "id": 1, "name": "Barbería Uno", "phone": "3000000001", "whatsappPhoneNumberId": "1234…" },
  "appointment": {
    "id": 12, "date": "2026-12-10", "startTime": "16:00:00", "endTime": "16:50:00",
    "status": "SCHEDULED", "source": "APP", "notes": null,
    "client":   { "id": 1, "name": "Pedro Pérez", "phone": "300 123 4567", "whatsapp": "573001234567" },
    "employee": { "id": 2, "name": "Ana" },
    "services": [ { "name": "Corte", "price": 25000.00, "durationMinutes": 30 } ],
    "totalPrice": 25000.00
  }
}
```

### API para n8n (`X-Api-Key: bf_live_…`)

| Método y ruta | Qué hace |
|---|---|
| `GET /context` | Negocio, fecha y hora actual, servicios y profesionales activos. |
| `GET /availability?date=AAAA-MM-DD&catalogIds=1,2[&employeeId=3][&stepMinutes=30]` | Horarios libres según el horario de cada profesional y sus citas. No ofrece horas que empiecen en menos de 30 min. |
| `GET /clients/by-phone?phone=…` | Busca el cliente por teléfono (en cualquier formato). |
| `POST /appointments` | `{phone, name, catalogIds, date, startTime, employeeId?, notes?}`. Crea el cliente si no existe y la cita con todas las validaciones normales. Sin `employeeId` elige un profesional libre a esa hora. |
| `GET /appointments?phone=…` | Próximas citas programadas de ese cliente. |
| `POST /appointments/{id}/cancel` | `{phone}`. Solo cancela si la cita es de ese teléfono. |
| `POST /chat` | `{phone, name, text, selectionId}`. Bot por menús: devuelve `{messages: [...]}` con mensajes `text`, `buttons` o `list` que n8n convierte al formato de WhatsApp. |

## Paso a paso para dejarlo funcionando

### 1. Meta / WhatsApp Cloud API

1. Entra a <https://developers.facebook.com/apps>, crea una app de tipo **Business** y agrega el producto **WhatsApp**. Esto crea (o te pide) un portafolio de Meta Business y una cuenta de WhatsApp Business (WABA).
2. En **WhatsApp > API Setup** agrega el número del negocio y verifícalo por SMS o llamada. Ese número **no puede estar usándose en la app de WhatsApp**; si lo está, primero hay que borrar esa cuenta. Para probar puedes usar el número de prueba que da Meta.
3. Copia el **Phone Number ID** (no es el teléfono, es un número largo).
4. Crea un **token permanente**: en Meta Business Suite > Configuración del negocio > Usuarios del sistema, crea un usuario de sistema administrador, asígnale la app y la WABA, y genera un token con los permisos `whatsapp_business_messaging` y `whatsapp_business_management`. El token temporal de la página de API Setup vence en 24 h.
5. Crea las plantillas en **WhatsApp Manager > Plantillas de mensajes**, categoría **Utilidad**, idioma **Español (es)**, con estos nombres y 5 variables:

   | Nombre | Texto sugerido |
   |---|---|
   | `bookflow_cita_confirmada` | Hola {{1}}, tu cita en {{2}} quedó confirmada para el {{3}} a las {{4}} ({{5}}). Si necesitas cambiarla, responde a este mensaje. |
   | `bookflow_cita_recordatorio` | Hola {{1}}, te recordamos tu cita en {{2}} el {{3}} a las {{4}} ({{5}}). ¡Te esperamos! |
   | `bookflow_cita_reprogramada` | Hola {{1}}, tu cita en {{2}} se movió al {{3}} a las {{4}} ({{5}}). |
   | `bookflow_cita_cancelada` | Hola {{1}}, tu cita en {{2}} del {{3}} a las {{4}} ({{5}}) fue cancelada. Escríbenos si quieres agendar otra. |

   Las variables son: {{1}} cliente, {{2}} negocio, {{3}} fecha ("jueves, 10 de diciembre"), {{4}} hora ("4:00 p. m."), {{5}} servicios. La aprobación suele tardar minutos u horas. Si cambias nombres o idioma, ajústalos en el nodo **Preparar plantilla**.
6. Configura el webhook después del paso 3 de n8n (necesitas la URL pública).

### 2. Servidor (VM de Oracle)

1. Crea un registro DNS tipo A `n8n.tudominio.com` hacia la IP pública del VM.
2. Agrega a `deploy/oracle/.env` las variables de [`deploy/n8n/n8n.env.example`](../deploy/n8n/n8n.env.example).
3. Desde `deploy/oracle/`:
   ```bash
   docker compose -f docker-compose.yml -f ../n8n/docker-compose.n8n.yml up -d --build
   ```
   Esto agrega el contenedor `bookflow-n8n`, publica n8n con HTTPS en `N8N_DOMAIN` y le pasa al backend la URL interna del webhook. La migración `V23` corre sola al arrancar el backend.
4. Abre `https://n8n.tudominio.com` y crea la cuenta de dueño de n8n.

### 3. Bookflow: activar la integración del negocio

Con el token JWT de un administrador del negocio (por ahora no hay pantalla; se hace por API o Swagger):

```bash
API=https://api.tudominio.com/api/v1
# activar y guardar el Phone Number ID de WhatsApp
curl -X PUT "$API/companies/1/integrations/n8n" -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"enabled": true, "whatsappPhoneNumberId": "1234567890"}'
# generar la API key (se muestra UNA sola vez; volver a llamarlo la rota)
curl -X POST "$API/companies/1/integrations/n8n/api-key" -H "Authorization: Bearer $TOKEN"
```

### 4. n8n: credenciales y workflows

1. **Credentials > New**:
   - *Header Auth* llamada **Bookflow webhook**: nombre `X-Bookflow-Token`, valor = `AUTOMATION_WEBHOOK_SECRET`.
   - *Header Auth* llamada **WhatsApp Cloud API**: nombre `Authorization`, valor `Bearer <token permanente de Meta>`.
   - (Solo si usas el bot con IA) *Anthropic* llamada **Anthropic**: tu API key de <https://console.anthropic.com>.
2. **Workflows > Import from file**: importa `bookflow-notificaciones.json` y `bookflow-bot-whatsapp.json` (bot por menús) de [`deploy/n8n/workflows/`](../deploy/n8n/workflows/). Si n8n lo pide, vuelve a elegir la credencial en cada nodo que la use.
3. En **Bookflow - Bot de WhatsApp por menús**:
   - Nodo **Extraer mensaje**: llena `TENANTS` con `'<Phone Number ID>': { apiKey: '<API key de Bookflow>' }` (una línea por negocio).
   - Nodo **¿Token correcto?**: cambia `CAMBIA_ESTE_TOKEN_DE_VERIFICACION` por una palabra secreta tuya.
4. Publica (activa) los dos workflows. No actives el bot por menús y el de IA a la vez para el mismo número: Meta envía los mensajes a una sola URL.
5. En Meta, **WhatsApp > Configuration > Webhook**: URL `https://n8n.tudominio.com/webhook/whatsapp`, token de verificación = la palabra del paso 3, y suscríbete al campo **messages**.

### 5. Probar

- Crea una cita en la app para un cliente con tu celular: te llega la plantilla de confirmación.
- Escríbele "hola" al número del negocio, toca **Agendar cita** y sigue los menús: la cita aparece en el calendario de Bookflow con la nota "Agendada por WhatsApp".
- Las ejecuciones de cada workflow se ven en n8n > Executions.

## Costos aproximados

- **n8n**: gratis (self-hosted en el mismo VM Always Free).
- **WhatsApp**: respuestas del bot gratis; plantillas de utilidad con la tarifa de Meta para Colombia, y gratis si el cliente escribió en las últimas 24 h.
- **Bot por menús**: $0, no usa IA.
- **Bot con IA (opcional)**: usa `claude-opus-5-5` y se paga por uso en Anthropic. Se puede cambiar el nodo **Claude** por otro modelo (por ejemplo `claude-haiku-5-5`, o DeepSeek/Qwen/OpenRouter, que n8n también trae).

## Límites conocidos

- El bot por menús muestra hasta 10 servicios y 9 profesionales (límite de filas de las listas de WhatsApp) y agenda un servicio por cita.
- En el bot con IA, la memoria (*Simple Memory*) vive en el proceso de n8n: si n8n se reinicia, olvida conversaciones a medias.
- El bot no valida la firma `X-Hub-Signature-256` de Meta. La URL es difícil de adivinar y solo responde a números configurados en `TENANTS`, pero si se quiere blindar se puede agregar esa verificación.
- La cancelación desde el bot también dispara la plantilla `bookflow_cita_cancelada` (el cliente recibe la confirmación por los dos lados).
- Aún no hay pantalla en el frontend para activar la integración y generar la key; se hace por API.
