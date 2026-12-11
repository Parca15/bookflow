import { useEffect, useRef, useState } from 'react'
import { useCachedServices } from '../services/useCachedServices'
import toast from 'react-hot-toast'
import {
  Settings,
  Building2,
  Upload,
  Trash2,
  MessageCircle,
  QrCode,
  Power,
  Send,
  Bell,
  AlertTriangle,
  CheckCircle2,
  Loader2,
} from 'lucide-react'
import { BentoCard } from '../components/BentoCard'
import useConfirm from '../hooks/useConfirm'
import { useAuth } from '../context/AuthContext'
import { settingsService } from '../services/settingsService'
import {
  EMPTY_BUSINESS,
  DEFAULT_WHATSAPP,
  STATUS_LABELS,
  validateLogoFile,
  toBusinessForm,
  toWhatsappForm,
  formatWhatsappNumber,
  errorMessage,
} from './settingsHelpers'

const POLL_MS = 3000
const QR_TIMEOUT_MS = 2 * 60 * 1000
const HOURS_OPTIONS = [1, 2, 3, 6, 12, 24, 48]

function Toggle({ label, hint, checked, onChange, disabled }) {
  return (
    <label className={`flex items-start justify-between gap-4 py-3 ${disabled ? 'opacity-50' : 'cursor-pointer'}`}>
      <span>
        <span className="font-medium block">{label}</span>
        {hint && <span className="text-sm text-apple-secondary">{hint}</span>}
      </span>
      <input
        type="checkbox"
        className="mt-1 w-5 h-5 accent-brand-500 shrink-0"
        checked={checked}
        disabled={disabled}
        onChange={(e) => onChange(e.target.checked)}
      />
    </label>
  )
}

