import { describe, it, expect, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import { MemoryRouter, Routes, Route } from 'react-router-dom'
import PrivateRoute from '../PrivateRoute'
import { ROUTER_FUTURE } from '../../test/renderWithProviders'
import { useAuth } from '../../context/AuthContext'

vi.mock('../../context/AuthContext', () => ({ useAuth: vi.fn() }))

const renderAt = () =>
  render(
    <MemoryRouter initialEntries={['/cash']} future={ROUTER_FUTURE}>
      <Routes>
        <Route path="/login" element={<p>Pantalla de login</p>} />
        <Route path="/cash" element={<PrivateRoute><p>Contenido privado</p></PrivateRoute>} />
      </Routes>
    </MemoryRouter>
  )

describe('PrivateRoute', () => {
  it('redirects to /login without a token', () => {
    useAuth.mockReturnValue({ token: null, user: null })
    renderAt()
    expect(screen.getByText('Pantalla de login')).toBeInTheDocument()
    expect(screen.queryByText('Contenido privado')).not.toBeInTheDocument()
  })

  it('shows a spinner while the user is not loaded yet', () => {
    useAuth.mockReturnValue({ token: 'abc', user: null })
    const { container } = renderAt()
    expect(screen.queryByText('Contenido privado')).not.toBeInTheDocument()
    expect(container.querySelector('.animate-spin')).toBeInTheDocument()
  })

  it('renders the protected content for a signed-in user', () => {
    useAuth.mockReturnValue({ token: 'abc', user: { id: 1 } })
    renderAt()
    expect(screen.getByText('Contenido privado')).toBeInTheDocument()
  })
})
