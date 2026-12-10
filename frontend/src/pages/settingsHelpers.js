// Utilidades de la pantalla "Configuración del negocio".

export const MAX_LOGO_BYTES = 300 * 1024
export const LOGO_TYPES = ['image/png', 'image/jpeg', 'image/webp']

export const EMPTY_BUSINESS = {
  businessName: '',
  email: '',
  phone: '',
  whatsappNumber: '',
  address: '',
  businessHours: '',
  description: '',
  logoDataUrl: '',
  depositInstructions: '',
  depositCancelHours: '',
}

export const DEFAULT_WHATSAPP = {
  enabled: false,
  notifyCreated: true,
  notifyRescheduled: true,
  notifyCancelled: true,
  notifyEmployee: true,
  remindClient: true,
  remindEmployee: true,
  reminderHoursBefore: 24,
  botEnabled: true,
  askRating: true,
  afterHoursNotice: true,
}

/** Devuelve un mensaje de error o null si el archivo sirve como logo. */
export function validateLogoFile(file) {
  if (!file) return 'No se eligió ningún archivo'
  if (!LOGO_TYPES.includes(file.type)) return 'El logo debe ser PNG, JPG o WEBP'
  if (file.size > MAX_LOGO_BYTES) return 'El logo pesa más de 300 KB'
  return null
}

/** Copia solo los campos editables y cambia null por '' para los inputs. */
export function toBusinessForm(data) {
  const form = { ...EMPTY_BUSINESS }
  Object.keys(form).forEach((k) => { form[k] = data?.[k] ?? '' })
  return form
}

export function toWhatsappForm(data) {
  const form = { ...DEFAULT_WHATSAPP }
  Object.keys(form).forEach((k) => { if (data?.[k] !== undefined && data?.[k] !== null) form[k] = data[k] })
  return form
}

/** 573001234567 -> +57 300 123 4567 (solo para mostrar). */
export function formatWhatsappNumber(number) {
  if (!number) return ''
  const d = String(number).replace(/\D/g, '')
  if (d.length === 12 && d.startsWith('57')) {
    return `+57 ${d.slice(2, 5)} ${d.slice(5, 8)} ${d.slice(8)}`
  }
  return `+${d}`
}

export const STATUS_LABELS = {
  CONNECTED: 'Conectado',
  CONNECTING: 'Esperando que escanees el QR',
  DISCONNECTED: 'Desconectado',
}

export function errorMessage(err, fallback) {
  const data = err?.response?.data
  if (data?.errors && typeof data.errors === 'object') {
    const first = Object.values(data.errors)[0]
    if (first) return String(first)
  }
  return data?.message || fallback
}
