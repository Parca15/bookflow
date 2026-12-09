import { render } from '@testing-library/react'
import { MemoryRouter, Routes, Route, useLocation } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'

// Muestra la ruta actual para poder verificar navegaciones en los tests
export const ROUTER_FUTURE = { v7_startTransition: true, v7_relativeSplatPath: true }

export function LocationDisplay() {
  const location = useLocation()
  return <div data-testid="location">{location.pathname}</div>
}

export function createTestQueryClient() {
  return new QueryClient({
    defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { retry: false } },
  })
}

// Renderiza con router en memoria y React Query. `path` permite montar el
// componente dentro de una ruta concreta (útil para páginas con useNavigate).
export function renderWithProviders(ui, { route = '/', path = '*', queryClient = createTestQueryClient(), extraRoutes = null } = {}) {
  const result = render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={[route]} future={ROUTER_FUTURE}>
        <Routes>
          <Route path={path} element={<>{ui}<LocationDisplay /></>} />
          {extraRoutes}
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>
  )
  return { ...result, queryClient }
}
