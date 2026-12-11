// Lógica compartida por el formulario de "Nueva cita" (Citas y Calendario)

export function emptyAppointmentForm(appointmentDate, startTime = '09:00') {
  return {
    clientId: '', employeeId: '', appointmentDate, startTime, notes: '', serviceIds: [],
    // Abono al agendar: vacío = el valor que exigen los servicios
    depositAmount: '', depositMethod: 'TRANSFER',
  }
}

// Agrega el id si no está, o lo quita si ya está
export function toggleId(ids, id) {
  return ids.includes(id) ? ids.filter((x) => x !== id) : [...ids, id]
}

// ¿El empleado hace todos esos servicios? Sin servicios marcados hace todos.
export function employeeOffers(employee, serviceIds) {
  const own = employee?.serviceIds || []
  if (own.length === 0) return true
  return serviceIds.every((id) => own.includes(id))
}

// Empleados que hacen todos los servicios elegidos
export function employeesForServices(employees, serviceIds) {
  return employees.filter((e) => employeeOffers(e, serviceIds))
}

// Abono que exige un servicio del catálogo (0 si no exige)
export function serviceDeposit(service) {
  return service?.depositRequired ? parseFloat(service.depositAmount) || 0 : 0
}

// Servicios elegidos del catálogo, precio total, duración total en minutos y abono exigido
export function summarizeServices(catalog, serviceIds) {
  const selectedServices = catalog.filter((c) => serviceIds.includes(c.id))
  const totalPrice = selectedServices.reduce((acc, s) => acc + (parseFloat(s.price) || 0), 0)
  const totalMinutes = selectedServices.reduce((acc, s) => acc + (parseInt(s.durationMinutes) || 0), 0)
  const requiredDeposit = selectedServices.reduce((acc, s) => acc + serviceDeposit(s), 0)
  return { selectedServices, totalPrice, totalMinutes, requiredDeposit }
}

// Valor del abono que se va a registrar: el escrito, o el exigido si no se escribió nada
export function effectiveDeposit(form, requiredDeposit = 0) {
  if (form.depositAmount === '' || form.depositAmount == null) return requiredDeposit
  return parseFloat(form.depositAmount) || 0
}

// Devuelve el mensaje de error, o null si el formulario es válido
export function validateAppointmentForm(form, requiredDeposit = 0) {
  if (!form.clientId) return 'Selecciona el cliente'
  if (!form.employeeId) return 'Selecciona el empleado'
  if (form.serviceIds.length === 0) return 'Selecciona al menos un servicio'
  if (requiredDeposit > 0) {
    if (effectiveDeposit(form, requiredDeposit) < requiredDeposit) {
      return 'El abono no cubre el valor que exigen los servicios'
    }
    if (!form.depositMethod) return 'Elige cómo se pagó el abono'
  }
  return null
}

export function buildAppointmentPayload(form, requiredDeposit = 0) {
  const payload = {
    clientId: parseInt(form.clientId),
    employeeId: parseInt(form.employeeId),
    appointmentDate: form.appointmentDate,
    startTime: form.startTime,
    notes: form.notes.trim() || null,
    services: form.serviceIds.map((id) => ({ catalogId: id })),
  }
  if (requiredDeposit > 0) {
    payload.deposit = {
      amount: effectiveDeposit(form, requiredDeposit),
      paymentMethod: form.depositMethod || 'TRANSFER',
    }
  }
  return payload
}

// Mensaje que impide abrir el formulario si faltan datos base, o null si se puede
export function missingSetupMessage({ clients, employees, catalog }) {
  if (clients.length === 0) return 'Primero registra un cliente'
  if (employees.length === 0) return 'Primero registra un empleado con horario'
  if (catalog.length === 0) return 'Primero crea servicios en el catálogo'
  return null
}

// Cambiar fecha, hora o empleado de una cita ya agendada: se envían los mismos
// cliente, servicios y notas, para que solo cambie lo que se movió.
export function buildReschedulePayload(appointment, form) {
  return {
    clientId: appointment.clientId,
    employeeId: parseInt(form.employeeId),
    appointmentDate: form.appointmentDate,
    startTime: form.startTime,
    notes: appointment.notes || null,
    services: (appointment.services || []).map((s) => ({ catalogId: s.catalogId })),
  }
}

// ¿Cambió algo respecto a la cita? (para no enviar un cambio vacío)
export function rescheduleChanged(appointment, form) {
  return String(appointment.employeeId) !== String(form.employeeId)
    || appointment.appointmentDate !== form.appointmentDate
    || (appointment.startTime || '').slice(0, 5) !== form.startTime
}
