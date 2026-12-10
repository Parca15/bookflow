import { useEffect, useState } from 'react'
import toast from 'react-hot-toast'
import { FileCheck2, AlertTriangle } from 'lucide-react'
import { BentoCard } from './BentoCard'
import { settingsService } from '../services/settingsService'
import { errorMessage } from '../pages/settingsHelpers'
import {
  DEFAULT_EINVOICE,
  DOCUMENT_KIND_LABELS,
  PROVIDER_LABELS,
  toEInvoiceForm,
  toEInvoicePayload,
  validateEInvoiceForm,
  remainingNumbers,
} from '../pages/einvoiceHelpers'

/** Sección "Facturación electrónica" de Configuración del negocio (solo administradores). */
export default function EInvoiceSettingsCard() {
  const [info, setInfo] = useState(null)   // respuesta completa (estado del servidor, NIT)
  const [form, setForm] = useState(DEFAULT_EINVOICE)
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    let alive = true
    settingsService.getEInvoice()
      .then(({ data }) => {
        if (!alive) return
        setInfo(data)
        setForm(toEInvoiceForm(data))
      })
      .catch((err) => toast.error(errorMessage(err, 'No se pudo cargar la facturación electrónica')))
      .finally(() => alive && setLoading(false))
    return () => { alive = false }
  }, [])

  const set = (key) => (e) => {
    const value = e.target.type === 'checkbox' ? e.target.checked : e.target.value
    setForm((f) => ({ ...f, [key]: value }))
  }

  const save = async (e) => {
    e.preventDefault()
    const error = validateEInvoiceForm(form, { requiresAccountId: info?.requiresAccountId })
    if (error) return toast.error(error)
    setSaving(true)
    try {
      const { data } = await settingsService.updateEInvoice(toEInvoicePayload(form))
      setInfo(data)
      setForm(toEInvoiceForm(data))
      toast.success('Facturación electrónica guardada')
    } catch (err) {
      toast.error(errorMessage(err, 'No se pudo guardar la facturación electrónica'))
    } finally {
      setSaving(false)
    }
  }

  if (loading) return null

  const remaining = remainingNumbers(form)
  const serverReady = info?.serverConfigured

  return (
    <BentoCard>
      <form onSubmit={save} className="space-y-4">
        <h2 className="text-xl font-semibold flex items-center gap-2">
          <FileCheck2 className="w-5 h-5 text-brand-500" />Facturación electrónica DIAN
        </h2>

        {!serverReady && (
          <div className="flex gap-3 p-3 rounded-xl bg-accent-500/10 text-sm">
            <AlertTriangle className="w-5 h-5 text-accent-600 shrink-0" />
            <p>
              El proveedor de facturación electrónica todavía no está activo en el servidor. Puedes dejar
              lista tu resolución; las facturas se podrán enviar a la DIAN cuando el administrador lo active.
            </p>
          </div>
        )}

        <p className="text-sm text-apple-secondary">
          Las facturas salen a nombre de tu negocio
          {info?.companyDocumentNumber ? <> ({info.companyDocumentType} <strong>{info.companyDocumentNumber}</strong>)</> : null}.
          Antes debes estar habilitado como facturador electrónico ante la DIAN y tener una resolución de numeración.
          {info?.serverProvider && info.serverProvider !== 'NONE' && <> Proveedor: {PROVIDER_LABELS[info.serverProvider] || info.serverProvider}.</>}
        </p>

        <label className="flex items-start justify-between gap-4 py-1 cursor-pointer">
          <span>
            <span className="font-medium block">Emitir facturas electrónicas</span>
            <span className="text-sm text-apple-secondary">Agrega el botón «Enviar a la DIAN» en cada factura.</span>
          </span>
          <input type="checkbox" className="mt-1 w-5 h-5 accent-brand-500 shrink-0" checked={form.enabled} onChange={set('enabled')} aria-label="Emitir facturas electrónicas" />
        </label>

        <div>
          <label className="label" htmlFor="documentKind">Tipo de documento</label>
          <select id="documentKind" className="input-field" value={form.documentKind} onChange={set('documentKind')}>
            {Object.entries(DOCUMENT_KIND_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
          <p className="text-sm text-apple-secondary mt-1">
            Cada tipo usa su propia resolución de numeración. El POS electrónico reemplaza al tiquete de papel.
          </p>
        </div>

        {info?.requiresAccountId && (
          <div>
            <label className="label" htmlFor="providerAccountId">Identificador del negocio en el proveedor</label>
            <input id="providerAccountId" className="input-field" value={form.providerAccountId} onChange={set('providerAccountId')} maxLength={80} placeholder="Te lo entrega el equipo de Bookflow" />
          </div>
        )}

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div>
            <label className="label" htmlFor="resolutionNumber">Número de resolución DIAN</label>
            <input id="resolutionNumber" className="input-field" inputMode="numeric" value={form.resolutionNumber} onChange={set('resolutionNumber')} maxLength={40} />
          </div>
          <div>
            <label className="label" htmlFor="prefix">Prefijo</label>
            <input id="prefix" className="input-field uppercase" value={form.prefix} onChange={set('prefix')} maxLength={10} placeholder="FE" />
          </div>
          <div>
            <label className="label" htmlFor="rangeFrom">Rango desde</label>
            <input id="rangeFrom" type="number" min="0" className="input-field" value={form.rangeFrom} onChange={set('rangeFrom')} />
          </div>
          <div>
            <label className="label" htmlFor="rangeTo">Rango hasta</label>
            <input id="rangeTo" type="number" min="0" className="input-field" value={form.rangeTo} onChange={set('rangeTo')} />
          </div>
          <div>
            <label className="label" htmlFor="nextNumber">Siguiente número a usar</label>
            <input id="nextNumber" type="number" min="0" className="input-field" value={form.nextNumber} onChange={set('nextNumber')} />
            {remaining !== null && <p className="text-sm text-apple-secondary mt-1">Quedan {remaining.toLocaleString('es-CO')} números.</p>}
          </div>
          <div>
            <label className="label" htmlFor="resolutionValidTo">Vigente hasta</label>
            <input id="resolutionValidTo" type="date" className="input-field" value={form.resolutionValidTo} onChange={set('resolutionValidTo')} />
          </div>
        </div>

        <label className="flex items-start justify-between gap-4 py-1 cursor-pointer">
          <span>
            <span className="font-medium block">Soy responsable de IVA</span>
            <span className="text-sm text-apple-secondary">Los precios del catálogo se toman como precio final con IVA incluido.</span>
          </span>
          <input type="checkbox" className="mt-1 w-5 h-5 accent-brand-500 shrink-0" checked={form.vatResponsible} onChange={set('vatResponsible')} aria-label="Soy responsable de IVA" />
        </label>
        {form.vatResponsible && (
          <div className="max-w-[10rem]">
            <label className="label" htmlFor="vatRate">Tarifa de IVA (%)</label>
            <input id="vatRate" type="number" min="0" max="100" step="0.01" className="input-field" value={form.vatRate} onChange={set('vatRate')} />
          </div>
        )}

        {form.documentKind === 'POS' && (
          <div>
            <label className="label" htmlFor="posTerminal">Caja o terminal</label>
            <input id="posTerminal" className="input-field" value={form.posTerminal} onChange={set('posTerminal')} maxLength={40} placeholder="CAJA-1" />
          </div>
        )}

        <label className="flex items-center justify-between gap-4 py-1 cursor-pointer">
          <span className="font-medium">Enviar la factura al correo del cliente</span>
          <input type="checkbox" className="w-5 h-5 accent-brand-500 shrink-0" checked={form.sendEmail} onChange={set('sendEmail')} aria-label="Enviar la factura al correo del cliente" />
        </label>

        <div className="flex justify-end">
          <button type="submit" className="btn-primary" disabled={saving}>
            {saving ? 'Guardando...' : 'Guardar facturación'}
          </button>
        </div>
      </form>
    </BentoCard>
  )
}
