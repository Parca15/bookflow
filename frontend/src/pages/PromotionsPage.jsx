import { useState, useEffect } from 'react'
import { useCachedServices } from '../services/useCachedServices'
import { useAuth } from '../context/AuthContext'
import { promotionService } from '../services/promotionService'
import { BentoStatCard } from '../components/BentoCard'
import { Percent, Ticket, Plus } from 'lucide-react'
import toast from 'react-hot-toast'
import PromotionCard from './PromotionCard'
import PromotionFormModal from './PromotionFormModal'
import {
  TYPE_LABELS,
  discountText,
  emptyPromotionForm,
  promotionToForm,
  validatePromotionForm,
  buildPromotionPayload,
} from './promotionHelpers'
import useConfirm from '../hooks/useConfirm'

export default function PromotionsPage() {
  const { user } = useAuth()
  const cachedApi = useCachedServices()
  const [confirm, confirmDialog] = useConfirm()
  const [promotions, setPromotions] = useState([])
  const [catalog, setCatalog] = useState([])
  const [loading, setLoading] = useState(true)
  const [filter, setFilter] = useState('active')
  const [codeSearch, setCodeSearch] = useState('')
  const [codeResult, setCodeResult] = useState(null)

  // Modal crear/editar
  const [showForm, setShowForm] = useState(false)
  const [editing, setEditing] = useState(null)
  const [saving, setSaving] = useState(false)
  const [form, setForm] = useState(() => emptyPromotionForm())

  useEffect(() => {
    loadData()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  const loadData = async () => {
    try {
      const [promoRes, catRes] = await Promise.allSettled([
        promotionService.getAll(user.companyId),
        cachedApi.catalog(user.companyId),
      ])
      if (promoRes.status === 'fulfilled') setPromotions(promoRes.value.data || [])
      else toast.error('Error al cargar promociones')
      if (catRes.status === 'fulfilled') setCatalog(catRes.value.data || [])
      // eslint-disable-next-line no-empty
    } catch (e) {} finally {
      setLoading(false)
    }
  }

  const openCreate = () => {
    setEditing(null)
    setForm(emptyPromotionForm())
    setShowForm(true)
  }

  const openEdit = (promo) => {
    setEditing(promo)
    setForm(promotionToForm(promo))
    setShowForm(true)
  }

  const toggleService = (id) => {
    setForm((f) => ({
      ...f,
      serviceIds: f.serviceIds.includes(id)
        ? f.serviceIds.filter((x) => x !== id)
        : [...f.serviceIds, id],
    }))
  }

  const handleSubmit = async (e) => {
    e.preventDefault()
    const error = validatePromotionForm(form)
    if (error) return toast.error(error)

    const payload = buildPromotionPayload(form)
    setSaving(true)
    try {
      if (editing) {
        await promotionService.update(user.companyId, editing.id, payload)
        toast.success('Promoción actualizada')
      } else {
        await promotionService.create(user.companyId, payload)
        toast.success('Promoción creada')
      }
      setShowForm(false)
      loadData()
    } catch (err) {
      toast.error(err.response?.data?.message || 'Error al guardar')
    } finally {
      setSaving(false)
    }
  }

  const handleDeactivate = async (promo) => {
    if (!(await confirm({ title: 'Desactivar promoción', message: `¿Desactivar "${promo.name}"?`, confirmText: 'Desactivar' }))) return
    try {
      await promotionService.deactivate(user.companyId, promo.id)
      toast.success('Promoción desactivada')
      loadData()
    } catch (err) {
      toast.error(err.response?.data?.message || 'Error al desactivar')
    }
  }

  const handleCodeSearch = async (e) => {
    e.preventDefault()
    if (!codeSearch.trim()) return
    try {
      const { data } = await promotionService.getByCode(user.companyId, codeSearch.trim())
      setCodeResult(data)
    } catch (err) {
      setCodeResult(null)
      toast('No existe cupón con ese código')
    }
  }

  const filtered =
    filter === 'active'
      ? promotions.filter((p) => p.status === 'ACTIVE')
      : promotions

  if (loading) {
    return (
      <div className="flex items-center justify-center h-64">
        <div className="animate-spin w-8 h-8 border-2 border-brand-500 border-t-transparent rounded-full" />
      </div>
    )
  }

  return (
    <div>
      {confirmDialog}
      <div className="flex flex-wrap items-center justify-between gap-3 mb-8">
        <div>
          <h1 className="text-3xl font-bold">Promociones</h1>
          <p className="text-apple-secondary mt-1">
            {promotions.filter((p) => p.status === 'ACTIVE').length} activas de {promotions.length}
          </p>
        </div>
        <button onClick={openCreate} className="btn-primary">
          <Plus className="w-5 h-5" />Nueva promoción
        </button>
      </div>

      {/* Buscador por código de cupón */}
      <form onSubmit={handleCodeSearch} className="flex gap-2 mb-4 max-w-md">
        <div className="relative flex-1">
          <Ticket className="absolute left-3 top-1/2 -translate-y-1/2 w-5 h-5 text-apple-secondary" />
          <input
            type="text"
            className="input-field pl-10 uppercase"
            placeholder="Validar cupón por código..."
            value={codeSearch}
            onChange={(e) => setCodeSearch(e.target.value)}
          />
        </div>
        <button type="submit" className="btn-secondary px-4">Buscar</button>
      </form>

      {codeResult && (
        <BentoStatCard
          icon={Ticket}
          label={codeResult.name}
          value={`${discountText(codeResult)} · ${TYPE_LABELS[codeResult.type]}`}
          color={codeResult.status === 'ACTIVE' ? 'green' : 'red'}
        />
      )}

      {/* Filtros */}
      <div className="flex gap-2 mb-4 mt-2">
        {[['active', 'Activas'], ['all', 'Todas']].map(([key, label]) => (
          <button
            key={key}
            onClick={() => setFilter(key)}
            className={`px-4 py-2 rounded-xl text-base font-medium transition-colors ${
              filter === key ? 'bg-brand-600 text-white' : 'bg-apple-hover text-apple-secondary hover:bg-stone-100'
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      {/* Grid promociones */}
      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-3">
        {filtered.map((promo) => (
          <PromotionCard key={promo.id} promo={promo} onEdit={openEdit} onDeactivate={handleDeactivate} />
        ))}
      </div>

      {filtered.length === 0 && (
        <div className="text-center py-12 text-apple-secondary">
          <Percent className="w-12 h-12 mx-auto mb-4 opacity-50" />
          <p>No hay promociones {filter === 'active' ? 'activas' : ''}. Crea la primera</p>
        </div>
      )}

      <PromotionFormModal
        isOpen={showForm}
        editing={editing}
        form={form}
        setForm={setForm}
        catalog={catalog}
        onToggleService={toggleService}
        onSubmit={handleSubmit}
        saving={saving}
        onClose={() => setShowForm(false)}
      />
    </div>
  )
}
