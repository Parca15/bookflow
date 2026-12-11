import { describe, it, expect, vi, beforeEach } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Route } from 'react-router-dom'
import toast from 'react-hot-toast'
import Layout from '../Layout'
import { useAuth } from '../../context/AuthContext'
import { cashService } from '../../services/cashService'
import { renderWithProviders } from '../../test/renderWithProviders'
import { referenceKey } from '../../services/useCachedServices'

vi.mock('../../context/AuthContext', () => ({ useAuth: vi.fn() }))
vi.mock('../../services/cashService', () => ({ cashService: { getOpen: vi.fn() } }))
vi.mock('react-hot-toast', () => ({ default: { success: vi.fn(), error: vi.fn() } }))

const logout = vi.fn()

const mockUser = (overrides = {}) => {
  const user = { fullName: 'Ana Pérez', companyId: 3, role: 'RECEPTIONIST', roleLevel: 20, permissions: [], ...overrides }
  useAuth.mockReturnValue({
    user,
    logout,
    hasPermission: (m) => user.permissions.includes(m),
  })
}

const navLabels = () => screen.getAllByRole('link').map((a) => a.textContent.trim())

describe('Layout', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.clear()
    cashService.getOpen.mockResolvedValue({ data: null })
  })

  it('shows every module when the user has no explicit permissions', async () => {
    mockUser({ permissions: [] })
    const user = userEvent.setup()
    renderWithProviders(<Layout />)
    await waitFor(() => expect(cashService.getOpen).toHaveBeenCalledWith(3))
    // Administración empieza plegada: solo se ven los módulos del día a día
    expect(navLabels()).toEqual(['Dashboard', 'Calendario', 'Caja', 'Clientes', 'Gastos'])

    await user.click(screen.getByRole('button', { name: 'Administración' }))

    expect(navLabels()).toEqual(expect.arrayContaining(['Dashboard', 'Calendario', 'Caja', 'Reportes', 'Roles']))
    expect(navLabels()).toHaveLength(12)
    expect(localStorage.getItem('bookflow-menu-admin-open')).toBe('1')
  })

  it('opens the admin group by itself when the current page belongs to it', async () => {
    mockUser({ permissions: [] })
    renderWithProviders(<Layout />, { route: '/reports' })
    await waitFor(() => expect(cashService.getOpen).toHaveBeenCalled())
    expect(screen.getByRole('button', { name: 'Administración' })).toHaveAttribute('aria-expanded', 'true')
    expect(navLabels()).toContain('Roles')
  })

  it('only shows the modules the user has permission for', async () => {
    mockUser({ permissions: ['CALENDAR', 'CASH_REGISTER'] })
    renderWithProviders(<Layout />)
    await waitFor(() => expect(cashService.getOpen).toHaveBeenCalled())
    expect(navLabels()).toEqual(['Calendario', 'Caja'])
  })

  it('shows the user name and translated role', async () => {
    mockUser({ role: 'MANAGER', roleLevel: 50 })
    renderWithProviders(<Layout />)
    expect(await screen.findByText('Ana Pérez')).toBeInTheDocument()
    expect(screen.getByText('Gerente')).toBeInTheDocument()
    expect(screen.queryByText(/Nivel/)).not.toBeInTheDocument()
  })

  it('logs out and goes to /login when the cash register is closed', async () => {
    mockUser()
    const user = userEvent.setup()
    renderWithProviders(<Layout />, { route: '/calendar' })
    await waitFor(() => expect(cashService.getOpen).toHaveBeenCalled())

    await user.click(screen.getByRole('button', { name: /Cerrar sesión/ }))

    expect(logout).toHaveBeenCalled()
    expect(screen.getByTestId('location')).toHaveTextContent('/login')
  })

  it('blocks logout while the cash register is open and sends the user to /cash', async () => {
    mockUser()
    cashService.getOpen.mockResolvedValue({ data: { id: 9, status: 'OPEN' } })
    const user = userEvent.setup()
    renderWithProviders(<Layout />, {
      route: '/calendar',
      extraRoutes: <Route path="/cash" element={<p>Página de caja</p>} />,
      path: '/calendar',
    })
    await waitFor(() => expect(cashService.getOpen).toHaveBeenCalled())
    // Esperar a que el estado de caja se actualice
    await new Promise((r) => setTimeout(r, 0))

    await user.click(screen.getByRole('button', { name: /Cerrar sesión/ }))

    expect(logout).not.toHaveBeenCalled()
    expect(toast.error).toHaveBeenCalledWith('Debes cerrar la caja antes de cerrar sesión')
    expect(screen.getByText('Página de caja')).toBeInTheDocument()
  })

  it('lets the user log out right after closing the cash register on the same page', async () => {
    mockUser()
    cashService.getOpen.mockResolvedValue({ data: { id: 9, status: 'OPEN' } })
    const user = userEvent.setup()
    const { queryClient } = renderWithProviders(<Layout />, { route: '/cash' })
    expect(await screen.findByText('Caja abierta')).toBeInTheDocument()

    // La pantalla de caja cierra la caja e invalida el dato, sin cambiar de ruta
    const noCash = Object.assign(new Error('sin caja'), { response: { status: 404 } })
    cashService.getOpen.mockRejectedValue(noCash)
    await queryClient.invalidateQueries({ queryKey: referenceKey('cashOpen', 3) })
    await waitFor(() => expect(screen.queryByText('Caja abierta')).not.toBeInTheDocument())

    await user.click(screen.getByRole('button', { name: /Cerrar sesión/ }))

    expect(toast.error).not.toHaveBeenCalled()
    expect(logout).toHaveBeenCalled()
    expect(screen.getByTestId('location')).toHaveTextContent('/login')
  })

  it('checks the server when logging out even if the menu still shows the cash register open', async () => {
    mockUser()
    cashService.getOpen.mockResolvedValue({ data: { id: 9, status: 'OPEN' } })
    const user = userEvent.setup()
    renderWithProviders(<Layout />, { route: '/cash' })
    expect(await screen.findByText('Caja abierta')).toBeInTheDocument()

    cashService.getOpen.mockRejectedValue(Object.assign(new Error('sin caja'), { response: { status: 404 } }))
    await user.click(screen.getByRole('button', { name: /Cerrar sesión/ }))

    await waitFor(() => expect(logout).toHaveBeenCalled())
    expect(toast.error).not.toHaveBeenCalled()
  })
})

