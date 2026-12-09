import { useAuth } from '../context/AuthContext'
import { useQuery } from '@tanstack/react-query'
import { reportService } from '../services/reportService'
import LoadingSpinner from '../components/LoadingSpinner'
import TodayAgenda from './TodayAgenda'
import DayMoneyCard from './DayMoneyCard'
import { BentoStatCard } from '../components/BentoCard'
import { fmt } from './dashboardHelpers'
import { format } from 'date-fns'
import { es } from 'date-fns/locale'
import { Link } from 'react-router-dom'
import { CalendarPlus, Wallet, UserPlus, DollarSign, Calendar, ArrowRight } from 'lucide-react'

function greeting(date = new Date()) {
  const h = date.getHours()
  if (h < 12) return 'Buenos días'
  if (h < 19) return 'Buenas tardes'
  return 'Buenas noches'
}

const QUICK_ACTIONS = [
  { to: '/calendar', icon: CalendarPlus, label: 'Agendar cita' },
  { to: '/clients', icon: UserPlus, label: 'Clientes' },
]

export default function DashboardPage() {
  const { user } = useAuth()

  const { data: res, isLoading, isError, error, refetch } = useQuery({
    queryKey: ['dashboard', user?.companyId],
    queryFn: () => reportService.getDashboard(user.companyId),
    enabled: !!user?.companyId,
    staleTime: 0,
    refetchInterval: 30_000,
    refetchOnWindowFocus: true,
  })

  const d = res?.data

  if (isLoading) return <LoadingSpinner />

  if (isError || !d) {
    return (
      <div className="text-center py-12">
        <p className="text-apple-secondary mb-4">
          Error al cargar el dashboard: {error?.response?.data?.message || error?.message || 'desconocido'}
        </p>
        <button onClick={() => refetch()} className="btn-primary">
          Reintentar
        </button>
      </div>
    )
  }

  const dailyReport = {
    totalPayments: d.todayPayments,
    totalAppointments: d.todayAppointments,
    netResult: d.todayNetResult,
    cashPayments: d.cashPayments,
    cardPayments: d.cardPayments,
    transferPayments: d.transferPayments,
    otherPayments: d.otherPayments,
    cashExpenses: d.cashExpenses,
    cardExpenses: d.cardExpenses,
    transferExpenses: d.transferExpenses,
    otherExpenses: d.otherExpenses,
    totalExpenses: d.totalExpenses,
  }

  const cashOpen = d.cashRegister?.status === 'OPEN'

  const clientMap = {}
  d.todayAppointmentsList?.forEach((a) => { clientMap[a.id] = a.clientName })

  const todayAppointments = (d.todayAppointmentsList || []).map((a) => ({
    id: a.id,
    clientId: a.clientId,
    startTime: a.startTime,
    endTime: a.endTime,
    status: a.status,
    totalPrice: a.totalPrice,
    services: a.serviceNames?.map((name) => ({ name })),
  }))

  return (
    <div>
      <div className="mb-6 flex flex-col sm:flex-row sm:items-end sm:justify-between gap-4">
        <div>
          <p className="text-sm font-medium text-brand-600 first-letter:uppercase">
            {format(new Date(), "EEEE d 'de' MMMM, yyyy", { locale: es })}
          </p>
          <h1 className="text-2xl font-bold tracking-tight mt-1">
            {greeting()}{user?.fullName ? `, ${user.fullName.split(' ')[0]}` : ''}
          </h1>
        </div>
        {/* Atajos a lo que más se hace en el día */}
        <nav aria-label="Accesos rápidos" className="flex flex-wrap gap-2">
          {QUICK_ACTIONS.map(({ to, icon: Icon, label }, i) => (
            <Link
              key={to}
              to={to}
              className={i === 0 ? 'btn-primary !py-2 !px-4 text-sm' : 'btn-secondary !py-2 !px-4 text-sm'}
            >
              <Icon className="w-4 h-4" />
              {label}
            </Link>
          ))}
        </nav>
      </div>

      {/* Lo esencial del día: cuánto entró, cuántas citas hay y cómo está la caja */}
      <div className="grid grid-cols-2 md:grid-cols-3 gap-4 mb-4">
        <BentoStatCard icon={DollarSign} label="Ingresos hoy" value={fmt(dailyReport.totalPayments)} color="green" />
        <BentoStatCard icon={Calendar} label="Citas hoy" value={dailyReport.totalAppointments || 0} color="brand" />
        <Link to="/cash" className="col-span-2 md:col-span-1 bento-card group hover:-translate-y-0.5 flex items-center justify-between gap-3">
          <div>
            <p className="text-sm text-apple-secondary">Caja</p>
            <p className={`text-2xl font-bold tracking-tight ${cashOpen ? 'text-emerald-600' : 'text-amber-600'}`}>
              {cashOpen ? 'Abierta' : 'Cerrada'}
            </p>
            <p className="text-xs text-apple-secondary mt-1">
              {cashOpen ? `Neto en caja ${fmt(d.cashRegister.netResult)}` : 'Toca para abrirla'}
            </p>
          </div>
          <span className={`w-12 h-12 rounded-xl flex items-center justify-center ${cashOpen ? 'bg-emerald-500/15 text-emerald-600' : 'bg-amber-500/15 text-amber-600'}`}>
            <Wallet className="w-6 h-6" />
          </span>
        </Link>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        <div className="lg:col-span-2">
          <TodayAgenda todayAppointments={todayAppointments} clientMap={clientMap} />
        </div>
        <DayMoneyCard day={dailyReport} />
      </div>

      <Link
        to="/reports"
        className="mt-4 inline-flex items-center gap-1.5 text-sm font-medium text-brand-600 hover:underline"
      >
        Resumen del mes, servicios más vendidos y más en Reportes
        <ArrowRight className="w-4 h-4" />
      </Link>
    </div>
  )
}
