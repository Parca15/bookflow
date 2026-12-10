import { describe, it, expect, vi, beforeEach } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import WhatsappHandoffs from '../WhatsappHandoffs'
import { settingsService } from '../../services/settingsService'
import { renderWithProviders } from '../../test/renderWithProviders'

vi.mock('../../services/settingsService', () => ({
  settingsService: { getHandoffs: vi.fn(), releaseHandoff: vi.fn() },
}))
vi.mock('react-hot-toast', () => ({ default: { success: vi.fn(), error: vi.fn() } }))

describe('WhatsappHandoffs', () => {
  beforeEach(() => vi.clearAllMocks())

  it('renders nothing when no chat is waiting', async () => {
    settingsService.getHandoffs.mockResolvedValue({ data: [] })
    renderWithProviders(<WhatsappHandoffs />)
    await waitFor(() => expect(settingsService.getHandoffs).toHaveBeenCalled())
    expect(screen.queryByRole('region', { name: 'Clientes esperando un asesor' })).not.toBeInTheDocument()
  })

  it('lists waiting chats and hands one back to the bot', async () => {
    settingsService.getHandoffs.mockResolvedValue({ data: [{
      id: 7, phone: '573001112233', name: 'Laura', requestedByClient: true,
      requestedAt: new Date().toISOString(), lastActivityAt: new Date().toISOString(),
    }] })
    settingsService.releaseHandoff.mockResolvedValue({})
    const user = userEvent.setup()
    renderWithProviders(<WhatsappHandoffs />)

    expect(await screen.findByText('1 chat de WhatsApp espera a una persona')).toBeInTheDocument()
    expect(screen.getByText(/Pidió un asesor/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Abrir chat/ })).toHaveAttribute('href', 'https://wa.me/573001112233')

    await user.click(screen.getByRole('button', { name: /Devolver al bot/ }))
    await waitFor(() => expect(settingsService.releaseHandoff).toHaveBeenCalled())
    expect(settingsService.releaseHandoff.mock.calls[0][0]).toBe(7)
  })
})
