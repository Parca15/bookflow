import { describe, it, expect, vi, beforeEach } from 'vitest'
import { render, screen, waitFor, act } from '@testing-library/react'
import { AuthProvider, useAuth } from '../AuthContext'
import { authService } from '../../services/authService'
import api from '../../services/api'

vi.mock('../../services/authService', () => ({
  authService: { login: vi.fn(), register: vi.fn(), me: vi.fn() },
}))

vi.mock('../../services/api', () => ({
  default: { get: vi.fn(), defaults: { headers: { common: {} } } },
}))

let auth
function Consumer() {
  auth = useAuth()
  return <div data-testid="user">{auth.user ? auth.user.email : 'anon'}</div>
}

const renderProvider = async () => {
  render(<AuthProvider><Consumer /></AuthProvider>)
  await screen.findByTestId('user')
}

const loginResponse = {
  token: 'jwt-123',
  email: 'ana@salon.com',
  fullName: 'Ana',
  companyId: 4,
  role: 'MANAGER',
  roleLevel: 50,
  permissions: ['CALENDAR', 'CASH_REGISTER'],
}

describe('AuthContext', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.clear()
    api.defaults.headers.common = {}
    auth = undefined
  })

  it('starts without a user when nothing is stored', async () => {
    await renderProvider()
    expect(screen.getByTestId('user')).toHaveTextContent('anon')
    expect(auth.token).toBeNull()
  })

  it('login stores the session and sets the auth header', async () => {
    authService.login.mockResolvedValue({ data: loginResponse })
    await renderProvider()

    await act(async () => {
      await auth.login('ana@salon.com', 'secreta')
    })

    expect(authService.login).toHaveBeenCalledWith('ana@salon.com', 'secreta')
    expect(screen.getByTestId('user')).toHaveTextContent('ana@salon.com')
    expect(auth.token).toBe('jwt-123')
    expect(localStorage.getItem('token')).toBe('jwt-123')
    expect(JSON.parse(localStorage.getItem('user')).companyId).toBe(4)
    expect(api.defaults.headers.common.Authorization).toBe('Bearer jwt-123')
  })

  it('login propagates errors and keeps the user signed out', async () => {
    authService.login.mockRejectedValue({ response: { status: 401 } })
    await renderProvider()

    await expect(auth.login('x@y.com', 'mala')).rejects.toEqual({ response: { status: 401 } })
    expect(screen.getByTestId('user')).toHaveTextContent('anon')
    expect(localStorage.getItem('token')).toBeNull()
  })

  it('logout clears storage, state and the auth header', async () => {
    authService.login.mockResolvedValue({ data: loginResponse })
    await renderProvider()
    await act(async () => { await auth.login('ana@salon.com', 'secreta') })

    act(() => auth.logout())

    await waitFor(() => expect(screen.getByTestId('user')).toHaveTextContent('anon'))
    expect(localStorage.getItem('token')).toBeNull()
    expect(localStorage.getItem('user')).toBeNull()
    expect(api.defaults.headers.common.Authorization).toBeUndefined()
  })

  it('exposes permission, role and level checks for the current user', async () => {
    authService.login.mockResolvedValue({ data: loginResponse })
    await renderProvider()

    expect(auth.hasPermission('CALENDAR')).toBe(false)
    expect(auth.hasMinimumLevel(1)).toBe(false)

    await act(async () => { await auth.login('ana@salon.com', 'secreta') })

    expect(auth.hasPermission('CALENDAR')).toBe(true)
    expect(auth.hasPermission('USERS')).toBe(false)
    expect(auth.isSuperAdmin()).toBe(false)
    expect(auth.hasMinimumLevel(50)).toBe(true)
    expect(auth.hasMinimumLevel(51)).toBe(false)
  })

  it('register signs the new user in', async () => {
    authService.register.mockResolvedValue({ data: { ...loginResponse, token: 'jwt-new', role: 'SUPER_ADMIN' } })
    await renderProvider()

    await act(async () => { await auth.register({ email: 'ana@salon.com' }) })

    expect(auth.token).toBe('jwt-new')
    expect(auth.isSuperAdmin()).toBe(true)
    expect(localStorage.getItem('token')).toBe('jwt-new')
  })

  it('shows the saved session right away while it is checked in the background', async () => {
    let resolveMe
    authService.me.mockReturnValue(new Promise((r) => { resolveMe = r }))
    localStorage.setItem('token', 'jwt-123')
    localStorage.setItem('user', JSON.stringify(loginResponse))

    await renderProvider()

    // Sin esperar la respuesta del servidor
    expect(screen.getByTestId('user')).toHaveTextContent('ana@salon.com')
    expect(api.defaults.headers.common.Authorization).toBe('Bearer jwt-123')

    await act(async () => { resolveMe({ data: { status: 'ACTIVE' } }) })
    expect(screen.getByTestId('user')).toHaveTextContent('ana@salon.com')
  })

  it('signs out when the server rejects the saved token', async () => {
    authService.me.mockRejectedValue({ response: { status: 401 } })
    localStorage.setItem('token', 'vencido')
    localStorage.setItem('user', JSON.stringify(loginResponse))

    await renderProvider()

    await waitFor(() => expect(screen.getByTestId('user')).toHaveTextContent('anon'))
    expect(localStorage.getItem('token')).toBeNull()
  })

  it('keeps the saved session when the server cannot be reached', async () => {
    authService.me.mockRejectedValue(new Error('Network Error'))
    localStorage.setItem('token', 'jwt-123')
    localStorage.setItem('user', JSON.stringify(loginResponse))

    await renderProvider()
    await act(async () => {})

    expect(screen.getByTestId('user')).toHaveTextContent('ana@salon.com')
  })

  it('signs out an inactive user', async () => {
    authService.me.mockResolvedValue({ data: { status: 'INACTIVE' } })
    localStorage.setItem('token', 'jwt-123')
    localStorage.setItem('user', JSON.stringify(loginResponse))

    await renderProvider()

    await waitFor(() => expect(screen.getByTestId('user')).toHaveTextContent('anon'))
  })
})
