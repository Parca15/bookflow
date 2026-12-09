import { useState, useEffect, Suspense } from 'react'
import { Outlet, NavLink, useNavigate, useLocation } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { useQueryClient } from '@tanstack/react-query'
import { cashService } from '../services/cashService'
import toast from 'react-hot-toast'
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
  LogOut,
  Menu,
  X,
  ChevronDown,
} from 'lucide-react'

const ROLE_LABELS = {
  SUPER_ADMIN: 'Super Admin',
  ADMIN: 'Administrador',
  MANAGER: 'Gerente',
  RECEPTIONIST: 'Recepcionista',
  EMPLOYEE: 'Empleado',
}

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
]

const ADMIN_OPEN_KEY = 'bookflow-menu-admin-open'

export default function Layout() {
  const { user, logout, hasPermission } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const queryClient = useQueryClient()
  const [sidebarOpen, setSidebarOpen] = useState(false)
  // undefined = aún no sabemos; null = no hay caja abierta
  const [cashOpen, setCashOpen] = useState(undefined)

  useEffect(() => {
    if (!user?.companyId) return
    cashService.getOpen(user.companyId)
      .then((r) => setCashOpen(r.data ?? null))
      .catch(() => setCashOpen(undefined))
  }, [user?.companyId, location.pathname])

  const handleNavClick = (to) => {
    if (to === '/' && location.pathname === '/') {
      queryClient.invalidateQueries({ queryKey: ['dashboard', user?.companyId] })
    }
  }

  const navItems = allNavItems.filter((item) => {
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

  useEffect(() => {
    setSidebarOpen(false)
    if (location.pathname === '/' && user?.companyId) {
      queryClient.invalidateQueries({ queryKey: ['dashboard', user.companyId] })
    }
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
            `flex items-center gap-3 px-4 py-3 rounded-xl text-sm font-medium transition-all duration-200 ${
              isActive
                ? 'bg-brand-500/15 !text-brand-700 font-semibold shadow-[inset_3px_0_0_rgb(var(--c-brand-500))]'
                : 'hover:bg-apple-hover hover:!text-[var(--apple-text)]'
            }`
         }
        style={{ color: 'var(--apple-secondary)' }}
      >
        <Icon className="w-5 h-5 shrink-0" />
        {label}
      </NavLink>
  )

  const handleLogout = async () => {
    if (cashOpen && cashOpen.status === 'OPEN') {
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
        className={`fixed inset-y-0 left-0 z-50 w-64 material-solid sidebar-ink flex flex-col transform transition-transform duration-300 ease-in-out lg:translate-x-0 lg:sticky lg:top-0 lg:h-screen lg:z-auto ${
          sidebarOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
        style={{ borderColor: 'var(--apple-border)' }}
      >
        <div className="p-5 flex items-center justify-between border-b border-apple-border">
          <Logo size={40} subtitle="Gestión para salones" />
          <button
            onClick={() => setSidebarOpen(false)}
            aria-label="Cerrar menú"
            className="lg:hidden p-2 rounded-lg hover:bg-apple-hover transition-colors"
            style={{ color: 'var(--apple-secondary)' }}
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <nav className="flex-1 p-4 overflow-y-auto" aria-label="Menú principal">
          <div className="space-y-1">
            {dailyItems.map(renderLink)}
          </div>
          {adminItems.length > 0 && (
            <div className="mt-5">
              <button
                type="button"
                onClick={toggleAdmin}
                aria-expanded={adminOpen}
                aria-controls="menu-admin"
                className="w-full flex items-center justify-between px-4 py-2 text-xs font-semibold uppercase tracking-wide rounded-lg hover:bg-apple-hover transition-colors"
                style={{ color: 'var(--apple-secondary)' }}
              >
                Administración
                <ChevronDown className={`w-4 h-4 transition-transform duration-200 ${adminOpen ? 'rotate-180' : ''}`} />
              </button>
              {adminOpen && (
                <div id="menu-admin" className="mt-1 space-y-1 spring-fade">
                  {adminItems.map(renderLink)}
                </div>
              )}
            </div>
          )}
        </nav>

        <div className="p-4 border-t border-apple-border">
          {showCashStatus && (
            <button
              type="button"
              onClick={() => navigate('/cash')}
              className={`w-full mb-3 flex items-center gap-2 px-3 py-2 rounded-xl text-sm font-medium transition-colors ${
                isCashOpen ? 'bg-emerald-500/10 text-emerald-700 hover:bg-emerald-500/20' : 'bg-amber-500/10 text-amber-700 hover:bg-amber-500/20'
              }`}
            >
              <span className={`w-2 h-2 rounded-full ${isCashOpen ? 'bg-emerald-500' : 'bg-amber-500'}`} />
              {isCashOpen ? 'Caja abierta' : 'Caja cerrada · Abrir'}
            </button>
          )}
          <div className="flex items-center gap-3 mb-3">
            <div className="w-9 h-9 shrink-0 rounded-full bg-gradient-to-br from-brand-500 to-accent-400 flex items-center justify-center">
              <span className="text-xs font-semibold text-white">
                {user?.fullName?.charAt(0) || 'U'}
              </span>
            </div>
            <div className="flex-1 min-w-0">
              <p className="text-sm font-semibold truncate">{user?.fullName}</p>
              <p className="text-xs" style={{ color: 'var(--apple-secondary)' }}>
                {user?.role ? (ROLE_LABELS[user.role] || user.role) : 'Sin rol'}
                {user?.roleLevel ? ` · Nivel ${user.roleLevel}` : ''}
              </p>
            </div>
          </div>
          <div className="flex items-center gap-2">
            <button
              onClick={handleLogout}
              className="flex-1 flex items-center gap-2 px-3 py-2 rounded-xl text-sm font-medium transition-colors hover:bg-surface-hover"
              style={{ color: 'var(--apple-secondary)' }}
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
