export { fmt, clientName, addMinutes, statusColors, statusLabels, methodLabels } from '../utils/format'

export const statusDots = {
  SCHEDULED: 'bg-blue-500',
  COMPLETED: 'bg-emerald-500',
  CANCELLED: 'bg-red-400',
}

export const PAYABLE = ['SCHEDULED', 'COMPLETED']

// true si ya llegó la hora de inicio de la cita (hora local del navegador).
export function hasStarted(apt, now = new Date()) {
  if (!apt?.appointmentDate || !apt?.startTime) return false
  const [y, m, d] = apt.appointmentDate.split('-').map(Number)
  const [h, min] = apt.startTime.slice(0, 5).split(':').map(Number)
  return new Date(y, m - 1, d, h, min) <= now
}

// true si la cita ya tiene dinero recibido (pago completo o algún abono).
export function hasPayments(apt, paidAppointments = new Set()) {
  return paidAppointments.has(apt?.id) || Number(apt?.totalPaid || 0) > 0
}
