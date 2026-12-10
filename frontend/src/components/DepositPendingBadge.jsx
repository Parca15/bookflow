import { Wallet } from 'lucide-react'
import { fmt } from '../utils/format'

// "hoy 4:30 p. m." / "12 dic 4:30 p. m." para la hora límite del abono
export function formatDue(value, now = new Date()) {
  if (!value) return ''
  const due = new Date(value)
  if (Number.isNaN(due.getTime())) return ''
  const time = due.toLocaleTimeString('es-CO', { hour: 'numeric', minute: '2-digit' })
  const sameDay = due.toDateString() === now.toDateString()
  return sameDay ? `hoy ${time}` : `${due.toLocaleDateString('es-CO', { day: 'numeric', month: 'short' })} ${time}`
}

// Etiqueta para citas cuyo servicio exige abono y todavía no se ha pagado
// (por ejemplo, las que agenda el cliente por WhatsApp).
export default function DepositPendingBadge({ appointment, compact = false, className = '' }) {
  if (!appointment?.depositPending) return null
  const missing = Math.max(0, (parseFloat(appointment.depositRequired) || 0) - (parseFloat(appointment.totalPaid) || 0))
  const dueLabel = formatDue(appointment.depositDueAt)
  return (
    <span
      className={`inline-flex items-center gap-1 text-xs font-medium text-amber-700 bg-amber-500/15 px-1.5 py-0.5 rounded ${className}`}
      title={`Falta un abono de ${fmt(missing)} para reservar esta cita${dueLabel ? `. Se cancela sola ${dueLabel} si no se registra.` : ''}`}
    >
      <Wallet className="w-3 h-3 shrink-0" />
      {compact ? 'Abono' : `Abono pendiente · ${fmt(missing)}${dueLabel ? ` · vence ${dueLabel}` : ''}`}
    </span>
  )
}
