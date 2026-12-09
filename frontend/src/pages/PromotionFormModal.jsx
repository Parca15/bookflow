import { X, CheckSquare, Square } from 'lucide-react'
import { fmt } from '../utils/format'
import { TYPE_LABELS } from './promotionHelpers'

export default function PromotionFormModal({
  isOpen, editing, form, setForm, catalog, onToggleService, onSubmit, saving, onClose,
}) {
  if (!isOpen) return null

  return (
    <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-3">
      <div className="bg-[var(--apple-card)] rounded-2xl border border-apple-border p-6 w-full max-w-lg max-h-[90vh] overflow-y-auto">
        <div className="flex items-center justify-between mb-4">
          <h3 className="font-semibold text-lg">{editing ? 'Editar promoción' : 'Nueva promoción'}</h3>
          <button onClick={onClose} aria-label="Cerrar" className="text-apple-secondary hover:text-apple-text">
            <X className="w-5 h-5" />
          </button>
        </div>
        <form onSubmit={onSubmit} className="space-y-4">
          <div>
            <label className="label" htmlFor="promo-name">Nombre</label>
            <input id="promo-name" type="text" maxLength={150} className="input-field" value={form.name}
              onChange={(e) => setForm({ ...form, name: e.target.value })}
              placeholder="Ej: Corte de temporada" required />
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="label" htmlFor="promo-type">Tipo</label>
              <select id="promo-type" className="input-field" value={form.type}
                onChange={(e) => setForm({ ...form, type: e.target.value })}>
                {Object.entries(TYPE_LABELS).map(([key, label]) => (
                  <option key={key} value={key}>{label}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="label" htmlFor="promo-discount-type">Tipo de descuento</label>
              <select id="promo-discount-type" className="input-field" value={form.discountType}
                onChange={(e) => setForm({ ...form, discountType: e.target.value })}>
                <option value="PERCENTAGE">Porcentaje (%)</option>
                <option value="FIXED">Monto fijo (COP)</option>
              </select>
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="label" htmlFor="promo-value">Valor del descuento</label>
              <input id="promo-value" type="number" step="0.01" min="0.01" className="input-field"
                value={form.discountValue}
                onChange={(e) => setForm({ ...form, discountValue: e.target.value })}
                placeholder={form.discountType === 'PERCENTAGE' ? '20' : '10000'} required />
            </div>
            <div>
              <label className="label" htmlFor="promo-code">Código (opcional)</label>
              <input id="promo-code" type="text" maxLength={50} className="input-field uppercase font-mono"
                value={form.code}
                onChange={(e) => setForm({ ...form, code: e.target.value })}
                placeholder="VERANO2026" />
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="label" htmlFor="promo-start">Inicio</label>
              <input id="promo-start" type="datetime-local" className="input-field" value={form.startDate}
                onChange={(e) => setForm({ ...form, startDate: e.target.value })} required />
            </div>
            <div>
              <label className="label" htmlFor="promo-end">Fin</label>
              <input id="promo-end" type="datetime-local" className="input-field" value={form.endDate}
                onChange={(e) => setForm({ ...form, endDate: e.target.value })} required />
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="label" htmlFor="promo-min">Compra mínima (opcional)</label>
              <input id="promo-min" type="number" step="100" min="0" className="input-field"
                value={form.minPurchase}
                onChange={(e) => setForm({ ...form, minPurchase: e.target.value })}
                placeholder="50000" />
            </div>
            <div>
              <label className="label" htmlFor="promo-max">Límite de usos (opcional)</label>
              <input id="promo-max" type="number" min="0" className="input-field"
                value={form.maxUses}
                onChange={(e) => setForm({ ...form, maxUses: e.target.value })}
                placeholder="100" />
            </div>
          </div>

          {catalog.length > 0 && (
            <div>
              <label className="label">Servicios aplicables</label>
              <div className="grid grid-cols-1 md:grid-cols-2 gap-2 max-h-44 overflow-y-auto border border-apple-border rounded-xl p-3">
                {catalog.map((c) => {
                  const selected = form.serviceIds.includes(c.id)
                  return (
                    <button
                      key={c.id}
                      type="button"
                      onClick={() => onToggleService(c.id)}
                      disabled={c.status !== 'ACTIVE'}
                      aria-pressed={selected}
                      className={`flex items-center gap-2 px-3 py-2 rounded-lg text-base text-left transition-colors ${
                        c.status !== 'ACTIVE' ? 'opacity-50 cursor-not-allowed' : ''
                      }${selected ? ' bg-brand-500/20 text-brand-600' : ' bg-apple-hover text-apple-secondary hover:bg-stone-100'}`}
                    >
                      {selected
                        ? <CheckSquare className="w-3 h-3 shrink-0" />
                        : <Square className="w-3 h-3 shrink-0" />}
                      <span className="truncate">{c.name}</span>
                      <span className="ml-auto shrink-0">{fmt(c.price)}</span>
                    </button>
                  )
                })}
              </div>
            </div>
          )}

          <button type="submit" disabled={saving} className="btn-primary w-full justify-center disabled:opacity-50">
            {saving ? 'Guardando...' : editing ? 'Actualizar' : 'Crear'}
          </button>
        </form>
      </div>
    </div>
  )
}
