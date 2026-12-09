import { Sun, Moon } from 'lucide-react'
import { useTheme } from '../theme/ThemeContext'

// Interruptor sol/luna. El sol y la luna giran y se cruzan al cambiar de tema.
export default function ThemeToggle({ className = '' }) {
  const { theme, toggleTheme } = useTheme()
  const isDark = theme === 'dark'
  const label = isDark ? 'Cambiar a modo claro' : 'Cambiar a modo oscuro'

  return (
    <button
      type="button"
      onClick={toggleTheme}
      role="switch"
      aria-checked={isDark}
      aria-label={label}
      title={label}
      className={`relative inline-flex h-8 w-14 shrink-0 items-center rounded-full border transition-colors duration-300 ${
        isDark ? 'bg-brand-500/25 border-brand-500/40' : 'bg-amber-400/20 border-amber-500/30'
      } ${className}`}
    >
      <span
        className={`absolute top-0.5 left-0.5 flex h-6 w-6 items-center justify-center rounded-full shadow-apple-md transition-transform duration-300 ease-[cubic-bezier(0.34,1.56,0.64,1)] ${
          isDark ? 'translate-x-6 bg-[#2A2640]' : 'translate-x-0 bg-white'
        }`}
      >
        <Sun
          aria-hidden="true"
          className={`absolute h-4 w-4 text-amber-500 transition-all duration-300 ${
            isDark ? 'opacity-0 -rotate-90 scale-50' : 'opacity-100 rotate-0 scale-100'
          }`}
        />
        <Moon
          aria-hidden="true"
          className={`absolute h-4 w-4 text-[#C9BCFF] transition-all duration-300 ${
            isDark ? 'opacity-100 rotate-0 scale-100' : 'opacity-0 rotate-90 scale-50'
          }`}
        />
      </span>
    </button>
  )
}
