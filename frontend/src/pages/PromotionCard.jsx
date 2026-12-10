import { Tag, Edit2 } from 'lucide-react'
import { fmt } from '../utils/format'
import { TYPE_LABELS, TYPE_ICONS, discountText, usagePercent, formatPeriod, isExpired } from './promotionHelpers'

export default function PromotionCard({ promo, onEdit, onDeactivate }) {
  const Icon = TYPE_ICONS[promo.type] || Tag
  const usagePct = usagePercent(promo)
  const expired = isExpired(promo)
  const isActive = promo.status === 'ACTIVE' && !expired

  return (
    <div className={`bg-[var(--apple-card)] rounded-2xl border p-3 transition-colors ${
      isActive ? 'border-apple-border hover:border-apple-border' : 'border-stone-300/50 opacity-60'
    }`}>
      <div className="flex items-start justify-between mb-4">
        <div className="flex items-center gap-3">
          <div className={`w-10 h-10 rounded-xl flex items-center justify-center ${
            isActive ? 'bg-brand-500/20 text-brand-600' : 'bg-apple-hover text-apple-secondary'
          }`}>
            <Icon className="w-5 h-5" />
          </div>
          <div>
            <p className="font-semibold">{promo.name}</p>
            <p className="text-base text-apple-secondary">
              {TYPE_LABELS[promo.type]}
              {expired && <span className="ml-2 px-1.5 py-0.5 rounded bg-amber-500/20 text-amber-700 text-sm">Vencida</span>}
            </p>
          </div>
        </div>
        {promo.code && (
          <span className="px-2 py-0.5 rounded bg-apple-hover text-base font-mono text-brand-700">
            {promo.code}
          </span>
        )}
      </div>

      <p className="text-2xl font-bold text-emerald-600 mb-2">{discountText(promo)}</p>

      {promo.description && (
        <p className="text-base text-apple-secondary mb-4 line-clamp-2">{promo.description}</p>
      )}

      <div className="space-y-1 mb-4 text-base text-apple-secondary">
        <p>📅 {formatPeriod(promo.startDate)} → {formatPeriod(promo.endDate)}</p>
        {promo.minPurchase != null && promo.minPurchase > 0 && (
          <p>🛒 Compra mínima: {fmt(promo.minPurchase)}</p>
        )}
        {usagePct != null && (
          <div>
            <p>🎟️ Usos: {promo.usedCount}/{promo.maxUses}</p>
            <div className="h-1 bg-apple-hover rounded-full mt-1">
              <div className="h-1 bg-brand-500 rounded-full" style={{ width: `${usagePct}%` }} />
            </div>
          </div>
        )}
      </div>

      {promo.services?.length > 0 && (
        <div className="flex flex-wrap gap-1 mb-4">
          {promo.services.map((s) => (
            <span key={s.serviceId} className="px-2 py-0.5 bg-apple-hover rounded text-base text-apple-text">
              {s.serviceName}
            </span>
          ))}
        </div>
      )}

      <div className="flex gap-2 pt-1">
        <button
          onClick={() => onEdit(promo)}
          className="flex-1 px-3 py-1.5 bg-apple-hover text-apple-text rounded-lg text-base font-medium hover:bg-stone-100 flex items-center justify-center gap-1"
        >
          <Edit2 className="w-3 h-3" />Editar
        </button>
        {promo.status === 'ACTIVE' && (
          <button
            onClick={() => onDeactivate(promo)}
            className="px-3 py-1.5 bg-red-500/20 text-red-600 rounded-lg text-base font-medium hover:bg-red-500/40"
          >
            Desactivar
          </button>
        )}
      </div>
    </div>
  )
}
