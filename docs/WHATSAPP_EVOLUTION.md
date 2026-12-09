# WhatsApp directo con Evolution API (API no oficial)

Cada negocio vincula **su propio número de WhatsApp** escaneando un código QR desde
**Configuración → WhatsApp**, igual que cuando abres WhatsApp Web. Desde ese número Bookflow:

- **Confirma** la cita nueva al cliente, y le avisa si **cambia de hora** o se **cancela**.
- Envía el **recordatorio** al **cliente** y al **profesional asignado** (N horas antes, el negocio lo elige).
- Responde con el **bot de reservas por menús** (agendar, ver y cancelar citas) sin IA y sin costo.

No usa Meta, plantillas ni n8n. El costo es $0 (solo el servidor gratis de Google Cloud).

```
                            sendText / QR (apikey)
 Bookflow API (Render) ──────────────────────────────► Evolution API (VM) ──► WhatsApp ──► cliente / profesional
        ▲                                                   │
        └─────── webhook /api/v1/webhooks/whatsapp/{token} ◄┘ ◄──────────── mensajes del cliente
```

## ⚠️ Riesgo de bloqueo: usa un número exclusivo del negocio

Evolution API usa WhatsApp Web por debajo (no es la API oficial de Meta). WhatsApp puede
**bloquear el número** si detecta envíos masivos o muchos reportes de spam. Para reducir el riesgo:

- Usa un **número dedicado al negocio** (una SIM aparte), nunca el WhatsApp personal.
- Si usas WhatsApp Business en ese teléfono, mejor; deja el teléfono con internet de vez en cuando.
- Bookflow solo envía mensajes a clientes con cita (nada de campañas) y espera 1,5 s entre
  recordatorios (`WHATSAPP_SEND_DELAY_MS`).
- El bot responde **a cualquiera que escriba** a ese número: otra razón para no usar el personal.
  Se puede apagar en Configuración → Avisos → *Bot de reservas*.

## Paso a paso

### 1. Servidor (la misma VM gratis de Google Cloud)

Sigue los pasos 1 a 5 de *Servidor de n8n* en [`N8N_WHATSAPP.md`](N8N_WHATSAPP.md) para crear
la VM e2-micro e instalar Docker. Crea un registro DNS `wa.tudominio.com` hacia la IP de la VM
(o usa `wa.<ip-con-guiones>.sslip.io`). Luego:

```bash
cd bookflow/deploy/n8n
cp .env.example .env && nano .env
#   EVOLUTION_DOMAIN       wa.tudominio.com
#   EVOLUTION_API_KEY      openssl rand -hex 32
#   EVOLUTION_DB_PASSWORD  openssl rand -hex 16
#   BOOKFLOW_API_URL       https://bookflow-api.onrender.com   (tu URL de Render, sin / final)
#   WHATSAPP_WEBHOOK_TOKEN openssl rand -hex 24
docker compose up -d                 # Evolution + su Postgres + Caddy (HTTPS)
# docker compose --profile n8n up -d # si además quieres n8n
```

Comprueba con `curl https://wa.tudominio.com` (responde un JSON de bienvenida de Evolution).

### 2. Render (backend)

En **Render → bookflow-api → Environment** define:

| Variable | Valor |
|---|---|
| `EVOLUTION_API_URL` | `https://wa.tudominio.com` |
| `EVOLUTION_API_KEY` | el mismo `EVOLUTION_API_KEY` del `.env` de la VM |
| `WHATSAPP_WEBHOOK_TOKEN` | el mismo `WHATSAPP_WEBHOOK_TOKEN` del `.env` de la VM |

Al guardar, Render reinicia y la migración `V25` crea las tablas nuevas.

Opcionales: `AUTOMATION_COUNTRY_CODE` (57), `AUTOMATION_TIMEZONE` (America/Bogota),
`EVOLUTION_INSTANCE_PREFIX` (bookflow), `WHATSAPP_SEND_DELAY_MS` (1500).

> En el plan gratis de Render el backend se duerme tras 15 min sin tráfico. Mientras duerme no
> salen recordatorios y el primer mensaje al bot tarda ~1 minuto en responder. Para uso real
> conviene un plan pago o un ping periódico a `/actuator/health/liveness`.

### 3. Cada negocio: Configuración del negocio

Un usuario **Administrador** entra a **Administración → Configuración**:

1. **Datos del negocio**: nombre, teléfono, WhatsApp de contacto, correo, dirección (sale en
   los mensajes), horario, descripción y logo (PNG/JPG/WEBP, máx. 300 KB).
2. **WhatsApp → Conectar WhatsApp**: aparece el QR. En el teléfono: WhatsApp → *Dispositivos
   vinculados* → *Vincular un dispositivo*. La pantalla se actualiza sola a **Conectado**.
3. **Probar**: envía un mensaje de prueba a cualquier número.
4. **Avisos automáticos**: interruptor general, confirmación, cambios, cancelaciones,
   recordatorio al cliente, recordatorio al profesional, horas de anticipación y bot.

Para que el profesional reciba su recordatorio, su ficha en **Empleados** debe tener teléfono.

## Detalles técnicos

- **Proveedor intercambiable**: el backend usa la interfaz `WhatsappProvider`
  (`automation/whatsapp`). Evolution es la implementación actual; para pasar a WAHA o a la
  Cloud API oficial se agrega otra implementación sin tocar avisos, bot ni pantalla.
- **Una instancia por negocio**: `bookflow-{companyId}`. La configuración siempre se toma de la
  empresa del usuario que inició sesión (`/api/v1/settings/**`, sin id en la URL).
- **Webhook entrante**: `POST /api/v1/webhooks/whatsapp/{token}` con cadena de seguridad propia;
  sin el token correcto responde 404. Ignora mensajes propios, grupos, estados y mensajes de
  más de 5 minutos (la sincronización al vincular). Si WhatsApp manda un id anónimo (`@lid`)
  usa el número real que agrega Evolution.
- **Menús como texto numerado**: con la API no oficial los botones no son confiables, así que
  el bot muestra `1. Agendar cita`, `2. Mis citas`... y el cliente responde con el número.
- **Recordatorios**: cada 15 min se buscan citas que empiezan dentro de las próximas N horas
  (N por negocio). Se marca `reminder_sent_at` si salió al menos un mensaje; si la cita se
  reprograma, el recordatorio se vuelve a enviar.
- Si también está configurado n8n (`AUTOMATION_WEBHOOK_URL`) y el negocio tiene la integración
  n8n activa, los eventos siguen llegando a n8n como antes.

## Endpoints nuevos

| Método | Ruta | Uso |
|---|---|---|
| GET/PUT | `/api/v1/settings/business` | Datos del negocio (PUT solo administradores) |
| GET/PUT | `/api/v1/settings/whatsapp` | Preferencias de avisos |
| POST | `/api/v1/settings/whatsapp/connect` | Crea la sesión y devuelve el QR |
| GET | `/api/v1/settings/whatsapp/status` | Estado real de la conexión |
| POST | `/api/v1/settings/whatsapp/disconnect` | Cierra la sesión |
| POST | `/api/v1/settings/whatsapp/test` | Mensaje de prueba `{ "phone": "300..." }` |
| POST | `/api/v1/webhooks/whatsapp/{token}` | Webhook global de Evolution (público con token) |