function StatusBadge({ status }) {
  const styles = {
    CONNECTED: 'bg-mint-500/20 text-mint-600',
    CONNECTING: 'bg-accent-500/15 text-accent-600',
    DISCONNECTED: 'bg-apple-hover text-apple-secondary',
  }
  return (
    <span className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-sm font-medium ${styles[status] || styles.DISCONNECTED}`}>
      {status === 'CONNECTED' && <CheckCircle2 className="w-4 h-4" />}
      {status === 'CONNECTING' && <Loader2 className="w-4 h-4 animate-spin" />}
      {STATUS_LABELS[status] || STATUS_LABELS.DISCONNECTED}
    </span>
  )
}

export default function SettingsPage() {
  const { user } = useAuth()
  const cachedApi = useCachedServices()
  const [confirm, confirmDialog] = useConfirm()
  const isAdmin = user?.role === 'ADMIN' || user?.role === 'SUPER_ADMIN'

  const [loading, setLoading] = useState(true)
  const [business, setBusiness] = useState(EMPTY_BUSINESS)
  const [savingBusiness, setSavingBusiness] = useState(false)

  const [whatsapp, setWhatsapp] = useState(null)        // respuesta completa del backend
  const [prefs, setPrefs] = useState(DEFAULT_WHATSAPP)  // interruptores editables
  const [savingPrefs, setSavingPrefs] = useState(false)

  const [qr, setQr] = useState(null)                    // { qrBase64, pairingCode }
  const [connecting, setConnecting] = useState(false)
  const [testPhone, setTestPhone] = useState('')
  const [sendingTest, setSendingTest] = useState(false)

  const fileRef = useRef(null)
  const pollRef = useRef(null)
  const qrStartedRef = useRef(0)

  useEffect(() => {
    load()
    return stopPolling
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  const load = async () => {
    try {
      const [b, w] = await Promise.all([
        settingsService.getBusiness(),
        isAdmin ? settingsService.getWhatsapp() : Promise.resolve({ data: null }),
      ])
      setBusiness(toBusinessForm(b.data))
      if (w.data) {
        setWhatsapp(w.data)
        setPrefs(toWhatsappForm(w.data))
      }
    } catch (err) {
      toast.error(errorMessage(err, 'No se pudo cargar la configuración'))
    } finally {
      setLoading(false)
    }
  }

  // ---------------------------------------------------------------- negocio

  const setField = (key) => (e) => setBusiness((f) => ({ ...f, [key]: e.target.value }))

  const onLogoChange = (e) => {
    const file = e.target.files?.[0]
    e.target.value = ''
    const error = validateLogoFile(file)
    if (error) return toast.error(error)
    const reader = new FileReader()
    reader.onload = () => setBusiness((f) => ({ ...f, logoDataUrl: reader.result }))
    reader.onerror = () => toast.error('No se pudo leer la imagen')
    reader.readAsDataURL(file)
  }

  const saveBusiness = async (e) => {
    e.preventDefault()
    if (!business.businessName.trim()) return toast.error('El nombre del negocio es obligatorio')
    setSavingBusiness(true)
    try {
      const { data } = await settingsService.updateBusiness(business)
      // Calendario y facturas usan los datos de la empresa guardados en caché
      if (user?.companyId) cachedApi.invalidate('company', user.companyId)
      setBusiness(toBusinessForm(data))
      toast.success('Datos del negocio guardados')
    } catch (err) {
      toast.error(errorMessage(err, 'No se pudieron guardar los datos'))
    } finally {
      setSavingBusiness(false)
    }
  }

  // ---------------------------------------------------------------- whatsapp

  function stopPolling() {
    if (pollRef.current) {
      clearInterval(pollRef.current)
      pollRef.current = null
    }
  }

  const applyStatus = (data) => {
    setWhatsapp((w) => ({ ...(w || {}), status: data.status, connectedNumber: data.connectedNumber }))
  }

  const startPolling = () => {
    stopPolling()
    qrStartedRef.current = Date.now()
    pollRef.current = setInterval(async () => {
      if (Date.now() - qrStartedRef.current > QR_TIMEOUT_MS) {
        stopPolling()
        setQr(null)
        toast('El código QR venció. Toca "Conectar WhatsApp" para generar otro.')
        return
      }
      try {
        const { data } = await settingsService.whatsappStatus()
        applyStatus(data)
        if (data.status === 'CONNECTED') {
          stopPolling()
          setQr(null)
          toast.success('¡WhatsApp conectado!')
        }
      } catch {
        // Un fallo puntual no detiene la espera: se reintenta en el próximo ciclo.
      }
    }, POLL_MS)
  }

  const connect = async () => {
    setConnecting(true)
    try {
      const { data } = await settingsService.connectWhatsapp()
      applyStatus(data)
      setPrefs((p) => ({ ...p, enabled: true }))
      if (data.status === 'CONNECTED') {
        setQr(null)
        toast.success('WhatsApp ya está conectado')
      } else {
        setQr({ qrBase64: data.qrBase64, pairingCode: data.pairingCode })
        startPolling()
      }
    } catch (err) {
      toast.error(errorMessage(err, 'No se pudo iniciar la conexión'))
    } finally {
      setConnecting(false)
    }
  }

  const disconnect = async () => {
    const ok = await confirm({
      title: 'Desconectar WhatsApp',
      message: 'Se dejarán de enviar avisos y el bot no responderá hasta que vuelvas a escanear el QR.',
      confirmText: 'Desconectar',
      danger: true,
    })
    if (!ok) return
    try {
      const { data } = await settingsService.disconnectWhatsapp()
      stopPolling()
      setQr(null)
      applyStatus(data)
      toast.success('WhatsApp desconectado')
    } catch (err) {
      toast.error(errorMessage(err, 'No se pudo desconectar'))
    }
  }

  const sendTest = async (e) => {
    e.preventDefault()
    if (!testPhone.trim()) return toast.error('Escribe un número')
    setSendingTest(true)
    try {
      await settingsService.sendTest(testPhone)
      toast.success('Mensaje de prueba enviado')
    } catch (err) {
      toast.error(errorMessage(err, 'No se pudo enviar la prueba'))
    } finally {
      setSendingTest(false)
    }
  }

  const savePrefs = async () => {
    setSavingPrefs(true)
    try {
      const { data } = await settingsService.updateWhatsapp(prefs)
      setWhatsapp(data)
      setPrefs(toWhatsappForm(data))
      toast.success('Avisos guardados')
    } catch (err) {
      toast.error(errorMessage(err, 'No se pudieron guardar los avisos'))
    } finally {
      setSavingPrefs(false)
    }
  }

  const setPref = (key) => (value) => setPrefs((p) => ({ ...p, [key]: value }))

  if (loading) {
    return (
      <div className="flex items-center justify-center h-64">
        <div className="animate-spin w-8 h-8 border-2 border-brand-500 border-t-transparent rounded-full" />
      </div>
    )
  }

  const status = whatsapp?.status || 'DISCONNECTED'
  const serverReady = whatsapp?.serverConfigured

  return (
    <div>
      {confirmDialog}
      <div className="mb-8">
        <h1 className="text-3xl font-bold flex items-center gap-3">
          <Settings className="w-8 h-8 text-brand-500" />Configuración del negocio
        </h1>
        <p className="text-apple-secondary mt-1">
          Datos que ven tus clientes y la conexión de WhatsApp para avisos y reservas.
        </p>
      </div>

      <div className="grid grid-cols-1 xl:grid-cols-2 gap-4">
        {/* ---------------------------------------------------- Datos del negocio */}
        <BentoCard>
          <form onSubmit={saveBusiness} className="space-y-4">
            <h2 className="text-xl font-semibold flex items-center gap-2">
              <Building2 className="w-5 h-5 text-brand-500" />Datos del negocio
            </h2>

            <div className="flex items-center gap-4">
              <div className="w-20 h-20 rounded-2xl bg-apple-hover flex items-center justify-center overflow-hidden shrink-0">
                {business.logoDataUrl
                  ? <img src={business.logoDataUrl} alt="Logo del negocio" className="w-full h-full object-contain" />
                  : <Building2 className="w-8 h-8 text-apple-secondary" />}
              </div>
              <div className="flex flex-wrap gap-2">
                <input
                  ref={fileRef}
                  type="file"
                  accept="image/png,image/jpeg,image/webp"
                  className="hidden"
                  onChange={onLogoChange}
                  disabled={!isAdmin}
                />
                <button type="button" className="btn-secondary" onClick={() => fileRef.current?.click()} disabled={!isAdmin}>
                  <Upload className="w-4 h-4" />Subir logo
                </button>
                {business.logoDataUrl && isAdmin && (
                  <button type="button" className="btn-secondary" onClick={() => setBusiness((f) => ({ ...f, logoDataUrl: '' }))}>
                    <Trash2 className="w-4 h-4" />Quitar
                  </button>
                )}
                <p className="text-sm text-apple-secondary w-full">PNG, JPG o WEBP de máximo 300 KB.</p>
              </div>
            </div>

            <div>
              <label className="label" htmlFor="businessName">Nombre del negocio</label>
              <input id="businessName" className="input-field" value={business.businessName} onChange={setField('businessName')} maxLength={150} disabled={!isAdmin} />
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label className="label" htmlFor="phone">Teléfono</label>
                <input id="phone" className="input-field" value={business.phone} onChange={setField('phone')} maxLength={30} disabled={!isAdmin} />
              </div>
              <div>
                <label className="label" htmlFor="whatsappNumber">WhatsApp de contacto</label>
                <input id="whatsappNumber" className="input-field" value={business.whatsappNumber} onChange={setField('whatsappNumber')} maxLength={30} placeholder="300 123 4567" disabled={!isAdmin} />
              </div>
            </div>
            <div>
              <label className="label" htmlFor="email">Correo</label>
              <input id="email" type="email" className="input-field" value={business.email} onChange={setField('email')} maxLength={120} disabled={!isAdmin} />
            </div>
            <div>
              <label className="label" htmlFor="address">Dirección</label>
              <input id="address" className="input-field" value={business.address} onChange={setField('address')} maxLength={250} disabled={!isAdmin} />
              <p className="text-sm text-apple-secondary mt-1">Se incluye en las confirmaciones y recordatorios.</p>
            </div>
            <div>
              <label className="label" htmlFor="businessHours">Horario de atención</label>
              <textarea id="businessHours" rows={2} className="input-field" value={business.businessHours} onChange={setField('businessHours')} maxLength={500} placeholder="Lunes a sábado 8:00 a. m. – 7:00 p. m." disabled={!isAdmin} />
            </div>
            <div>
              <label className="label" htmlFor="description">Descripción</label>
              <textarea id="description" rows={2} className="input-field" value={business.description} onChange={setField('description')} maxLength={500} disabled={!isAdmin} />
            </div>
            <div>
              <label className="label" htmlFor="depositInstructions">Datos de pago del abono</label>
              <textarea id="depositInstructions" rows={2} className="input-field" value={business.depositInstructions} onChange={setField('depositInstructions')} maxLength={500} placeholder="Nequi 300 123 4567 a nombre de ..." disabled={!isAdmin} />
              <p className="text-sm text-apple-secondary mt-1">El bot de WhatsApp se los envía al cliente cuando agenda un servicio que exige abono.</p>
            </div>
            <div>
              <label className="label" htmlFor="depositCancelHours">Horas para pagar el abono</label>
              <input id="depositCancelHours" type="number" min={0} max={72} step={1} className="input-field sm:max-w-[10rem]" value={business.depositCancelHours} onChange={setField('depositCancelHours')} disabled={!isAdmin} />
              <p className="text-sm text-apple-secondary mt-1">Si una cita agendada por WhatsApp no tiene el abono registrado en este tiempo, se cancela sola y se libera el horario. Pon 0 para no cancelarlas nunca.</p>
            </div>

            {isAdmin && (
              <div className="flex justify-end">
                <button type="submit" className="btn-primary" disabled={savingBusiness}>
                  {savingBusiness ? 'Guardando...' : 'Guardar datos'}
                </button>
              </div>
            )}
          </form>
        </BentoCard>

        {isAdmin && (
          <div className="space-y-4">
            {/* ---------------------------------------------------- Conexión WhatsApp */}
            <BentoCard>
              <div className="space-y-4">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <h2 className="text-xl font-semibold flex items-center gap-2">
                    <MessageCircle className="w-5 h-5 text-brand-500" />WhatsApp
                  </h2>
                  <StatusBadge status={status} />
                </div>

                {!serverReady && (
                  <div className="flex gap-3 p-3 rounded-xl bg-accent-500/10 text-sm">
                    <AlertTriangle className="w-5 h-5 text-accent-600 shrink-0" />
                    <p>
                      El servidor de WhatsApp todavía no está configurado. Cuando el administrador del
                      sistema lo active, aquí podrás vincular tu número con un código QR.
                    </p>
                  </div>
                )}

                {status === 'CONNECTED' && whatsapp?.connectedNumber && (
                  <p>Número vinculado: <strong>{formatWhatsappNumber(whatsapp.connectedNumber)}</strong></p>
                )}

                {qr && status !== 'CONNECTED' && (
                  <div className="flex flex-col items-center gap-3 p-4 rounded-xl bg-white">
                    {qr.qrBase64
                      ? <img src={qr.qrBase64} alt="Código QR para vincular WhatsApp" className="w-64 h-64" />
                      : <p className="text-gray-700 text-center">Generando código QR...</p>}
                    <p className="text-sm text-gray-700 text-center">
                      En tu teléfono abre WhatsApp → <strong>Dispositivos vinculados</strong> →
                      {' '}<strong>Vincular un dispositivo</strong> y escanea este código.
                    </p>
                    {qr.pairingCode && (
                      <p className="text-sm text-gray-700">
                        Código para vincular sin cámara: <strong className="tracking-widest">{qr.pairingCode}</strong>
                      </p>
                    )}
                  </div>
                )}

                <div className="flex flex-wrap gap-2">
                  {status !== 'CONNECTED' && (
                    <button type="button" className="btn-primary" onClick={connect} disabled={!serverReady || connecting}>
                      <QrCode className="w-4 h-4" />
                      {connecting ? 'Generando QR...' : qr ? 'Generar otro QR' : 'Conectar WhatsApp'}
                    </button>
                  )}
                  {(status === 'CONNECTED' || status === 'CONNECTING') && (
                    <button type="button" className="btn-secondary" onClick={disconnect}>
                      <Power className="w-4 h-4" />Desconectar
                    </button>
                  )}
                </div>

                {status === 'CONNECTED' && (
                  <form onSubmit={sendTest} className="flex flex-wrap gap-2 items-end">
                    <div className="flex-1 min-w-[12rem]">
                      <label className="label" htmlFor="testPhone">Enviar mensaje de prueba a</label>
                      <input id="testPhone" className="input-field" value={testPhone} onChange={(e) => setTestPhone(e.target.value)} placeholder="300 123 4567" maxLength={30} />
                    </div>
                    <button type="submit" className="btn-secondary" disabled={sendingTest}>
                      <Send className="w-4 h-4" />{sendingTest ? 'Enviando...' : 'Probar'}
                    </button>
                  </form>
                )}

                <p className="text-sm text-apple-secondary">
                  Usa un número exclusivo del negocio, no tu WhatsApp personal: esta conexión no es la
                  API oficial de Meta y un envío masivo podría hacer que WhatsApp bloquee el número.
                </p>
              </div>
            </BentoCard>

            {/* ---------------------------------------------------- Avisos */}
            <BentoCard>
              <h2 className="text-xl font-semibold flex items-center gap-2 mb-2">
                <Bell className="w-5 h-5 text-brand-500" />Avisos automáticos
              </h2>
              <div className="divide-y divide-[var(--apple-border)]">
                <Toggle label="Enviar avisos por WhatsApp" hint="Interruptor general de los mensajes automáticos." checked={prefs.enabled} onChange={setPref('enabled')} />
                <Toggle label="Confirmar citas nuevas al cliente" checked={prefs.notifyCreated} onChange={setPref('notifyCreated')} disabled={!prefs.enabled} />
                <Toggle label="Avisar cambios de horario" checked={prefs.notifyRescheduled} onChange={setPref('notifyRescheduled')} disabled={!prefs.enabled} />
                <Toggle label="Avisar cancelaciones" checked={prefs.notifyCancelled} onChange={setPref('notifyCancelled')} disabled={!prefs.enabled} />
                <Toggle label="Avisar al profesional de sus citas" hint="Le llega al empleado cuando le agendan, le cambian o le cancelan una cita (debe tener teléfono)." checked={prefs.notifyEmployee} onChange={setPref('notifyEmployee')} disabled={!prefs.enabled} />
                <Toggle label="Recordatorio al cliente" checked={prefs.remindClient} onChange={setPref('remindClient')} disabled={!prefs.enabled} />
                <Toggle label="Recordatorio al profesional" hint="Le llega al empleado asignado a la cita (debe tener teléfono)." checked={prefs.remindEmployee} onChange={setPref('remindEmployee')} disabled={!prefs.enabled} />
                <div className={`flex items-center justify-between gap-4 py-3 ${prefs.enabled ? '' : 'opacity-50'}`}>
                  <label className="font-medium" htmlFor="hoursBefore">Enviar recordatorio</label>
                  <select
                    id="hoursBefore"
                    className="input-field w-auto"
                    value={prefs.reminderHoursBefore}
                    onChange={(e) => setPref('reminderHoursBefore')(Number(e.target.value))}
                    disabled={!prefs.enabled}
                  >
                    {HOURS_OPTIONS.map((h) => (
                      <option key={h} value={h}>{h} {h === 1 ? 'hora' : 'horas'} antes</option>
                    ))}
                  </select>
                </div>
                <Toggle label="Bot de reservas" hint="Responde con menús para agendar, ver y cancelar citas por WhatsApp. Si escribe un empleado (con su teléfono registrado), le muestra sus citas de hoy, mañana y la semana." checked={prefs.botEnabled} onChange={setPref('botEnabled')} />
                <Toggle label="Pedir calificación después de la cita" hint="Al completar la cita, el bot le pide al cliente una nota del 1 al 5. Las ves en Reportes." checked={prefs.askRating} onChange={setPref('askRating')} disabled={!prefs.botEnabled} />
                <Toggle label="Avisar cuando escriben fuera de horario" hint="Según los horarios de los empleados: el bot dice que no hay nadie atendiendo y cuándo abren." checked={prefs.afterHoursNotice} onChange={setPref('afterHoursNotice')} disabled={!prefs.botEnabled} />
              </div>
              <div className="flex justify-end mt-4">
                <button type="button" className="btn-primary" onClick={savePrefs} disabled={savingPrefs}>
                  {savingPrefs ? 'Guardando...' : 'Guardar avisos'}
                </button>
              </div>
            </BentoCard>
          </div>
        )}
      </div>
    </div>
  )
}