describe('Layout extras', () => {
  beforeEach(() => vi.clearAllMocks())

  it('shows the current page name in the mobile header and the cash status', async () => {
    mockUser()
    cashService.getOpen.mockResolvedValue({ data: null })
    renderWithProviders(<Layout />, { route: '/calendar', path: '/calendar' })
    expect(await screen.findByText('Caja cerrada · Abrir')).toBeInTheDocument()
    expect(screen.getAllByText('Calendario').length).toBeGreaterThan(1)
    expect(screen.getByRole('button', { name: 'Abrir menú' })).toBeInTheDocument()
  })

  it('shows an open cash register', async () => {
    mockUser()
    cashService.getOpen.mockResolvedValue({ data: { id: 1, status: 'OPEN' } })
    renderWithProviders(<Layout />)
    expect(await screen.findByText('Caja abierta', { selector: 'button' })).toBeInTheDocument()
  })

  it('shows Configuración only to business admins', async () => {
    mockUser({ role: 'ADMIN', permissions: [] })
    const user = userEvent.setup()
    const { unmount } = renderWithProviders(<Layout />)
    await user.click(screen.getByRole('button', { name: 'Administración' }))
    expect(navLabels()).toContain('Configuración')
    unmount()

    mockUser({ role: 'RECEPTIONIST', permissions: [] })
    renderWithProviders(<Layout />)
    await user.click(screen.getByRole('button', { name: 'Administración' }))
    expect(navLabels()).not.toContain('Configuración')
  })
})
