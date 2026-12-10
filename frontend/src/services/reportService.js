import api from './api'

export const reportService = {
  getDaily: (companyId, date) =>
    api.get(`/api/v1/companies/${companyId}/reports/daily?date=${date}`),

  getMonthly: (companyId, year, month) =>
    api.get(`/api/v1/companies/${companyId}/reports/monthly?year=${year}&month=${month}`),

  // Calificaciones que dejan los clientes por WhatsApp (de la empresa del usuario)
  getRatings: (days = 30) => api.get(`/api/v1/ratings/summary?days=${days}`),

  getDashboard: (companyId) =>
    api.get(`/api/v1/companies/${companyId}/reports/dashboard`),
}
