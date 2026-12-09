import { describe, it, expect, vi, beforeEach } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import toast from 'react-hot-toast'
import LoginPage from '../LoginPage'
import { useAuth } from '../../context/AuthContext'
import { authService } from '../../services/authService'
import { renderWithProviders } from '../../test/renderWithProviders'

vi.mock('../../context/AuthContext', () => ({ useAuth: vi.fn() }))
vi.mock('react-hot-toast', () => ({ default: { success: vi.fn(), error: vi.fn() } }))
vi.mock('../../services/authService', () => ({ authService: { warmUp: vi.fn(() => Promise.resolve()) } }))

const login = vi.fn()

const fillAndSubmit = async (user, email = 'ana@salon.com', password = 'secreta') => {
  await user.type(screen.getByPlaceholderText('admin@salon.com'), email)
  await user.type(screen.getByPlaceholderText('••••••'), password)
  await user.click(screen.getByRole('button', { name: 'Entrar' }))
}

describe('LoginPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    useAuth.mockReturnValue({ login })
  })

  it('logs in and navigates to the dashboard', async () => {
    login.mockResolvedValue({})
    const user = userEvent.setup()
    renderWithProviders(<LoginPage />, { route: '/login' })

    await fillAndSubmit(user)

    expect(login).toHaveBeenCalledWith('ana@salon.com', 'secreta')
    await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent(/^\/$/))
    expect(toast.success).toHaveBeenCalledWith('¡Bienvenido!')
  })

  it('shows the server error message and stays on the login page', async () => {
    login.mockRejectedValue({ response: { data: { message: 'Credenciales inválidas' } } })
    const user = userEvent.setup()
    renderWithProviders(<LoginPage />, { route: '/login' })

    await fillAndSubmit(user)

    await waitFor(() => expect(toast.error).toHaveBeenCalledWith('Credenciales inválidas'))
    expect(screen.getByTestId('location')).toHaveTextContent('/login')
    expect(screen.getByRole('button', { name: 'Entrar' })).toBeEnabled()
  })

  it('falls back to a generic message when the server sends none', async () => {
    login.mockRejectedValue(new Error('Network Error'))
    const user = userEvent.setup()
    renderWithProviders(<LoginPage />, { route: '/login' })

    await fillAndSubmit(user)

    await waitFor(() => expect(toast.error).toHaveBeenCalledWith('Error al autenticar'))
  })

  it('disables the button while the request is in flight', async () => {
    let resolve
    login.mockReturnValue(new Promise((r) => { resolve = r }))
    const user = userEvent.setup()
    renderWithProviders(<LoginPage />, { route: '/login' })

    await fillAndSubmit(user)

    expect(screen.getByRole('button', { name: 'Cargando...' })).toBeDisabled()
    resolve({})
    await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent(/^\/$/))
  })

  it('does not submit when fields are empty', async () => {
    const user = userEvent.setup()
    renderWithProviders(<LoginPage />, { route: '/login' })

    await user.click(screen.getByRole('button', { name: 'Entrar' }))

    expect(login).not.toHaveBeenCalled()
  })

  it('toggles password visibility', async () => {
    const user = userEvent.setup()
    renderWithProviders(<LoginPage />, { route: '/login' })
    const password = screen.getByPlaceholderText('••••••')
    expect(password).toHaveAttribute('type', 'password')

    await user.click(screen.getByRole('button', { name: 'Mostrar contraseña' }))
    expect(password).toHaveAttribute('type', 'text')

    await user.click(screen.getByRole('button', { name: 'Ocultar contraseña' }))
    expect(password).toHaveAttribute('type', 'password')
  })

  it('wakes up the database while the form is being filled', () => {
    useAuth.mockReturnValue({ login: vi.fn() })
    renderWithProviders(<LoginPage />)
    expect(authService.warmUp).toHaveBeenCalledTimes(1)
  })
})
