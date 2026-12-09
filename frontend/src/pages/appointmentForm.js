// Lógica compartida por el formulario de "Nueva cita" (Citas y Calendario)

export function emptyAppointmentForm(appointmentDate, startTime = '09:00') {
  return { clientId: '', employeeId: '', appointmentDate, startTime, notes: '', serviceIds: [] }
}

// Agrega el id si no está, o lo quita si ya está
export function toggleId(ids, id) {
  return ids.includes(id) ? ids.filter((x) => x !== id) : [...ids, id]
}

// Servicios elegidos del catálogo, precio total y duración total en minutos
export function summarizeServices(catalog, serviceIds) {
  const selectedServices = catalog.filter((c) => serviceIds.includes(c.id))
  const totalPrice = selectedServices.reduce((acc, s) => acc + (parseFloat(s.price) || 0), 0)
  const totalMinutes = selectedServices.reduce((acc, s) => acc + (parseInt(s.durationMinutes) || 0), 0)
  return { selectedServices, totalPrice, totalMinutes }
}

// Devuelve el mensaje de error, o null si el formulario es válido
export function validateAppointmentForm(form) {
  if (!form.clientId) return 'Selecciona el cliente'
  if (!form.employeeId) return 'Selecciona el empleado'
  if (form.serviceIds.length === 0) return 'Selecciona al menos un servicio'
  return null
}

export function buildAppointmentPayload(form) {
  return {
    clientId: parseInt(form.clientId),
    employeeId: parseInt(form.employeeId),
    appointmentDate: form.appointmentDate,
    startTime: form.startTime,
    notes: form.notes.trim() || null,
    services: form.serviceIds.map((id) => ({ catalogId: id })),
  }
}

// Mensaje que impide abrir el formulario si faltan datos base, o null si se puede
export function missingSetupMessage({ clients, employees, catalog }) {
  if (clients.length === 0) return 'Primero registra un cliente'
  if (employees.length === 0) return 'Primero registra un empleado con horario'
  if (catalog.length === 0) return 'Primero crea servicios en el catálogo'
  return null
}
