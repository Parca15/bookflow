import { lazy, Suspense } from 'react'
import { BrowserRouter, Routes, Route, useLocation } from 'react-router-dom'
import { Toaster } from 'react-hot-toast'
import { AuthProvider } from './context/AuthContext'
import QueryProvider from './providers/QueryProvider'
import { ThemeProvider } from './theme/ThemeContext'
import Layout from './components/Layout'
import ErrorBoundary from './components/ErrorBoundary'
import LoadingSpinner from './components/LoadingSpinner'
import PrivateRoute from './components/PrivateRoute'
import { pageLoaders } from './pageLoaders'

const LoginPage = lazy(pageLoaders['/login'])
const DashboardPage = lazy(pageLoaders['/'])
const AppointmentsPage = lazy(pageLoaders['/appointments'])
const CalendarPage = lazy(pageLoaders['/calendar'])
const CashRegisterPage = lazy(pageLoaders['/cash'])
const ClientsPage = lazy(pageLoaders['/clients'])
const ReportsPage = lazy(pageLoaders['/reports'])
const PaymentsPage = lazy(pageLoaders['/payments'])
const ExpensesPage = lazy(pageLoaders['/expenses'])
const CatalogPage = lazy(pageLoaders['/catalog'])
const EmployeesPage = lazy(pageLoaders['/employees'])
const PromotionsPage = lazy(pageLoaders['/promotions'])
const CompaniesPage = lazy(pageLoaders['/companies'])
const UsersPage = lazy(pageLoaders['/users'])
const RolesPage = lazy(pageLoaders['/roles'])
const SettingsPage = lazy(pageLoaders['/settings'])
const NotFoundPage = lazy(pageLoaders['*'])

// Entrada suave de cada página con CSS (antes usaba la librería motion, ~32 KB
// comprimidos que se descargaban antes de mostrar nada)
function PageTransition({ children }) {
  const { pathname } = useLocation()
  return <div key={pathname} className="page-enter">{children}</div>
}

function App() {
  return (
    <ErrorBoundary>
      <ThemeProvider>
      <QueryProvider>
        <AuthProvider>
          <BrowserRouter>
          <Toaster
            position="top-right"
            toastOptions={{
              style: {
                background: 'var(--apple-card)',
                color: 'var(--apple-text)',
                border: '1px solid var(--apple-border)',
                borderRadius: '12px',
                fontFamily: 'system-ui, -apple-system, sans-serif',
                boxShadow: 'var(--apple-shadow-lg)',
              },
            }}
          />
          <Suspense fallback={<LoadingSpinner />}>
              <Routes>
                <Route path="/login" element={<LoginPage />} />
                <Route path="/" element={<PrivateRoute><Layout /></PrivateRoute>}>
                  <Route index element={<PageTransition><DashboardPage /></PageTransition>} />
                  <Route path="appointments" element={<PageTransition><AppointmentsPage /></PageTransition>} />
                  <Route path="calendar" element={<PageTransition><CalendarPage /></PageTransition>} />
                  <Route path="payments" element={<PageTransition><PaymentsPage /></PageTransition>} />
                  <Route path="expenses" element={<PageTransition><ExpensesPage /></PageTransition>} />
                  <Route path="cash" element={<PageTransition><CashRegisterPage /></PageTransition>} />
                  <Route path="clients" element={<PageTransition><ClientsPage /></PageTransition>} />
                  <Route path="catalog" element={<PageTransition><CatalogPage /></PageTransition>} />
                  <Route path="employees" element={<PageTransition><EmployeesPage /></PageTransition>} />
                  <Route path="promotions" element={<PageTransition><PromotionsPage /></PageTransition>} />
                  <Route path="companies" element={<PageTransition><CompaniesPage /></PageTransition>} />
                  <Route path="users" element={<PageTransition><UsersPage /></PageTransition>} />
                  <Route path="roles" element={<PageTransition><RolesPage /></PageTransition>} />
                  <Route path="reports" element={<PageTransition><ReportsPage /></PageTransition>} />
                  <Route path="settings" element={<PageTransition><SettingsPage /></PageTransition>} />
                  <Route path="*" element={<PageTransition><NotFoundPage /></PageTransition>} />
                </Route>
              </Routes>
          </Suspense>
          </BrowserRouter>
        </AuthProvider>
      </QueryProvider>
      </ThemeProvider>
    </ErrorBoundary>
  )
}

export default App
