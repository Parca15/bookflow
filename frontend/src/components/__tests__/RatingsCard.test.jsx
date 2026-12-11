import { describe, it, expect, vi, beforeEach } from 'vitest'
import { screen } from '@testing-library/react'
import RatingsCard from '../RatingsCard'
import { reportService } from '../../services/reportService'
import { renderWithProviders } from '../../test/renderWithProviders'

vi.mock('../../services/reportService', () => ({ reportService: { getRatings: vi.fn() } }))

describe('RatingsCard', () => {
  beforeEach(() => vi.clearAllMocks())

  it('explains how ratings arrive when there are none', async () => {
    reportService.getRatings.mockResolvedValue({ data: { average: 0, count: 0, byEmployee: [], recent: [] } })
    renderWithProviders(<RatingsCard />)
    expect(await screen.findByText(/Aún no hay calificaciones/)).toBeInTheDocument()
  })

  it('shows the average, each professional and recent comments', async () => {
    reportService.getRatings.mockResolvedValue({ data: {
      average: 4.5, count: 2,
      byEmployee: [{ employeeId: 1, employeeName: 'Ana', average: 4.5, count: 2 }],
      recent: [{ score: 3, comment: 'Tocó esperar un poco', employeeName: 'Ana', createdAt: '2026-12-10T15:00:00' }],
    } })
    renderWithProviders(<RatingsCard />)
    expect(await screen.findByText('2 calificaciones')).toBeInTheDocument()
    expect(screen.getByText('Ana')).toBeInTheDocument()
    expect(screen.getByText(/Tocó esperar un poco/)).toBeInTheDocument()
  })
})
