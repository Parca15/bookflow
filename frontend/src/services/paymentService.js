import api from './api'

export const paymentService = {
  create: (companyId, appointmentId, data) =>
    api.post(`/api/v1/companies/${companyId}/payments/appointment/${appointmentId}`, data),

  getById: (companyId, paymentId) =>
    api.get(`/api/v1/companies/${companyId}/payments/${paymentId}`),

  getByAppointment: (companyId, appointmentId) =>
    api.get(`/api/v1/companies/${companyId}/payments/appointment/${appointmentId}`),

  getTotalPaid: (companyId, appointmentId) =>
    api.get(`/api/v1/companies/${companyId}/payments/appointment/${appointmentId}/total`),

  // Anular un pago (solo administradores): no se borra, deja de contar en caja y reportes.
  voidPayment: (companyId, paymentId, reason) =>
    api.post(`/api/v1/companies/${companyId}/payments/${paymentId}/void`, { reason }),

  getBalance: (companyId, appointmentId) =>
    api.get(`/api/v1/companies/${companyId}/payments/appointment/${appointmentId}/balance`),
}