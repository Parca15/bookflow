import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { handleUnauthorized } from '../api'

const errorFor = (status, url) => ({ response: { status }, config: { url } })

describe('handleUnauthorized', () => {
  let assign

  beforeEach(() => {
    localStorage.setItem('token', 'abc')
    localStorage.setItem('user', '{}')
    assign = vi.fn()
    vi.stubGlobal('location', { pathname: '/dashboard', assign })
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    localStorage.clear()
  })

  it('clears the session and redirects to login on 401', async () => {
    const error = errorFor(401, '/api/v1/companies/1/clients')

    await expect(handleUnauthorized(error)).rejects.toBe(error)

    expect(localStorage.getItem('token')).toBeNull()
    expect(localStorage.getItem('user')).toBeNull()
    expect(assign).toHaveBeenCalledWith('/login')
  })

  it('does not log out when the login request itself fails', async () => {
    await expect(handleUnauthorized(errorFor(401, '/api/v1/auth/login'))).rejects.toBeTruthy()

    expect(localStorage.getItem('token')).toBe('abc')
    expect(assign).not.toHaveBeenCalled()
  })

  it('keeps the session on other errors', async () => {
    await expect(handleUnauthorized(errorFor(500, '/api/v1/companies/1/clients'))).rejects.toBeTruthy()

    expect(localStorage.getItem('token')).toBe('abc')
    expect(assign).not.toHaveBeenCalled()
  })

  it('does not redirect again when already on the login page', async () => {
    window.location.pathname = '/login'

    await expect(handleUnauthorized(errorFor(401, '/api/v1/companies/1/clients'))).rejects.toBeTruthy()

    expect(assign).not.toHaveBeenCalled()
  })
})
