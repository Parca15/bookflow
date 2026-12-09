// Cargadores de cada página (code splitting). Se comparten entre App (React.lazy) y
// el menú lateral, que los llama al pasar el mouse o tocar un enlace para que la
// página ya esté descargada cuando el usuario hace clic.
export const pageLoaders = {
  '/login': () => import('./pages/LoginPage'),
  '/': () => import('./pages/DashboardPage'),
  '/appointments': () => import('./pages/AppointmentsPage'),
  '/calendar': () => import('./pages/CalendarPage'),
  '/cash': () => import('./pages/CashRegisterPage'),
  '/clients': () => import('./pages/ClientsPage'),
  '/reports': () => import('./pages/ReportsPage'),
  '/payments': () => import('./pages/PaymentsPage'),
  '/expenses': () => import('./pages/ExpensesPage'),
  '/catalog': () => import('./pages/CatalogPage'),
  '/employees': () => import('./pages/EmployeesPage'),
  '/promotions': () => import('./pages/PromotionsPage'),
  '/companies': () => import('./pages/CompaniesPage'),
  '/users': () => import('./pages/UsersPage'),
  '/roles': () => import('./pages/RolesPage'),
  '/settings': () => import('./pages/SettingsPage'),
  '*': () => import('./pages/NotFoundPage'),
}

const prefetched = new Set()

// Descarga el código de la página sin mostrarla. Ignora errores: si falla, se
// volverá a intentar cuando el usuario navegue de verdad.
export function prefetchPage(path) {
  const load = pageLoaders[path]
  if (!load || prefetched.has(path)) return
  prefetched.add(path)
  load().catch(() => prefetched.delete(path))
}
