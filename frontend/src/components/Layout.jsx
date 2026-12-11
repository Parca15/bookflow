import { useState, useEffect, Suspense } from 'react'
import { useCachedServices, cashOpenQuery } from '../services/useCachedServices'
import { Outlet, NavLink, useNavigate, useLocation } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import toast from 'react-hot-toast'
import { format } from 'date-fns'
import { ROLE_LABELS } from '../utils/format'
import { es } from 'date-fns/locale'
import LoadingSpinner from './LoadingSpinner'
import { prefetchPage } from '../pageLoaders'
import Logo, { LogoMark } from './Logo'
import ThemeToggle from './ThemeToggle'
import {
  LayoutDashboard,
  CalendarDays,
  Wallet,
  TrendingDown,
  Users,
  Scissors,
  UserCog,
  Percent,
  BarChart3,
  Building2,
  Shield,
  Settings,
  LogOut,
  Menu,
  X,
  ChevronDown,
} from 'lucide-react'


// "Día a día" siempre a la vista; "Administración" se pliega para que el menú no
// abrume (se abre sola si estás en una de esas páginas y recuerda si la dejaste abierta).
const allNavItems = [
  { to: '/', icon: LayoutDashboard, label: 'Dashboard', module: 'DASHBOARD', group: 'daily' },
  { to: '/calendar', icon: CalendarDays, label: 'Calendario', module: 'CALENDAR', group: 'daily' },
  { to: '/cash', icon: Wallet, label: 'Caja', module: 'CASH_REGISTER', group: 'daily' },
  { to: '/clients', icon: Users, label: 'Clientes', module: 'CLIENTS', group: 'daily' },
  { to: '/expenses', icon: TrendingDown, label: 'Gastos', module: 'EXPENSES', group: 'daily' },
  { to: '/reports', icon: BarChart3, label: 'Reportes', module: 'REPORTS', group: 'admin' },
  { to: '/catalog', icon: Scissors, label: 'Catálogo', module: 'CATALOG', group: 'admin' },
  { to: '/employees', icon: UserCog, label: 'Empleados', module: 'EMPLOYEES', group: 'admin' },
  { to: '/promotions', icon: Percent, label: 'Promociones', module: 'PROMOTIONS', group: 'admin' },
  { to: '/companies', icon: Building2, label: 'Empresas', module: 'COMPANIES', group: 'admin' },
  { to: '/users', icon: Users, label: 'Usuarios', module: 'USERS', group: 'admin' },
  { to: '/roles', icon: Shield, label: 'Roles', module: 'USERS', group: 'admin' },
  // Solo administradores de un negocio (no depende de permisos por módulo).
  { to: '/settings', icon: Settings, label: 'Configuración', roles: ['ADMIN', 'SUPER_ADMIN'], needsCompany: true, group: 'admin' },
]

const ADMIN_OPEN_KEY = 'bookflow-menu-admin-open'

