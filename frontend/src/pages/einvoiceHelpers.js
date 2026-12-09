// Utilidades de la facturación electrónica DIAN (configuración y estado de cada factura).

export const DEFAULT_EINVOICE = {
  enabled: false,
  documentKind: 'INVOICE',
  providerAccountId: '',
  resolutionNumber: '',
  prefix: '',
  rangeFrom: '',
  rangeTo: '',
  nextNumber: '',
  resolutionValidTo: '',
  vatResponsible: false,
  vatRate: 19,
  sendEmail: true,
  posTerminal: '',
}

export const DOCUMENT_KIND_LABELS = {
  INVOICE: 'Factura electrónica de venta',
  POS: 'Documento equivalente POS electrónico',
}

export const EINVOICE_STATUS_LABELS = {
  NOT_SENT: 'Sin enviar a la DIAN',
  ACCEPTED: 'Validada por la DIAN',
  REJECTED: 'Rechazada por la DIAN',
  ERROR: 'No se pudo enviar',
}

export const PROVIDER_LABELS = {
  MATIAS: 'MATIAS API',
  NONE: 'Ninguno',
}

/** Respuesta del backend -> formulario (null -> '' para los inputs). */
export function toEInvoiceForm(data) {
  const form = { ...DEFAULT_EINVOICE }
  Object.keys(form).forEach((k) => {
    const v = data?.[k]
    if (v !== undefined && v !== null) form[k] = v
  })
  return form
}

const toNumber = (v) => {
  if (v === '' || v === null || v === undefined) return null
  const n = Number(v)
  return Number.isFinite(n) ? n : null
}

/** Formulario -> cuerpo del PUT ('' -> null y números como números). */
export function toEInvoicePayload(form) {
  return {
    enabled: !!form.enabled,
    documentKind: form.documentKind,
    providerAccountId: form.providerAccountId?.trim() || null,
    resolutionNumber: form.resolutionNumber?.trim() || null,
    prefix: form.prefix?.trim().toUpperCase() || null,
    rangeFrom: toNumber(form.rangeFrom),
    rangeTo: toNumber(form.rangeTo),
    nextNumber: toNumber(form.nextNumber),
    resolutionValidTo: form.resolutionValidTo || null,
    vatResponsible: !!form.vatResponsible,
    vatRate: toNumber(form.vatRate) ?? 19,
    sendEmail: !!form.sendEmail,
    posTerminal: form.posTerminal?.trim() || null,
  }
}

/** Mensaje de error para mostrar antes de enviar; null si se puede guardar. */
export function validateEInvoiceForm(form, { requiresAccountId } = {}) {
  const from = toNumber(form.rangeFrom)
  const to = toNumber(form.rangeTo)
  const next = toNumber(form.nextNumber)
  if (from !== null && to !== null && from > to) return 'El rango está al revés: «desde» debe ser menor que «hasta»'
  if (next !== null && to !== null && next > to) return 'El siguiente número está por fuera del rango autorizado'
  if (next !== null && from !== null && next < from) return 'El siguiente número está por debajo del rango autorizado'
  if (!form.enabled) return null
  if (requiresAccountId && !form.providerAccountId?.trim()) return 'Falta el identificador del negocio en el proveedor'
  if (!form.resolutionNumber?.trim()) return 'Escribe el número de la resolución de la DIAN'
  if (from === null || to === null) return 'Escribe el rango autorizado (desde y hasta)'
  return null
}

/** Números que quedan en la resolución, o null si no se sabe. */
export function remainingNumbers(form) {
  const to = toNumber(form.rangeTo)
  const next = toNumber(form.nextNumber) ?? toNumber(form.rangeFrom)
  if (to === null || next === null) return null
  return Math.max(0, to - next + 1)
}
