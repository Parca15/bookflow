import { useState, useEffect } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { authService } from '../services/authService'
import { Eye, EyeOff, CalendarCheck, Wallet, BarChart3 } from 'lucide-react'
import toast from 'react-hot-toast'
import Logo, { LogoMark } from '../components/Logo'
import ThemeToggle from '../components/ThemeToggle'

const HIGHLIGHTS = [
  { icon: CalendarCheck, text: 'Agenda y citas de todo tu equipo' },
  { icon: Wallet, text: 'Caja, pagos y gastos del día' },
  { icon: BarChart3, text: 'Reportes claros para decidir mejor' },
]

export default function LoginPage() {
  const [showPassword, setShowPassword] = useState(false)
  const [loading, setLoading] = useState(false)
  const [form, setForm] = useState({
    email: '',
    password: '',
  })
  const { login } = useAuth()
  const navigate = useNavigate()

  // Mientras se llena el formulario, la base de datos ya va despertando.
  useEffect(() => { authService.warmUp().catch(() => {}) }, [])

  const handleSubmit = async (e) => {
    e.preventDefault()
    setLoading(true)
    try {
      await login(form.email, form.password)
      toast.success('¡Bienvenido!')
      navigate('/')
    } catch (err) {
      toast.error(err.response?.data?.message || 'Error al autenticar')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="min-h-screen grid lg:grid-cols-2" style={{ backgroundColor: 'var(--apple-bg)' }}>
      {/* Panel de marca (solo en pantallas grandes) */}
      <aside className="hidden lg:flex relative overflow-hidden flex-col justify-between p-12 text-white bg-gradient-to-br from-[#3A3531] via-[#1C1917] to-[#0C0A09]">
        <div className="absolute -top-24 -right-24 w-96 h-96 rounded-full bg-[#E2683C]/25 blur-3xl pointer-events-none" />
        <div className="absolute bottom-0 left-0 w-[28rem] h-[28rem] rounded-full bg-[#B8863A]/15 blur-3xl pointer-events-none" />
        <div className="relative flex items-center gap-3">
          <LogoMark size={44} />
          <span className="font-display text-3xl font-semibold tracking-tight">Book<span className="font-light text-[#EFA27E]">flow</span></span>
        </div>
        <div className="relative max-w-md page-enter">
          <p className="font-display text-5xl font-light leading-[1.05] tracking-tight">
            Tu salón, en orden y fluyendo.
          </p>
          <ul className="mt-8 space-y-4">
            {HIGHLIGHTS.map(({ icon: Icon, text }) => (
              <li key={text} className="flex items-center gap-3 text-white/90">
                <span className="w-9 h-9 rounded-xl bg-white/15 flex items-center justify-center">
                  <Icon className="w-5 h-5" />
                </span>
                {text}
              </li>
            ))}
          </ul>
        </div>
        <p className="relative text-sm text-white/60">Gestión para salones y barberías</p>
      </aside>

      {/* Formulario */}
      <main className="relative flex items-center justify-center p-6 min-h-screen">
        <div className="absolute top-4 right-4">
          <ThemeToggle />
        </div>
        <div className="w-full max-w-sm page-enter">
          <div className="lg:hidden flex justify-center mb-8">
            <Logo size={48} subtitle="Gestión para salones y barberías" />
          </div>

          <h1 className="text-2xl font-bold tracking-tight">Inicia sesión</h1>
          <p className="mt-1 mb-6 text-sm" style={{ color: 'var(--apple-secondary)' }}>
            Entra con el correo de tu cuenta.
          </p>

          <div className="bento-card">
            <form onSubmit={handleSubmit} className="space-y-4">
              <div>
                <label className="label" htmlFor="login-email">Email</label>
                <input id="login-email" className="input-field" type="email" autoComplete="username" placeholder="admin@salon.com" value={form.email}
                  onChange={(e) => setForm({ ...form, email: e.target.value })} required />
              </div>

              <div>
                <label className="label" htmlFor="login-password">Contraseña</label>
                <div className="relative">
                  <input id="login-password" className="input-field pr-10" type={showPassword ? 'text' : 'password'} autoComplete="current-password" placeholder="••••••"
                    value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} required />
                  <button type="button" onClick={() => setShowPassword(!showPassword)}
                    aria-label={showPassword ? 'Ocultar contraseña' : 'Mostrar contraseña'}
                    className="absolute right-3 top-1/2 -translate-y-1/2" style={{ color: 'var(--apple-secondary)' }}>
                    {showPassword ? <EyeOff className="w-5 h-5" /> : <Eye className="w-5 h-5" />}
                  </button>
                </div>
              </div>

              <button
                type="submit" disabled={loading}
                className="btn-primary w-full justify-center py-3 disabled:opacity-50"
              >
                {loading ? 'Cargando...' : 'Entrar'}
              </button>
            </form>
          </div>
        </div>
      </main>
    </div>
  )
}
