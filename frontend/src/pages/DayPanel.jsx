import { format } from 'date-fns'
import { es } from 'date-fns/locale'
import { CalendarDays, Plus, Clock, CheckCircle, XCircle, DollarSign, CreditCard, FileText, Ticket, CalendarClock } from 'lucide-react'
import { fmt, statusColors, statusLabels, hasStarted, hasPayments } from './calendarHelpers'
import { serviceName } from '../utils/format'
import { useNavigate } from 'react-router-dom'
import DepositPendingBadge from '../components/DepositPendingBadge'
import toast from 'react-hot-toast'
import useConfirm from '../hooks/useConfirm'

export default function DayPanel({ selectedDate, selectedDayApts, clientMap, onOpenCreateForm, onStatusChange, onOpenPaymentModal, onOpenInvoiceModal, onOpenCouponModal, onOpenReschedule, canManage = true, cashOpen, paidAppointments, appointmentService }) {
  const navigate = useNavigate()
  const [confirm, confirmDialog] = useConfirm()

  // Cancelar una cita no se puede deshacer desde aquí: pedimos confirmación
  const handleCancelClick = async (apt) => {
    const who = clientMap[apt.clientId] || `Cliente #${apt.clientId}`
    const ok = await confirm({
      title: 'Cancelar cita',
      message: `¿Cancelar la cita de ${who} a las ${apt.startTime?.slice(0, 5)}?`,
      confirmText: 'Sí, cancelar cita',
      danger: true,
    })
    if (ok) onStatusChange(apt, appointmentService.cancel)
  }

  const handlePaymentClick = (apt, payFull) => {
    if (!cashOpen) {
      toast.error('Debes abrir caja para registrar pagos')
      navigate('/cash')
      return
    }
    onOpenPaymentModal(apt, payFull)
  }

  return (
    <div id="day-panel" className="w-full lg:w-80 shrink-0 scroll-mt-20">
      {confirmDialog}
      <div className="bg-[var(--apple-card)] rounded-2xl border border-apple-border p-4 sticky top-4">
        <div className="flex items-center justify-between mb-4">
          <div>
            <p className="text-base font-semibold capitalize">
              {format(selectedDate, 'EEEE', { locale: es })}
            </p>
            <p className="text-sm text-apple-secondary">
              {format(selectedDate, "d 'de' MMMM, yyyy", { locale: es })}
            </p>
          </div>
          <CalendarDays className="w-5 h-5 text-brand-600" />
        </div>

        {selectedDayApts.length === 0 ? (
          <div className="text-center py-8">
            <CalendarDays className="w-10 h-10 mx-auto mb-3 text-apple-secondary opacity-40" />
            <p className="text-sm text-apple-secondary">No hay citas este día</p>
            {canManage && (
              <button
                onClick={() => onOpenCreateForm(selectedDate)}
                className="btn-primary mt-3 text-sm px-4 py-2"
              >
                <Plus className="w-4 h-4" />Nueva cita
              </button>
            )}
          </div>
        ) : (
          <>
            <p className="text-sm text-apple-secondary mb-3">
              {selectedDayApts.length} cita{selectedDayApts.length > 1 ? 's' : ''}
            </p>
            <div className="space-y-2 max-h-[50vh] overflow-y-auto">
              {selectedDayApts.map((apt) => {
                const isCancelled = apt.status === 'CANCELLED'
                const isFullyPaid = paidAppointments.has(apt.id)
                const canPay = !isCancelled && !isFullyPaid && (apt.totalPrice || 0) > 0
                const withMoney = hasPayments(apt, paidAppointments)
                // "Completar" solo desde la hora de la cita (al crearla no tiene sentido) y
                // "Cancelar" solo si no hay dinero recibido. Al pagar todo se completa sola.
                const showComplete = apt.status === 'SCHEDULED' && hasStarted(apt)
                const showCancel = canManage && apt.status === 'SCHEDULED' && !withMoney
                const showReschedule = canManage && apt.status === 'SCHEDULED' && !!onOpenReschedule
                return (
                  <div
                    key={apt.id}
                    className="bg-stone-100 rounded-xl p-3 hover:bg-stone-200/60 transition-colors"
                  >
                    <div className="flex items-start justify-between mb-1">
                      <div className="flex items-center gap-2">
                        <Clock className="w-4 h-4 text-apple-secondary" />
                        <span className="text-sm font-medium">{apt.startTime?.slice(0, 5)}</span>
                      </div>
                      <span className={`px-2 py-0.5 rounded text-xs border ${statusColors[apt.status]}`}>
                        {statusLabels[apt.status]}
                      </span>
                    </div>
                    <p className="text-sm font-medium mt-1">
                      {clientMap[apt.clientId] || `Cliente #${apt.clientId}`}
                    </p>
                    <DepositPendingBadge appointment={apt} className="mt-1 mr-1" />
                    {isFullyPaid && !isCancelled && (
                      <span className="inline-flex items-center gap-1 mt-1 text-xs font-medium text-emerald-700 bg-emerald-500/10 px-1.5 py-0.5 rounded">
                        <CheckCircle className="w-3 h-3" />Pagada
                      </span>
                    )}
                    {apt.services && apt.services.length > 0 && (
                      <div className="flex flex-wrap gap-1 mt-1">
                        {apt.services.map((s, i) => (
                          <span key={i} className="text-xs text-apple-secondary bg-[var(--apple-card)] px-1.5 py-0.5 rounded">
                            {serviceName(s)}
                          </span>
                        ))}
                      </div>
                    )}
                    <p className="text-sm font-semibold text-emerald-600 mt-1">{fmt(apt.totalPrice)}</p>

                    {(showComplete || showCancel) && (
                      <div className="flex gap-1 mt-2">
                        {showComplete && (
                          <button
                            onClick={() => onStatusChange(apt, appointmentService.complete)}
                            className="flex-1 flex items-center justify-center gap-1 px-2 py-2 rounded-lg text-sm font-medium bg-emerald-500/20 text-emerald-600 hover:bg-emerald-500/30 transition-colors"
                          >
                            <CheckCircle className="w-4 h-4" />Completar
                          </button>
                        )}
                        {showCancel && (
                          <button
                            onClick={() => handleCancelClick(apt)}
                            className="flex-1 flex items-center justify-center gap-1 px-2 py-2 rounded-lg text-sm font-medium bg-red-500/20 text-red-600 hover:bg-red-500/30 transition-colors"
                          >
                            <XCircle className="w-4 h-4" />Cancelar
                          </button>
                        )}
                      </div>
                    )}
                    {showReschedule && (
                      <button
                        onClick={() => onOpenReschedule(apt)}
                        className="w-full flex items-center justify-center gap-1 px-2 py-2 mt-1 rounded-lg text-sm font-medium bg-blue-500/10 text-blue-700 hover:bg-blue-500/20 transition-colors"
                      >
                        <CalendarClock className="w-4 h-4" />Cambiar fecha u hora
                      </button>
                    )}
                    {!isCancelled && withMoney && canManage && (
                      <p className="text-xs text-apple-secondary mt-1">Tiene pagos o abonos: ya no se puede cancelar.</p>
                    )}

                    {canPay && canManage && (
                      <>
                        <div className="flex gap-1 mt-2">
                          <button
                            onClick={() => handlePaymentClick(apt, true)}
                            className={`flex-1 flex items-center justify-center gap-1 px-2 py-2 rounded-lg text-sm font-medium transition-colors ${
                              !cashOpen
                                ? 'bg-gray-200 text-gray-500 hover:bg-gray-300'
                                : 'bg-emerald-500/20 text-emerald-600 hover:bg-emerald-500/30'
                            }`}
                          >
                            <DollarSign className="w-4 h-4" />Pagar
                          </button>
                          <button
                            onClick={() => handlePaymentClick(apt, false)}
                            className={`flex-1 flex items-center justify-center gap-1 px-2 py-2 rounded-lg text-sm font-medium transition-colors ${
                              !cashOpen
                                ? 'bg-gray-200 text-gray-500 hover:bg-gray-300'
                                : 'bg-blue-500/20 text-blue-600 hover:bg-blue-500/30'
                            }`}
                          >
                            <CreditCard className="w-4 h-4" />Abonar
                          </button>
                        </div>
                        <button
                          onClick={() => onOpenCouponModal(apt)}
                          className={`w-full flex items-center justify-center gap-1 px-2 py-2 mt-1 rounded-lg text-sm font-medium transition-colors ${
                            apt.promotionId
                              ? 'bg-brand-500/20 text-brand-600 hover:bg-brand-500/30'
                              : 'bg-stone-200 text-apple-secondary hover:bg-stone-300'
                          }`}
                        >
                          <Ticket className="w-4 h-4" />
                          {apt.promotionId ? `Cupón: ${apt.couponCode}` : 'Cupón'}
                        </button>
                      </>
                    )}

                    {!isCancelled && canManage && (
                      <button
                        onClick={() => onOpenInvoiceModal(apt)}
                        className="w-full flex items-center justify-center gap-1 px-2 py-2 mt-1 rounded-lg text-sm font-medium bg-apple-hover text-apple-secondary hover:bg-stone-200 transition-colors"
                      >
                        <FileText className="w-4 h-4" />Factura
                      </button>
                    )}
                  </div>
                )
              })}
            </div>
            {canManage && (
              <button
                onClick={() => onOpenCreateForm(selectedDate)}
                className="btn-primary w-full mt-3 justify-center text-sm py-2"
              >
                <Plus className="w-4 h-4" />Nueva cita
              </button>
            )}
          </>
        )}
      </div>
    </div>
  )
}
