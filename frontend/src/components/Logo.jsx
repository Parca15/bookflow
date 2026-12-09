import { useId } from 'react'

// Marca BookFlow: un marcador de libro (las reservas) con una onda (el flujo del día)
// y un punto coral (la próxima cita). Mismo dibujo que public/logo.svg.
export function LogoMark({ size = 40, className = '' }) {
  const id = useId().replace(/:/g, '')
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
      <defs>
        <linearGradient id={`bf-bg-${id}`} x1="6" y1="4" x2="58" y2="62" gradientUnits="userSpaceOnUse">
          <stop offset="0" stopColor="#9C84FB" />
          <stop offset="0.55" stopColor="#6744DC" />
          <stop offset="1" stopColor="#4A2DA8" />
        </linearGradient>
      </defs>
      <rect width="64" height="64" rx="16" fill={`url(#bf-bg-${id})`} />
      <path d="M18 15a4 4 0 0 1 4-4h20a4 4 0 0 1 4 4v38l-14-9.5L18 53V15Z" fill="#fff" />
      <path d="M23.5 28.5c2.8-3.6 5.7-3.6 8.5 0s5.7 3.6 8.5 0" stroke="#F7653F" strokeWidth="4" strokeLinecap="round" />
      <circle cx="46" cy="15" r="7" fill="#FF8566" stroke="#5E3FCF" strokeWidth="3.5" />
    </svg>
  )
}

export default function Logo({ size = 40, subtitle, className = '' }) {
  return (
    <div className={`flex items-center gap-3 ${className}`}>
      <LogoMark size={size} className="drop-shadow-[0_4px_12px_rgba(103,68,220,0.35)]" />
      <div className="min-w-0">
        <p className="text-xl font-bold tracking-tight leading-none" style={{ color: 'var(--apple-text)' }}>
          Book<span className="text-brand-600">Flow</span>
        </p>
        {subtitle && (
          <p className="text-xs mt-1 truncate" style={{ color: 'var(--apple-secondary)' }}>{subtitle}</p>
        )}
      </div>
    </div>
  )
}
