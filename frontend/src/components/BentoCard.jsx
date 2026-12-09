export function BentoCard({ children, className = '', span = '' }) {
  const spanClasses = {
    '': '',
    '2col': 'col-span-2',
    '2row': 'row-span-2',
    '2x2': 'col-span-2 row-span-2',
  }

  return (
    <div
      className={`bento-card hover:-translate-y-0.5 ${spanClasses[span] || ''} ${className}`}
    >
      {children}
    </div>
  )
}

export function BentoStatCard({ icon: Icon, label, value, color = 'brand', trend }) {
  const colorClasses = {
    brand: 'bg-brand-500/20 text-brand-600',
    green: 'bg-mint-500/20 text-mint-600',
    blue: 'bg-brand-500/20 text-brand-600',
    orange: 'bg-accent-500/15 text-accent-600',
    red: 'bg-red-500/20 text-red-700',
    purple: 'bg-brand-400/20 text-brand-600',
  }

  return (
    <div
      className="bento-card group hover:-translate-y-0.5"
    >
      <div className="flex items-start justify-between">
        <div>
          <p className="text-sm" style={{ color: 'var(--apple-secondary)' }}>{label}</p>
          <p
            className="text-2xl sm:text-3xl font-bold tracking-tight page-enter"
          >
            {value}
          </p>
          {trend && (
            <p
              className={`text-xs mt-2 spring-fade ${trend > 0 ? 'text-mint-600' : 'text-red-700'}`}
            >
              {trend > 0 ? '+' : ''}{trend}% vs ayer
            </p>
          )}
        </div>
        <div
          className={`hidden sm:flex w-12 h-12 shrink-0 rounded-xl items-center justify-center spring-hover group-hover:scale-105 ${colorClasses[color]}`}
        >
          <Icon className="w-6 h-6" />
        </div>
      </div>
    </div>
  )
}

export function BentoListCard({ title, items, renderItem }) {
  return (
    <div className="bento-card">
      <h3 className="font-semibold mb-4" style={{ color: 'var(--apple-text)' }}>{title}</h3>
      <div className="space-y-3">
        {items?.map((item, i) => (
          <div
            key={i}
            className="stagger-in"
            style={{ animationDelay: `${i * 50}ms` }}
          >
            {renderItem(item, i)}
          </div>
        ))}
        {(!items || items.length === 0) && (
          <p style={{ color: 'var(--apple-secondary)' }} className="text-sm">No hay datos</p>
        )}
      </div>
    </div>
  )
}