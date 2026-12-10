import { useEffect, useState } from 'react'
import toast from 'react-hot-toast'
import { downloadPdf } from '../utils/pdf'
import { X, Download, Ticket, Send, ExternalLink } from 'lucide-react'
import { fmt, methodLabels, clientName, serviceName, formatTime } from '../utils/format'
import { invoiceService } from '../services/invoiceService'
import { settingsService } from '../services/settingsService'
import { errorMessage } from '../pages/settingsHelpers'
import { EINVOICE_STATUS_LABELS, DOCUMENT_KIND_LABELS } from '../pages/einvoiceHelpers'

const EINVOICE_STYLES = {
  ACCEPTED: 'bg-mint-500/20 text-mint-600',
  REJECTED: 'bg-red-500/15 text-red-600',
  ERROR: 'bg-accent-500/15 text-accent-600',
  NOT_SENT: 'bg-apple-hover text-apple-secondary',
}

export default function InvoicePDF({ appointment, client, company, services, payments, totalPaid, balance, onClose }) {
  const subtotal = services.reduce((acc, s) => acc + (parseFloat(s.price) || 0), 0)
  const couponCode = appointment.couponCode || null
  const couponDiscount = parseFloat(appointment.couponDiscountAmount) || 0
  const totalAfterCoupon = Math.max(0, subtotal - couponDiscount)
  const isPaid = balance <= 0
  const finalAmount = isPaid ? totalAfterCoupon : balance
  const companyId = company?.id
  // Facturación electrónica: solo se muestra si el negocio la tiene encendida.
  const [einvoiceOn, setEinvoiceOn] = useState(null)   // { enabled, ready, documentKind }
  const [einvoice, setEinvoice] = useState(null)       // factura del backend con su estado DIAN
  const [sending, setSending] = useState(false)

  useEffect(() => {
    let alive = true
    settingsService.einvoiceStatus()
      .then(({ data }) => {
        if (!alive) return
        setEinvoiceOn(data)
        if (data?.enabled && companyId) {
          invoiceService.getByAppointment(companyId, appointment.id)
            .then(({ data: inv }) => alive && setEinvoice(inv))
            .catch(() => {})   // 404 = todavía no hay factura; 403 = el rol no puede consultarla
        }
      })
      .catch(() => {})
    return () => { alive = false }
  }, [companyId, appointment.id])

  const sendToDian = async () => {
    if (!companyId) return
    setSending(true)
    try {
      const { data } = await invoiceService.emitElectronic(companyId, appointment.id)
      setEinvoice(data)
      if (data.einvoiceStatus === 'ACCEPTED') toast.success('La DIAN validó la factura')
      else if (data.einvoiceStatus === 'REJECTED') toast.error('La DIAN rechazó la factura')
      else toast.error('No se pudo enviar a la DIAN. Intenta de nuevo.')
    } catch (err) {
      toast.error(errorMessage(err, 'No se pudo enviar la factura a la DIAN'))
    } finally {
      setSending(false)
    }
  }

  const accepted = einvoice?.einvoiceStatus === 'ACCEPTED'
  const einvoiceStatus = einvoice?.einvoiceStatus || 'NOT_SENT'
  const invoiceNumber = accepted && einvoice.einvoiceNumber
    ? einvoice.einvoiceNumber
    : `BF-${String(appointment.id).padStart(6, '0')}`
  const issueDate = new Date().toLocaleDateString('es-CO', {
    year: 'numeric', month: 'long', day: 'numeric'
  })

  const handleDownload = () => {
    const element = document.getElementById('invoice-content')
    const opt = {
      margin: [0.5, 0.5],
      filename: `Factura_${invoiceNumber}.pdf`,
      image: { type: 'jpeg', quality: 0.98 },
      html2canvas: { scale: 2, useCORS: true },
      jsPDF: { unit: 'in', format: 'letter', orientation: 'portrait' }
    }
    downloadPdf(element, opt)
  }

  return (
    <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-3" onClick={onClose}>
      <div
        className="bg-[var(--apple-card)] rounded-2xl border border-apple-border p-6 w-full max-w-2xl max-h-[90vh] overflow-y-auto"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center justify-between mb-4">
          <h3 className="font-semibold text-lg">Factura — Cita #{appointment.id}</h3>
          <button onClick={onClose} className="text-apple-secondary hover:text-apple-text">
            <X className="w-5 h-5" />
          </button>
        </div>

        <div id="invoice-content" className="force-light bg-white text-gray-900 p-6 rounded-xl mb-4">
          <div className="text-center border-b-2 border-gray-200 pb-4 mb-6">
            <h2 className="text-2xl font-bold text-blue-600 mb-1">
              {company?.businessName || 'BookFlow'}
            </h2>
            <div className="text-sm text-gray-500 space-y-0.5">
              <div>NIT: {company?.documentNumber || '—'}</div>
              {company?.phone && <div>Tel: {company.phone}</div>}
              {company?.address && <div>{company.address}</div>}
              {company?.email && <div>{company.email}</div>}
            </div>
            <h3 className="text-gray-600 font-normal mt-4">
              {accepted && einvoice.einvoiceKind === 'POS'
                ? 'DOCUMENTO EQUIVALENTE POS ELECTRÓNICO'
                : accepted ? 'FACTURA ELECTRÓNICA DE VENTA' : 'FACTURA DE VENTA'}
            </h3>
          </div>

          <div className="grid grid-cols-2 gap-8 mb-6">
            <div>
              <h4 className="text-gray-500 text-sm font-semibold mb-2">Cliente</h4>
              <div className="text-sm space-y-1">
                <div><strong>Nombre:</strong> {client ? clientName(client) : '—'}</div>
                <div><strong>Documento:</strong> {client?.documentNumber || '—'}</div>
                <div><strong>Teléfono:</strong> {client?.phone || '—'}</div>
              </div>
            </div>
            <div>
              <h4 className="text-gray-500 text-sm font-semibold mb-2">Detalle</h4>
              <div className="text-sm space-y-1">
                <div><strong>N° Factura:</strong> {invoiceNumber}</div>
                <div><strong>Fecha:</strong> {issueDate}</div>
                {appointment.appointmentDate && (
                  <div><strong>Cita:</strong> {appointment.appointmentDate} · {formatTime(appointment.startTime)}</div>
                )}
                <div>
                  <strong>Estado:</strong>{' '}
                  <span className={balance > 0 ? 'text-amber-600 font-semibold' : 'text-emerald-600 font-semibold'}>
                    {balance > 0 ? 'PENDIENTE' : 'PAGADO'}
                  </span>
                </div>
              </div>
            </div>
          </div>

          {appointment.notes && (
            <div className="mb-6 p-3 bg-blue-50 rounded-lg border-l-4 border-blue-400 text-sm">
              <strong>Notas:</strong> {appointment.notes}
            </div>
          )}

          <table className="w-full text-sm mb-6">
            <thead>
              <tr className="border-b border-gray-200">
                <th className="text-left py-2">Servicio</th>
                <th className="text-right py-2">Precio</th>
              </tr>
            </thead>
            <tbody>
              {services.map((s, i) => (
                <tr key={i} className="border-b border-gray-100">
                  <td className="py-2">{serviceName(s)}</td>
                  <td className="text-right py-2">{fmt(s.price)}</td>
                </tr>
              ))}
            </tbody>
          </table>

          <div className="bg-gray-50 p-4 rounded-lg">
            <div className="flex justify-between text-sm mb-1">
              <span>Subtotal</span>
              <span>{fmt(subtotal)}</span>
            </div>

            {couponCode && couponDiscount > 0 && (
              <div className="flex justify-between text-sm mb-1 text-brand-600">
                <span className="flex items-center gap-1">
                  <Ticket className="w-3.5 h-3.5" />
                  Cupón {couponCode}
                </span>
                <span>- {fmt(couponDiscount)}</span>
              </div>
            )}

            {couponCode && couponDiscount > 0 && (
              <div className="flex justify-between text-sm mb-2 pb-2 border-b border-gray-200 font-medium">
                <span>Total con descuento</span>
                <span>{fmt(totalAfterCoupon)}</span>
              </div>
            )}

            {payments && payments.length > 0 && (
              <div className="mb-2">
                <div className="text-xs font-semibold text-blue-600 mb-1">Abonos realizados:</div>
                {payments.map((p) => (
                  <div key={p.id} className="flex justify-between text-xs text-blue-600">
                    <span>• {methodLabels[p.paymentMethod] || p.paymentMethod}</span>
                    <span>- {fmt(p.amount)}</span>
                  </div>
                ))}
                <div className="flex justify-between text-xs font-semibold text-blue-700 mt-1 pt-1 border-t border-blue-200">
                  <span>Total abonado</span>
                  <span>- {fmt(totalPaid)}</span>
                </div>
              </div>
            )}

            <div className="flex justify-between items-center mt-3 pt-3 border-t-2 border-gray-200">
              <h3 className="font-bold">
                {balance > 0 ? 'PENDIENTE POR COBRAR' : 'TOTAL PAGADO'}
              </h3>
              <h2 className="text-lg font-bold text-blue-600">
                {fmt(finalAmount)}
              </h2>
            </div>

            {isPaid && couponCode && couponDiscount > 0 && (
              <p className="text-xs text-gray-500 mt-2 text-right">
                Servicio: {fmt(subtotal)} − Cupón {couponCode}: {fmt(couponDiscount)}
              </p>
            )}
          </div>

          {accepted && (
            <div className="mt-4 text-xs text-gray-600 break-all space-y-1">
              <div>
                <strong>{einvoice.einvoiceKind === 'POS' ? 'CUDE' : 'CUFE'}:</strong> {einvoice.einvoiceKey}
              </div>
              {einvoice.einvoiceQr && (
                <div>
                  <strong>Consulta DIAN:</strong> {einvoice.einvoiceQr}
                </div>
              )}
            </div>
          )}

          <div className="text-center text-xs text-gray-400 mt-6 border-t border-gray-200 pt-4">
            Desarrollado por BookFlow
          </div>
        </div>

        {einvoiceOn?.enabled && (
          <div className="mb-4 p-3 rounded-xl border border-apple-border space-y-2">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <span className="text-sm font-medium">
                {DOCUMENT_KIND_LABELS[einvoice?.einvoiceKind || einvoiceOn.documentKind] || 'Factura electrónica'}
              </span>
              <span className={`px-2.5 py-1 rounded-full text-xs font-medium ${EINVOICE_STYLES[einvoiceStatus]}`}>
                {EINVOICE_STATUS_LABELS[einvoiceStatus]}
              </span>
            </div>
            {einvoice?.einvoiceMessage && !accepted && (
              <p className="text-sm text-apple-secondary">{einvoice.einvoiceMessage}</p>
            )}
            {!einvoiceOn.ready && !accepted && (
              <p className="text-sm text-apple-secondary">
                El proveedor de facturación electrónica aún no está activo en el servidor.
              </p>
            )}
            <div className="flex flex-wrap gap-2">
              {!accepted && (
                <button type="button" className="btn-primary" onClick={sendToDian} disabled={sending || !einvoiceOn.ready}>
                  <Send className="w-4 h-4" />
                  {sending ? 'Enviando...' : einvoiceStatus === 'NOT_SENT' ? 'Enviar a la DIAN' : 'Reintentar envío'}
                </button>
              )}
              {accepted && einvoice.einvoicePdfUrl && (
                <a className="btn-secondary" href={einvoice.einvoicePdfUrl} target="_blank" rel="noopener noreferrer">
                  <ExternalLink className="w-4 h-4" />Ver representación gráfica
                </a>
              )}
            </div>
          </div>
        )}

        <div className="flex gap-3">
          <button onClick={onClose} className="btn-secondary flex-1 justify-center py-3 rounded-xl">
            Cerrar
          </button>
          <button onClick={handleDownload} className="btn-primary flex-1 justify-center py-3 rounded-xl">
            <Download className="w-5 h-5 mr-2" />Descargar PDF
          </button>
        </div>
      </div>
    </div>
  )
}