export default function Layout() {
  const { user, logout, hasPermission } = useAuth()
  const cachedApi = useCachedServices()
  const navigate = useNavigate()
  const location = useLocation()
  const queryClient = useQueryClient()
  const [sidebarOpen, setSidebarOpen] = useState(false)
  // El menú escucha la misma caché que usa la pantalla de caja: al abrir o cerrar
  // la caja se invalida y el menú se actualiza solo, sin tener que cambiar de pantalla.
  const cashQuery = useQuery({ ...cashOpenQuery(user?.companyId), enabled: !!user?.companyId })
  // undefined = aún no sabemos (o no hay caja abierta); objeto = caja abierta
  const cashOpen = cashQuery.data?.ok ? (cashQuery.data.data ?? null) : undefined

  useEffect(() => {
    if (!user?.companyId) return
    // Se revisa al cambiar de pantalla, pero desde la caché: la pantalla que se abre
    // suele pedir lo mismo y así sale una sola petición.
    cachedApi.cashOpen(user.companyId).catch(() => {})
  }, [user?.companyId, location.pathname])

  const handleNavClick = (to) => {
    if (to === '/' && location.pathname === '/') {
      queryClient.invalidateQueries({ queryKey: ['dashboard', user?.companyId] })
    }
  }

  const navItems = allNavItems.filter((item) => {
    if (item.roles) return item.roles.includes(user?.role) && (!item.needsCompany || !!user?.companyId)
    if (!user?.permissions || user.permissions.length === 0) return true
    return hasPermission(item.module)
  })

  // Cerrar el menú en celular con la tecla Escape
  useEffect(() => {
    if (!sidebarOpen) return
    const onKey = (e) => { if (e.key === 'Escape') setSidebarOpen(false) }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [sidebarOpen])

  // Cuando el navegador esté libre, adelantar la descarga de las pantallas más usadas
  useEffect(() => {
    const idle = window.requestIdleCallback || ((cb) => setTimeout(cb, 1500))
    const cancel = window.cancelIdleCallback || clearTimeout
    const id = idle(() => navItems.slice(0, 4).forEach(({ to }) => prefetchPage(to)))
    return () => cancel(id)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  const currentItem = allNavItems.find((item) =>
    item.to === '/' ? location.pathname === '/' : location.pathname.startsWith(item.to)
  )
  const isCashOpen = cashOpen?.status === 'OPEN'
  const canSeeCash = !user?.permissions?.length || hasPermission('CASH_REGISTER')
  const showCashStatus = !!user?.companyId && canSeeCash && cashOpen !== undefined

  // Al volver al inicio no hace falta invalidar el dashboard: su consulta tiene
  // staleTime 0 y se vuelve a pedir sola al montarse. Invalidarlo aquí mandaba la
  // misma petición dos veces seguidas, y es la más pesada para el servidor.
  useEffect(() => {
    setSidebarOpen(false)
  }, [location.pathname])

  const dailyItems = navItems.filter((i) => i.group === 'daily')
  const adminItems = navItems.filter((i) => i.group === 'admin')
  const inAdminPage = currentItem?.group === 'admin'
  const [adminPref, setAdminPref] = useState(() => {
    try { return localStorage.getItem(ADMIN_OPEN_KEY) === '1' } catch { return false }
  })
  const adminOpen = adminPref || inAdminPage
  const toggleAdmin = () => {
    const next = !adminOpen
    setAdminPref(next)
    try { localStorage.setItem(ADMIN_OPEN_KEY, next ? '1' : '0') } catch { /* sin almacenamiento */ }
  }

  const renderLink = ({ to, icon: Icon, label }) => (
      <NavLink
        key={to}
        to={to}
        end={to === '/'}
        onClick={() => handleNavClick(to)}
        onMouseEnter={() => prefetchPage(to)}
        onFocus={() => prefetchPage(to)}
        onTouchStart={() => prefetchPage(to)}
        className={({ isActive }) =>
          `sidebar-link relative flex items-center gap-3 px-3 py-2.5 rounded-lg text-[15px] transition-colors duration-150 ${
            isActive ? 'is-active font-semibold' : 'font-medium'
          }`
        }
      >
        <Icon className="w-[18px] h-[18px] shrink-0" strokeWidth={1.75} />
        {label}
      </NavLink>
  )

  const handleLogout = async () => {
    // Se pregunta al servidor en el momento: lo que muestra el menú puede ser viejo
    // (por ejemplo, si la caja se acaba de cerrar). Si no se puede saber, se deja salir.
    const current = user?.companyId
      ? await cachedApi.cashOpen(user.companyId, { fresh: true }).then((r) => r.data).catch(() => null)
      : null
    if (current?.status === 'OPEN') {
      toast.error('Debes cerrar la caja antes de cerrar sesión')
      navigate('/cash')
      return
    }
    logout()
    navigate('/login')
  }

  return (
    <div className="min-h-screen flex">
      {sidebarOpen && (
        <div
          className="fixed inset-0 bg-black/50 z-40 lg:hidden"
          onClick={() => setSidebarOpen(false)}
        />
      )}

      <aside
        className={`fixed inset-y-0 left-0 z-50 w-64 sidebar-ink flex flex-col transform transition-transform duration-300 ease-in-out lg:translate-x-0 lg:sticky lg:top-0 lg:h-screen lg:z-auto ${
          sidebarOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <div className="px-5 pt-6 pb-5 flex items-center justify-between">
          <Logo size={36} />
          <button
            onClick={() => setSidebarOpen(false)}
            aria-label="Cerrar menú"
            className="lg:hidden p-2 rounded-lg hover:bg-apple-hover transition-colors text-apple-secondary"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* El día de un vistazo: fecha y estado de la caja */}
        <div className="mx-4 mb-4 rounded-xl sidebar-panel px-3.5 py-3">
          <p className="text-[11px] font-semibold uppercase tracking-[0.14em] text-apple-secondary first-letter:uppercase">
            {format(new Date(), "EEEE d 'de' MMMM", { locale: es })}
          </p>
          {showCashStatus && (
            <button
              type="button"
              onClick={() => navigate('/cash')}
              className="mt-1.5 flex items-center gap-2 text-sm font-medium hover:underline"
            >
              <span className={`relative flex w-2 h-2`}>
                {isCashOpen && <span className="absolute inset-0 rounded-full bg-emerald-400 animate-ping opacity-60" />}
                <span className={`relative w-2 h-2 rounded-full ${isCashOpen ? 'bg-emerald-400' : 'bg-amber-400'}`} />
              </span>
              {isCashOpen ? 'Caja abierta' : 'Caja cerrada · Abrir'}
            </button>
          )}
        </div>

        <nav className="flex-1 px-3 overflow-y-auto" aria-label="Menú principal">
          <div className="space-y-0.5">
            {dailyItems.map(renderLink)}
          </div>
          {adminItems.length > 0 && (
            <div className="mt-6">
              <button
                type="button"
                onClick={toggleAdmin}
                aria-expanded={adminOpen}
                aria-controls="menu-admin"
                className="w-full flex items-center justify-between px-3 py-2 text-[11px] font-semibold uppercase tracking-[0.14em] rounded-lg text-apple-secondary hover:text-apple-text transition-colors"
              >
                Administración
                <ChevronDown className={`w-4 h-4 transition-transform duration-200 ${adminOpen ? 'rotate-180' : ''}`} />
              </button>
              {adminOpen && (
                <div id="menu-admin" className="mt-0.5 space-y-0.5 spring-fade">
                  {adminItems.map(renderLink)}
                </div>
              )}
            </div>
          )}
        </nav>

        <div className="p-3 mt-2">
          <div className="flex items-center gap-3 rounded-xl sidebar-panel p-2.5">
            <div className="w-9 h-9 shrink-0 rounded-full sidebar-avatar flex items-center justify-center text-xs font-semibold">
              {(user?.fullName || 'U').split(' ').map((p) => p[0]).slice(0, 2).join('').toUpperCase()}
            </div>
            <div className="flex-1 min-w-0">
              <p className="text-sm font-semibold truncate">{user?.fullName}</p>
              <p className="text-xs truncate text-apple-secondary">
                {user?.role ? (ROLE_LABELS[user.role] || user.role) : 'Sin rol'}
              </p>
            </div>
          </div>
          <div className="flex items-center justify-between mt-2 px-1">
            <button
              onClick={handleLogout}
              className="flex items-center gap-2 px-2 py-1.5 rounded-lg text-sm text-apple-secondary hover:text-apple-text hover:bg-apple-hover transition-colors"
            >
              <LogOut className="w-4 h-4" />
              Cerrar sesión
            </button>
            <ThemeToggle />
          </div>
        </div>
      </aside>

      <main className="flex-1 overflow-auto min-w-0">
        <div className="lg:hidden sticky top-0 z-30 toolbar px-4 py-3 flex items-center gap-3">
          <button
            onClick={() => setSidebarOpen(true)}
            aria-label="Abrir menú"
            aria-expanded={sidebarOpen}
            className="p-2 rounded-lg hover:bg-apple-hover transition-colors"
            style={{ color: 'var(--apple-text)' }}
          >
            <Menu className="w-5 h-5" />
          </button>
          <div className="flex items-center gap-2 min-w-0 flex-1">
            <LogoMark size={30} />
            <span className="font-bold text-sm truncate">{currentItem?.label || 'BookFlow'}</span>
          </div>
          {showCashStatus && (
            <button
              type="button"
              onClick={() => navigate('/cash')}
              className="shrink-0 flex items-center gap-1.5 text-xs font-medium px-2.5 py-1 rounded-full"
              style={{ color: 'var(--apple-secondary)', background: 'var(--apple-hover)' }}
              aria-label={isCashOpen ? 'Caja abierta' : 'Caja cerrada'}
            >
              <span className={`w-2 h-2 rounded-full ${isCashOpen ? 'bg-emerald-500' : 'bg-amber-500'}`} />
              Caja
            </button>
          )}
          <ThemeToggle />
        </div>

        <div className="p-4 sm:p-6 lg:p-8 max-w-7xl mx-auto">
          {/* Suspense propio: al abrir una página que aún no se ha descargado, el menú
              se queda en su lugar y solo el contenido muestra el indicador de carga */}
          <Suspense fallback={<LoadingSpinner />}>
            <Outlet />
          </Suspense>
        </div>
      </main>
    </div>
  )
}
