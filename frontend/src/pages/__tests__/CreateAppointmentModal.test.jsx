import { describe, it, expect, vi } from 'vitest'
import { useState } from 'react'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import CreateAppointmentModal from '../CreateAppointmentModal'
import { emptyAppointmentForm, summarizeServices, toggleId } from '../appointmentForm'

const clients = [{ id: 1, firstName: 'Laura', lastName: 'Gómez' }, { id: 2, fullName: 'Pedro Ruiz' }]
const employees = [{ id: 5, name: 'Camila', position: 'Estilista' }]
const catalog = [
  { id: 10, name: 'Corte', price: 25000, durationMinutes: 30 },
  { id: 11, name: 'Tinte', price: 80000, durationMinutes: 90 },
]

// Envuelve el modal con el mismo estado que usan las páginas
function Harness({ onSave = vi.fn((e) => e.preventDefault()), onClose = vi.fn(), saving = false, catalogItems = catalog, clientItems = clients }) {
  const [form, setForm] = useState(emptyAppointmentForm('2026-12-09', '10:00'))
  const { selectedServices, totalPrice, totalMinutes } = summarizeServices(catalogItems, form.serviceIds)
  return (
    <>
      <CreateAppointmentModal
        isOpen
        onClose={onClose}
        createForm={form}
        setCreateForm={setForm}
        clients={clientItems}
        employees={employees}
        catalog={catalogItems}
        selectedServices={selectedServices}
        totalPrice={totalPrice}
        totalMinutes={totalMinutes}
        onSave={onSave}
        saving={saving}
        onToggleService={(id) => setForm((f) => ({ ...f, serviceIds: toggleId(f.serviceIds, id) }))}
      />
      <output data-testid="form">{JSON.stringify(form)}</output>
    </>
  )
}

const formState = () => JSON.parse(screen.getByTestId('form').textContent)

describe('CreateAppointmentModal', () => {
  it('renders nothing when closed', () => {
    const { container } = render(
      <CreateAppointmentModal isOpen={false} createForm={emptyAppointmentForm('2026-12-09')} />
    )
    expect(container).toBeEmptyDOMElement()
  })

  it('shows the selected date in the title and lists clients and employees', () => {
    render(<Harness />)
    expect(screen.getByRole('heading', { name: /9 de diciembre/ })).toBeInTheDocument()
    expect(screen.getByRole('option', { name: 'Laura Gómez' })).toBeInTheDocument()
    expect(screen.getByRole('option', { name: 'Pedro Ruiz' })).toBeInTheDocument()
    expect(screen.getByRole('option', { name: 'Camila — Estilista' })).toBeInTheDocument()
  })

  it('keeps the submit button disabled until client, employee and a service are chosen', async () => {
    const user = userEvent.setup()
    render(<Harness />)
    const submit = screen.getByRole('button', { name: /Crear cita/ })
    expect(submit).toBeDisabled()

    await user.selectOptions(screen.getByLabelText('Cliente'), '1')
    await user.selectOptions(screen.getByLabelText('Empleado'), '5')
    expect(submit).toBeDisabled()

    await user.click(screen.getByRole('button', { name: /Corte/ }))
    expect(submit).toBeEnabled()
  })

  it('updates totals and estimated end time as services are toggled', async () => {
    const user = userEvent.setup()
    render(<Harness />)
    expect(screen.getByText('Sin servicios')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /Corte/ }))
    await user.click(screen.getByRole('button', { name: /Tinte/ }))

    expect(screen.getByText('Corte + Tinte')).toBeInTheDocument()
    expect(screen.getByText(/Duración: 120 min · Fin: 12:00/)).toBeInTheDocument()
    expect(screen.getByLabelText('Fin (estimado)')).toHaveValue('12:00')
    expect(screen.getByText(/105\.000/)).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /Tinte/ }))
    expect(formState().serviceIds).toEqual([10])
    expect(screen.getByLabelText('Fin (estimado)')).toHaveValue('10:30')
  })

  it('submits the form with the entered values', async () => {
    const onSave = vi.fn((e) => e.preventDefault())
    const user = userEvent.setup()
    render(<Harness onSave={onSave} />)

    await user.selectOptions(screen.getByLabelText('Cliente'), '2')
    await user.selectOptions(screen.getByLabelText('Empleado'), '5')
    await user.click(screen.getByRole('button', { name: /Corte/ }))
    await user.type(screen.getByLabelText('Notas (opcional)'), 'Primera visita')
    await user.click(screen.getByRole('button', { name: /Crear cita/ }))

    expect(onSave).toHaveBeenCalledTimes(1)
    expect(formState()).toMatchObject({ clientId: '2', employeeId: '5', serviceIds: [10], notes: 'Primera visita' })
  })

  it('shows the saving state', () => {
    render(<Harness saving />)
    expect(screen.getByRole('button', { name: /Creando/ })).toBeDisabled()
  })

  it('shows a message when the catalog is empty', () => {
    render(<Harness catalogItems={[]} />)
    expect(screen.getByText('No hay servicios en el catálogo')).toBeInTheDocument()
  })

  it('calls onClose from the close button', async () => {
    const onClose = vi.fn()
    const user = userEvent.setup()
    render(<Harness onClose={onClose} />)
    await user.click(screen.getByRole('button', { name: 'Cerrar' }))
    expect(onClose).toHaveBeenCalled()
  })

  it('explains what is missing while the button is disabled', async () => {
    const user = userEvent.setup()
    render(<Harness />)
    expect(screen.getByText('Falta elegir cliente, empleado y al menos un servicio')).toBeInTheDocument()
    await user.selectOptions(screen.getByLabelText('Cliente'), '1')
    expect(screen.getByText('Falta elegir empleado y al menos un servicio')).toBeInTheDocument()
  })

  it('filters long client lists ignoring accents and selects a single match', async () => {
    const many = [
      ...clients,
      { id: 3, firstName: 'José', lastName: 'Pérez' },
      { id: 4, firstName: 'María', lastName: 'López' },
      { id: 5, firstName: 'Andrés', lastName: 'Díaz' },
      { id: 6, firstName: 'Sofía', lastName: 'Ríos' },
      { id: 7, firstName: 'Lucas', lastName: 'Mora' },
    ]
    const user = userEvent.setup()
    render(<Harness clientItems={many} />)
    await user.type(screen.getByLabelText('Buscar cliente'), 'jose')
    expect(screen.queryByRole('option', { name: 'Laura Gómez' })).not.toBeInTheDocument()
    expect(formState().clientId).toBe('3')
  })
})
