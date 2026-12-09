import { createContext, useCallback, useContext, useEffect, useState } from 'react'
import { THEME_KEY, applyTheme, getInitialTheme, getStoredTheme } from './theme'

const ThemeContext = createContext({ theme: 'light', toggleTheme: () => {}, setTheme: () => {} })

export function ThemeProvider({ children }) {
  const [theme, setThemeState] = useState(getInitialTheme)

  useEffect(() => { applyTheme(theme) }, [theme])

  // Si el usuario no ha elegido, seguir los cambios del sistema (p. ej. modo noche automático)
  useEffect(() => {
    const mq = window.matchMedia?.('(prefers-color-scheme: dark)')
    if (!mq?.addEventListener) return
    const onChange = (e) => { if (!getStoredTheme()) setThemeState(e.matches ? 'dark' : 'light') }
    mq.addEventListener('change', onChange)
    return () => mq.removeEventListener('change', onChange)
  }, [])

  const setTheme = useCallback((t) => {
    try { localStorage.setItem(THEME_KEY, t) } catch { /* modo privado: solo esta sesión */ }
    setThemeState(t)
  }, [])

  const toggleTheme = useCallback(() => {
    setTheme(theme === 'dark' ? 'light' : 'dark')
  }, [theme, setTheme])

  return (
    <ThemeContext.Provider value={{ theme, setTheme, toggleTheme }}>
      {children}
    </ThemeContext.Provider>
  )
}

export const useTheme = () => useContext(ThemeContext)
