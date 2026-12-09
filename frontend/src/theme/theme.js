// Tema claro/oscuro. La preferencia se guarda en localStorage; si el usuario nunca
// eligió, se sigue la del sistema operativo. index.html aplica la clase antes de que
// cargue React para que la página no parpadee en blanco al abrir en modo oscuro.
export const THEME_KEY = 'bookflow-theme'

const THEME_COLORS = { light: '#FAF7F2', dark: '#141210' }

export function getStoredTheme() {
  try {
    const t = localStorage.getItem(THEME_KEY)
    return t === 'dark' || t === 'light' ? t : null
  } catch {
    return null
  }
}

export function getSystemTheme() {
  return typeof window !== 'undefined' && window.matchMedia?.('(prefers-color-scheme: dark)').matches
    ? 'dark'
    : 'light'
}

export function getInitialTheme() {
  return getStoredTheme() || getSystemTheme()
}

export function applyTheme(theme) {
  const root = document.documentElement
  // Evita que cada borde y fondo haga su propia transición al cambiar de tema
  root.classList.add('theme-switching')
  root.classList.toggle('dark', theme === 'dark')
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', THEME_COLORS[theme])
  requestAnimationFrame(() => requestAnimationFrame(() => root.classList.remove('theme-switching')))
}
