import { describe, it, expect, vi, beforeEach } from 'vitest'
import { renderHook } from '@testing-library/react'
import { QueryClientProvider } from '@tanstack/react-query'
import { useCachedServices } from '../useCachedServices'
import { clientService } from '../clientService'
import { cashService } from '../cashService'
import { createTestQueryClient } from '../../test/renderWithProviders'

vi.mock('../clientService', () => ({ clientService: { getAll: vi.fn() } }))
vi.mock('../cashService', () => ({ cashService: { getOpen: vi.fn() } }))

const setup = () => {
  const client = createTestQueryClient()
  client.setDefaultOptions({ queries: { retry: false, gcTime: 60_000 } })
  const wrapper = ({ children }) => <QueryClientProvider client={client}>{children}</QueryClientProvider>
  return renderHook(() => useCachedServices(), { wrapper }).result.current
}

describe('useCachedServices', () => {
  beforeEach(() => vi.clearAllMocks())

  it('asks the server once for clients and shares them between screens', async () => {
    clientService.getAll.mockResolvedValue({ data: [{ id: 1 }] })
    const api = setup()
    const [a, b] = await Promise.all([api.clients(3), api.clients(3)])
    const c = await api.clients(3)
    expect(a.data).toEqual([{ id: 1 }])
    expect(b.data).toEqual([{ id: 1 }])
    expect(c.data).toEqual([{ id: 1 }])
    expect(clientService.getAll).toHaveBeenCalledTimes(1)
  })

  it('asks again after a change is announced', async () => {
    clientService.getAll.mockResolvedValue({ data: [] })
    const api = setup()
    await api.clients(3)
    await api.invalidate('clients', 3)
    await api.clients(3)
    expect(clientService.getAll).toHaveBeenCalledTimes(2)
  })

  it('remembers "no cash register open" and still rejects like the service', async () => {
    const notFound = { response: { status: 404 } }
    cashService.getOpen.mockRejectedValue(notFound)
    const api = setup()
    await expect(api.cashOpen(3)).rejects.toBe(notFound)
    await expect(api.cashOpen(3)).rejects.toBe(notFound)
    expect(cashService.getOpen).toHaveBeenCalledTimes(1)
  })
})
