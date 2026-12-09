import { describe, it, expect, vi, beforeEach } from 'vitest'
import { render, screen, waitFor, act } from '@testing-library/react'
import { AuthProvider, useAuth } from '../AuthContext'
import { authService } from '../../services/authService'

vi.mock('../../services/authService', () => ({
  authService: { login: vi.fn(), me: vi.fn(), logout: vi.fn(() => Promise.resolve()) },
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
    auth = undefined
  })

  it('starts without a user when nothing is stored', async () => {
    await renderProvider()
    expect(screen.getByTestId('user')).toHaveTextContent('anon')
    expect(auth.isAuthenticated).toBe(false)
  })

  it('login stores the user but never the token', async () => {
    authService.login.mockResolvedValue({ data: loginResponse })
    await renderProvider()

    await act(async () => {
      await auth.login('ana@salon.com', 'secreta')
    })

    expect(authService.login).toHaveBeenCalledWith('ana@salon.com', 'secreta')
    expect(screen.getByTestId('user')).toHaveTextContent('ana@salon.com')
    expect(auth.isAuthenticated).toBe(true)
    expect(localStorage.getItem('token')).toBeNull()
    expect(localStorage.getItem('user')).not.toContain('jwt-123')
    expect(JSON.parse(localStorage.getItem('user')).companyId).toBe(4)
  })

  it('login propagates errors and keeps the user signed out', async () => {
    authService.login.mockRejectedValue({ response: { status: 401 } })
    await renderProvider()

    await expect(auth.login('x@y.com', 'mala')).rejects.toEqual({ response: { status: 401 } })
    expect(screen.getByTestId('user')).toHaveTextContent('anon')
    expect(localStorage.getItem('token')).toBeNull()
  })

  it('logout clears storage and state and asks the server to drop the cookie', async () => {
    authService.login.mockResolvedValue({ data: loginResponse })
    await renderProvider()
    await act(async () => { await auth.login('ana@salon.com', 'secreta') })

    act(() => auth.logout())

    await waitFor(() => expect(screen.getByTestId('user')).toHaveTextContent('anon'))
    expect(localStorage.getItem('token')).toBeNull()
    expect(localStorage.getItem('user')).toBeNull()
    expect(authService.logout).toHaveBeenCalled()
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

  it('shows the saved session right away while it is checked in the background', async () => {
    let resolveMe
    authService.me.mockReturnValue(new Promise((r) => { resolveMe = r }))
    localStorage.setItem('token', 'jwt-123')
    localStorage.setItem('user', JSON.stringify(loginResponse))

    await renderProvider()

    // Sin esperar la respuesta del servidor
    expect(screen.getByTestId('user')).toHaveTextContent('ana@salon.com')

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

  it('removes a token left by the previous version', async () => {
    localStorage.setItem('token', 'viejo')
    await renderProvider()
    expect(localStorage.getItem('token')).toBeNull()
  })

  it('signs out an inactive user', async () => {
    authService.me.mockResolvedValue({ data: { status: 'INACTIVE' } })
    localStorage.setItem('token', 'jwt-123')
    localStorage.setItem('user', JSON.stringify(loginResponse))

    await renderProvider()

    await waitFor(() => expect(screen.getByTestId('user')).toHaveTextContent('anon'))
  })
})
