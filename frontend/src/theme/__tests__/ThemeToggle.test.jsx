import { describe, it, expect, beforeEach, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { ThemeProvider } from '../ThemeContext'
import ThemeToggle from '../../components/ThemeToggle'
import { THEME_KEY } from '../theme'

const mockSystem = (dark) => {
  window.matchMedia = vi.fn().mockImplementation((q) => ({
    matches: dark && q.includes('dark'),
    media: q,
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
  }))
}

const renderToggle = () => render(<ThemeProvider><ThemeToggle /></ThemeProvider>)

describe('ThemeToggle', () => {
  beforeEach(() => {
    localStorage.clear()
    document.documentElement.classList.remove('dark')
    mockSystem(false)
  })

  it('starts in light mode by default and switches to dark, saving the choice', async () => {
    const user = userEvent.setup()
    renderToggle()
    const toggle = screen.getByRole('switch', { name: 'Cambiar a modo oscuro' })
    expect(toggle).toHaveAttribute('aria-checked', 'false')
    expect(document.documentElement).not.toHaveClass('dark')

    await user.click(toggle)

    expect(screen.getByRole('switch', { name: 'Cambiar a modo claro' })).toHaveAttribute('aria-checked', 'true')
    expect(document.documentElement).toHaveClass('dark')
    expect(localStorage.getItem(THEME_KEY)).toBe('dark')
  })

  it('remembers the saved theme on the next visit', () => {
    localStorage.setItem(THEME_KEY, 'dark')
    renderToggle()
    expect(screen.getByRole('switch')).toHaveAttribute('aria-checked', 'true')
    expect(document.documentElement).toHaveClass('dark')
  })

  it('follows the system preference when nothing was chosen', () => {
    mockSystem(true)
    renderToggle()
    expect(document.documentElement).toHaveClass('dark')
    expect(localStorage.getItem(THEME_KEY)).toBeNull()
  })

  it('a saved choice wins over the system preference', () => {
    mockSystem(true)
    localStorage.setItem(THEME_KEY, 'light')
    renderToggle()
    expect(document.documentElement).not.toHaveClass('dark')
  })
})
