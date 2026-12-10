export function fmt(amount) {
  return new Intl.NumberFormat('es-CO', {
    style: 'currency',
    currency: 'COP',
    minimumFractionDigits: 0,
  }).format(amount)
}

export function formatNumberWithDots(value) {
  if (!value && value !== 0) return ''
  const str = String(value).replace(/\D/g, '')
  if (!str) return ''
  return str.replace(/\B(?=(\d{3})+(?!\d))/g, '.')
}

export function parseFormattedNumber(formatted) {
  if (!formatted) return ''
  return formatted.replace(/\./g, '')
}

export function clientName(client) {
  if (!client) return 'Sin cliente'
  if (client.fullName) return client.fullName
  if (client.firstName || client.lastName) return `${client.firstName || ''} ${client.lastName || ''}`.trim()
  if (client.name) return client.name
  return 'Sin nombre'
}

// "16:00:00" -> "16:00". El backend envía las horas con segundos.
export function formatTime(timeStr) {
  if (!timeStr) return ''
  return String(timeStr).slice(0, 5)
}

// Nombre de un servicio dentro de una cita: el backend lo envía como serviceName.
export function serviceName(service) {
  if (!service) return ''
  return service.serviceName || service.catalogName || service.name || 'Servicio'
}

export function addMinutes(timeStr, minutes) {
  const [hours, mins] = timeStr.split(':').map(Number)
  const totalMins = hours * 60 + mins + minutes
  const h = Math.floor(totalMins / 60) % 24
  const m = totalMins % 60
  return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`
}

export const ROLE_LABELS = {
  SUPER_ADMIN: 'Super Admin',
  ADMIN: 'Administrador',
  MANAGER: 'Gerente',
  RECEPTIONIST: 'Recepcionista',
  EMPLOYEE: 'Empleado',
}

export const statusColors = {
  SCHEDULED: 'bg-blue-100 text-blue-700',
  COMPLETED: 'bg-green-100 text-green-700',
  CANCELLED: 'bg-red-100 text-red-700',
  ACTIVE: 'bg-green-100 text-green-700',
  INACTIVE: 'bg-red-100 text-red-700',
  OPEN: 'bg-green-100 text-green-700',
  CLOSED: 'bg-gray-100 text-gray-700',
}

// Solo los estados que puede tener una cita (para leyendas y filtros).
export const APPOINTMENT_STATUSES = ['SCHEDULED', 'COMPLETED', 'CANCELLED']

export const statusLabels = {
  SCHEDULED: 'Programada',
  COMPLETED: 'Completada',
  CANCELLED: 'Cancelada',
  ACTIVE: 'Activo',
  INACTIVE: 'Inactivo',
  OPEN: 'Abierta',
  CLOSED: 'Cerrada',
}

export const methodLabels = {
  CASH: 'Efectivo',
  CARD: 'Tarjeta',
  TRANSFER: 'Transferencia',
  OTHER: 'Otro',
}

export const methodColors = {
  CASH: 'bg-green-100 text-green-700',
  CARD: 'bg-blue-100 text-blue-700',
  TRANSFER: 'bg-purple-100 text-purple-700',
  OTHER: 'bg-gray-100 text-gray-700',
}

// Fecha local en formato YYYY-MM-DD. A diferencia de toISOString(), no salta al día
// siguiente por la noche en zonas horarias detrás de UTC (p. ej. Colombia, UTC-5).
export function toLocalISODate(date = new Date()) {
  const y = date.getFullYear()
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

// Normaliza texto para búsquedas: sin mayúsculas ni tildes ("José" ≈ "jose")
export function normalizeText(value) {
  return String(value ?? '')
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .toLowerCase()
    .trim()
}

// true si alguno de los campos contiene la búsqueda (ignora tildes y mayúsculas)
export function matchesSearch(query, ...fields) {
  const q = normalizeText(query)
  if (!q) return true
  return fields.some((f) => normalizeText(f).includes(q))
}
