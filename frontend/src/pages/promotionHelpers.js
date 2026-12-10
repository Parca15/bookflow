import { Percent, Tag, Ticket } from 'lucide-react'
import { fmt } from '../utils/format'

export const TYPE_LABELS = { DISCOUNT: 'Descuento', PACKAGE: 'Paquete', COUPON: 'Cupón' }
export const TYPE_ICONS = { DISCOUNT: Percent, PACKAGE: Tag, COUPON: Ticket }

export function discountText(promo) {
  return promo.discountType === 'PERCENTAGE'
    ? `-${promo.discountValue}%`
    : `-${fmt(promo.discountValue)}`
}

// Una promoción activa cuya fecha de fin ya pasó no se puede usar: cuenta como vencida.
export function isExpired(promo, now = new Date()) {
  if (!promo?.endDate) return false
  const end = new Date(promo.endDate)
  return !Number.isNaN(end.getTime()) && end < now
}

export function isUsable(promo, now = new Date()) {
  return promo?.status === 'ACTIVE' && !isExpired(promo, now)
}

// Valor para <input type="datetime-local"> (YYYY-MM-DDTHH:mm)
export function toLocalInput(iso) {
  if (!iso) return ''
  return String(iso).slice(0, 16)
}

// Formulario vacío con vigencia por defecto: desde ahora hasta dentro de 30 días (hora local)
export function emptyPromotionForm(now = new Date()) {
  const offset = now.getTimezoneOffset() * 60000
  return {
    name: '',
    description: '',
    type: 'DISCOUNT',
    discountType: 'PERCENTAGE',
    discountValue: '',
    code: '',
    startDate: toLocalInput(new Date(now.getTime() - offset).toISOString()),
    endDate: toLocalInput(new Date(now.getTime() + 30 * 86400000 - offset).toISOString()),
    minPurchase: '',
    maxUses: '',
    serviceIds: [],
  }
}

export function promotionToForm(promo) {
  return {
    name: promo.name || '',
    description: promo.description || '',
    type: promo.type,
    discountType: promo.discountType,
    discountValue: String(promo.discountValue ?? ''),
    code: promo.code || '',
    startDate: toLocalInput(promo.startDate),
    endDate: toLocalInput(promo.endDate),
    minPurchase: promo.minPurchase ? String(promo.minPurchase) : '',
    maxUses: promo.maxUses != null ? String(promo.maxUses) : '',
    serviceIds: (promo.services || []).map((s) => s.serviceId),
  }
}

// Devuelve el mensaje de error, o null si el formulario es válido
export function validatePromotionForm(form) {
  if (!form.name.trim()) return 'El nombre es requerido'
  if (!form.discountValue || parseFloat(form.discountValue) <= 0) return 'Valor de descuento inválido'
  if (!form.startDate || !form.endDate) return 'Define la vigencia'
  if (form.startDate >= form.endDate) return 'La fecha fin debe ser mayor a la inicio'
  return null
}

export function buildPromotionPayload(form) {
  return {
    name: form.name.trim(),
    description: form.description.trim() || null,
    type: form.type,
    discountType: form.discountType,
    discountValue: parseFloat(form.discountValue),
    code: form.code.trim().toUpperCase() || null,
    startDate: form.startDate,
    endDate: form.endDate,
    minPurchase: form.minPurchase ? parseFloat(form.minPurchase) : null,
    maxUses: form.maxUses ? parseInt(form.maxUses) : null,
    serviceIds: form.serviceIds,
  }
}

// Porcentaje de usos consumidos (0-100), o null si no hay límite
export function usagePercent(promo) {
  if (!promo.maxUses) return null
  return Math.min(100, Math.round(((promo.usedCount || 0) / promo.maxUses) * 100))
}

export function formatPeriod(value) {
  return String(value).slice(0, 16).replace('T', ' ')
}
