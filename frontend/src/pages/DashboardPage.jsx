import { useState } from 'react'
import { useAuth } from '../context/AuthContext'
import { useQuery } from '@tanstack/react-query'
import { reportService } from '../services/reportService'
import LoadingSpinner from '../components/LoadingSpinner'
import DashboardStats from './DashboardStats'
import TodayAgenda from './TodayAgenda'
import PaymentMethods from './PaymentMethods'
import CashCard from './CashCard'
import ExpensesCard from './ExpensesCard'
import MonthlySummary from './MonthlySummary'
import { TopServices, RecentAppointments } from './ServiceCards'
import MonthCalendar from './MonthCalendar'
import { format } from 'date-fns'
import { es } from 'date-fns/locale'
import { Link } from 'react-router-dom'
import { CalendarPlus, Wallet, UserPlus } from 'lucide-react'

function greeting(date = new Date()) {
  const h = date.getHours()
  if (h < 12) return 'Buenos días'
  if (h < 19) return 'Buenas tardes'
  return 'Buenas noches'
}

const QUICK_ACTIONS = [
  { to: '/calendar', icon: CalendarPlus, label: 'Agendar cita' },
  { to: '/cash', icon: Wallet, label: 'Caja' },
  { to: '/clients', icon: UserPlus, label: 'Clientes' },
]

export default function DashboardPage() {
  const { user } = useAuth()
  const [monthAnchor, setMonthAnchor] = useState(new Date())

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
    totalServicesSold: d.topServices?.length || 0,
    cashPayments: d.cashPayments,
    cardPayments: d.cardPayments,
    transferPayments: d.transferPayments,
    otherPayments: d.otherPayments,
    cashExpenses: d.cashExpenses,
    cardExpenses: d.cardExpenses,
    transferExpenses: d.transferExpenses,
    otherExpenses: d.otherExpenses,
    totalExpenses: d.totalExpenses,
    topServices: d.topServices,
    recentAppointments: d.recentAppointments,
  }

  const monthlyReport = {
    totalPayments: d.monthlyPayments,
    totalExpenses: d.monthlyExpenses,
    netResult: d.monthlyNetResult,
    totalAppointments: d.monthlyTotalAppointments,
    completedAppointments: d.monthlyCompletedAppointments,
    cancelledAppointments: d.monthlyCancelledAppointments,
  }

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

      <DashboardStats dailyReport={dailyReport} />

      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4 mb-4">
        <TodayAgenda todayAppointments={todayAppointments} clientMap={clientMap} />
        <PaymentMethods dailyReport={dailyReport} />
      </div>

      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4 mb-4">
        <CashCard cashRegister={d.cashRegister} />
        <ExpensesCard dailyReport={dailyReport} />
        <MonthlySummary monthlyReport={monthlyReport} />
      </div>

      <div className="grid grid-cols-1 md:grid-cols-2 gap-4 mb-4">
        <TopServices topServices={dailyReport.topServices} />
        <RecentAppointments recentAppointments={dailyReport.recentAppointments} />
      </div>

      <MonthCalendar monthAnchor={monthAnchor} setMonthAnchor={setMonthAnchor} aptCounts={d.appointmentCountsByDate || {}} />
    </div>
  )
}
