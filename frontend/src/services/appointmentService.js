import api from './api'

export const appointmentService = {
  getAll: (companyId, date) =>
    api.get(`/api/v1/appointments/company/${companyId}`, {
      params: { appointmentDate: date },
    }),

  // Solo las citas entre dos fechas (yyyy-MM-dd, incluidas). Cada cita trae totalPaid y balance.
  getRange: (companyId, from, to) =>
    api.get(`/api/v1/appointments/company/${companyId}`, {
      params: { from, to },
    }),

  // Pantalla de Pagos: una página de citas. filter = payable (con saldo pendiente),
  // all, SCHEDULED, COMPLETED o CANCELLED. Respuesta: { content, totalElements, totalPages }.
  getPaymentsPage: (companyId, filter = 'payable', page = 0, size = 24) =>
    api.get(`/api/v1/appointments/company/${companyId}/paged`, {
      params: { filter, page, size },
    }),

  getById: (companyId, id) =>
    api.get(`/api/v1/appointments/company/${companyId}/${id}`),

  create: (companyId, data) =>
    api.post(`/api/v1/appointments/company/${companyId}`, data),

  update: (companyId, id, data) =>
    api.put(`/api/v1/appointments/company/${companyId}/${id}`, data),

  complete: (companyId, id) =>
    api.patch(`/api/v1/appointments/company/${companyId}/${id}/complete`),

  cancel: (companyId, id) =>
    api.patch(`/api/v1/appointments/company/${companyId}/${id}/cancel`),

  applyCoupon: (companyId, id, code) =>
    api.post(`/api/v1/appointments/company/${companyId}/${id}/coupon`, { code }),

  removeCoupon: (companyId, id) =>
    api.delete(`/api/v1/appointments/company/${companyId}/${id}/coupon`),
}
