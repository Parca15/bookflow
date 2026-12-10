import { CheckCircle, DollarSign, FileText, Banknote, CreditCard, ArrowLeftRight, CircleEllipsis } from 'lucide-react'
import Modal from '../components/Modal'
import { fmt, methodLabels, PAYABLE } from './calendarHelpers'
import { formatNumberWithDots, parseFormattedNumber } from '../utils/format'
import { useNavigate } from 'react-router-dom'
import toast from 'react-hot-toast'
import { useState } from 'react'
import { useAuth } from '../context/AuthContext'
import PromptModal from '../components/PromptModal'

const METHOD_ICONS = {
  CASH: Banknote,
  CARD: CreditCard,
  TRANSFER: ArrowLeftRight,
  OTHER: CircleEllipsis,
}

export default function PaymentModal({
  isOpen, onClose, appointment, clientMap, payments, totalPaid, balance,
  paymentForm, setPaymentForm, onPayment, saving, cashOpen, isPayFull, onOpenInvoice, onVoidPayment
}) {
  const navigate = useNavigate()
  const user = useAuth()?.user
  // Solo administradores pueden anular pagos
  const canVoid = !!onVoidPayment && ['ADMIN', 'SUPER_ADMIN'].includes(user?.role)
  const [voiding, setVoiding] = useState(null)
  if (!isOpen || !appointment) return null

  const enteredAmount = Number(parseFormattedNumber(paymentForm.amount)) || 0
  const exceedsBalance = balance > 0 && enteredAmount > balance

  const couponDiscount = appointment.couponDiscountAmount || 0
  const couponCode = appointment.couponCode || null
  const totalWithDiscount = Math.max(0, (appointment.totalPrice || 0) - couponDiscount)

  const handleSubmit = (e) => {
    e.preventDefault()
    if (!cashOpen) {
      toast.error('Debes abrir caja para registrar pagos')
      onClose()
      navigate('/cash')
      return
    }
    onPayment(e)
  }

  return (
    <>
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      closeLabel="Cerrar"
      title={`Cita #${appointment.id} — ${clientMap?.[appointment.clientId] || `Cliente #${appointment.clientId}`}`}
    >

        <div className="bg-stone-100 rounded-xl p-3 mb-4 space-y-2">
          <div className="flex items-center justify-between">
            <span className="text-sm text-apple-secondary">Total cita</span>
            <span className="font-bold text-sm">{fmt(appointment.totalPrice)}</span>
          </div>
          {couponCode && couponDiscount > 0 && (
            <>
              <div className="flex items-center justify-between text-brand-600">
                <span className="text-sm">Cupón {couponCode}</span>
                <span className="text-sm font-semibold">-{fmt(couponDiscount)}</span>
              </div>
              <div className="flex items-center justify-between border-t border-stone-300 pt-1">
                <span className="text-sm font-medium text-apple-secondary">Total con descuento</span>
                <span className="font-bold text-sm">{fmt(totalWithDiscount)}</span>
              </div>
            </>
          )}
          <div className="flex items-center justify-between">
            <span className="text-sm text-apple-secondary">Pagado</span>
            <span className="font-bold text-sm text-emerald-600">{fmt(totalPaid)}</span>
          </div>
          <div className={`flex items-center justify-between border-t border-stone-300 pt-1 ${balance <= 0 ? 'bg-emerald-50 -mx-3 -mb-3 px-3 pb-3 pt-1 rounded-b-xl' : ''}`}>
            <span className="text-sm font-medium text-apple-secondary">Saldo</span>
            <span className={`font-bold text-sm ${balance <= 0 ? 'text-emerald-600' : 'text-red-600'}`}>
              {fmt(balance)}
            </span>
          </div>
        </div>

        {balance <= 0 && (
          <div className="bg-emerald-500/10 border border-emerald-500/20 rounded-xl p-3 mb-4 flex items-center gap-2">
            <CheckCircle className="w-5 h-5 text-emerald-600" />
            <span className="text-sm font-medium text-emerald-700">Cita pagada completamente</span>
          </div>
        )}

        {PAYABLE.includes(appointment.status) && cashOpen && balance > 0 && (
          <form onSubmit={handleSubmit} className="space-y-4 mb-6">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="label" htmlFor="pay-amount">{isPayFull ? 'Monto a pagar' : 'Monto del abono'}</label>
                <input id="pay-amount"
                  type="text"
                  inputMode="numeric"
                  className="input-field"
                  value={paymentForm.amount}
                  onChange={(e) => setPaymentForm({ ...paymentForm, amount: formatNumberWithDots(e.target.value) })}
                  required
                  style={{ minHeight: '48px' }}
                  disabled={saving}
                  aria-invalid={exceedsBalance || undefined}
                  aria-describedby="pay-amount-help"
                />
                <div id="pay-amount-help" className="mt-1.5 flex flex-wrap items-center gap-2">
                  {exceedsBalance ? (
                    <span className="text-xs text-red-600">Supera el saldo pendiente ({fmt(balance)})</span>
                  ) : (
                    <button
                      type="button"
                      onClick={() => setPaymentForm({ ...paymentForm, amount: formatNumberWithDots(String(balance)) })}
                      className="text-xs font-medium text-brand-600 hover:underline"
                    >
                      Usar saldo completo ({fmt(balance)})
                    </button>
                  )}
                </div>
              </div>
            </div>
            <div>
              <span className="label" id="pay-method-label">Método</span>
              <div role="radiogroup" aria-labelledby="pay-method-label" className="grid grid-cols-2 sm:grid-cols-4 gap-2">
                {Object.entries(methodLabels).map(([key, label]) => {
                  const Icon = METHOD_ICONS[key] || CircleEllipsis
                  const active = paymentForm.paymentMethod === key
                  return (
                    <button
                      key={key}
                      type="button"
                      role="radio"
                      aria-checked={active}
                      onClick={() => setPaymentForm({ ...paymentForm, paymentMethod: key })}
                      className={`flex flex-col items-center justify-center gap-1 rounded-xl border px-2 py-2.5 text-xs font-medium transition-colors ${
                        active
                          ? 'border-brand-500 bg-brand-500/15 text-brand-600'
                          : 'border-apple-border text-apple-secondary hover:bg-apple-hover'
                      }`}
                    >
                      <Icon className="w-4 h-4" />
                      {label}
                    </button>
                  )
                })}
              </div>
            </div>
            <div>
              <label className="label" htmlFor="pay-notes">Notas (opcional)</label>
              <input id="pay-notes"
                type="text"
                className="input-field"
                value={paymentForm.notes}
                onChange={(e) => setPaymentForm({ ...paymentForm, notes: e.target.value })}
                style={{ minHeight: '48px' }}
                placeholder="Ej: Abono parcial"
              />
            </div>
            <div className="flex gap-3">
              <button type="button" onClick={onClose} className="btn-secondary flex-1 justify-center py-3 rounded-xl">
                Cancelar
              </button>
              <button type="submit" disabled={saving} className="btn-primary flex-1 justify-center py-3 rounded-xl disabled:opacity-50">
                <DollarSign className="w-4 h-4 mr-1" />{saving ? 'Guardando...' : isPayFull ? 'Pagar completo' : 'Registrar abono'}
              </button>
            </div>
          </form>
        )}

        {PAYABLE.includes(appointment.status) && !cashOpen && balance > 0 && (
          <p className="text-sm text-yellow-600 bg-yellow-500/10 rounded-xl p-3 mb-6">
            Abre la caja para poder registrar pagos.
          </p>
        )}

        <button
          onClick={() => { onClose(); onOpenInvoice(appointment) }}
          className="w-full flex items-center justify-center gap-2 px-3 py-2.5 bg-apple-hover text-apple-secondary rounded-xl text-sm font-medium hover:bg-stone-200 transition-colors mb-4"
        >
          <FileText className="w-4 h-4" />Ver factura / Descargar PDF
        </button>

        <h4 className="font-semibold text-sm text-apple-secondary uppercase tracking-wide mb-3">Historial de pagos</h4>
        <div className="space-y-2">
          {payments.length === 0 && (
            <p className="text-apple-secondary text-sm">Sin pagos registrados aún.</p>
          )}
          {payments.map((p) => (
            <div key={p.id} className={`flex items-center justify-between gap-2 rounded-xl px-3 py-2.5 ${p.voided ? 'bg-stone-100/60 opacity-70' : 'bg-stone-100'}`}>
              <div className="min-w-0">
                <p className="text-sm font-medium">
                  {methodLabels[p.paymentMethod]}
                  {p.voided && <span className="ml-2 text-xs font-medium text-red-600">Anulado</span>}
                </p>
                <p className="text-xs text-apple-secondary">
                  {String(p.paymentDate).replace('T', ' ').slice(0, 16)}{p.notes ? ` · ${p.notes}` : ''}
                </p>
                {p.voided && p.voidReason && (
                  <p className="text-xs text-apple-secondary italic truncate">Motivo: {p.voidReason}</p>
                )}
              </div>
              <div className="flex items-center gap-2 shrink-0">
                <span className={`font-bold ${p.voided ? 'line-through text-apple-secondary' : 'text-emerald-600'}`}>{fmt(p.amount)}</span>
                {canVoid && !p.voided && (
                  <button
                    type="button"
                    onClick={() => setVoiding(p)}
                    className="text-xs font-medium text-red-600 hover:underline"
                  >
                    Anular
                  </button>
                )}
              </div>
            </div>
          ))}
        </div>
    </Modal>
    <PromptModal
      isOpen={!!voiding}
      onClose={() => setVoiding(null)}
      onConfirm={(reason) => { const p = voiding; setVoiding(null); onVoidPayment(p, reason) }}
      title={voiding ? `Anular pago de ${fmt(voiding.amount)}` : 'Anular pago'}
      label="Motivo (queda registrado)"
      placeholder="Ej: se le devolvió el dinero al cliente"
    />
    </>
  )
}