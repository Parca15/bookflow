// Marca BookFlow: un reloj en carbón con las manecillas en terracota, porque cada
// hora de la agenda cuenta. Mismo dibujo que public/logo.svg y la pantalla de carga.
export function LogoMark({ size = 40, className = '' }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 64 64"
      fill="none"
      className={`shrink-0 ${className}`}
      aria-hidden="true"
      focusable="false"
    >
      <rect width="64" height="64" rx="16" fill="#1C1917" />
      <rect x="0.75" y="0.75" width="62.5" height="62.5" rx="15.25" stroke="#F5EFE6" strokeOpacity="0.12" strokeWidth="1.5" />
      <circle cx="32" cy="32" r="19" stroke="#F5EFE6" strokeWidth="5" />
      <path d="M32 32V20M32 32l8.5 5" stroke="#E2683C" strokeWidth="5" strokeLinecap="round" />
      <circle cx="32" cy="32" r="3.5" fill="#F5EFE6" />
    </svg>
  )
}

export default function Logo({ size = 40, subtitle, className = '' }) {
  return (
    <div className={`flex items-center gap-3 ${className}`}>
      <LogoMark size={size} className="drop-shadow-[0_4px_12px_rgba(28,25,23,0.25)]" />
      <div className="min-w-0">
        <p className="font-display text-2xl font-semibold tracking-tight leading-none" style={{ color: 'var(--apple-text)' }}>
          Book<span className="font-light text-brand-500">flow</span>
        </p>
        {subtitle && (
          <p className="text-xs mt-1 truncate" style={{ color: 'var(--apple-secondary)' }}>{subtitle}</p>
        )}
      </div>
    </div>
  )
}
