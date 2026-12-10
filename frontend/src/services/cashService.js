import api from './api'

export const cashService = {
  // Sin caja abierta el servidor responde 204 (antes 404). Se sigue rechazando la
  // promesa con status 404 para que cada pantalla lo maneje igual que siempre.
  getOpen: (companyId) =>
    api.get(`/api/v1/companies/${companyId}/cash-registers/open`).then((r) => {
      if (r.status === 204 || !r.data) {
        const error = new Error('La empresa no tiene una caja abierta.')
        error.response = { status: 404, data: { message: error.message } }
        throw error
      }
      return r
    }),
  
  getAll: (companyId) =>
    api.get(`/api/v1/companies/${companyId}/cash-registers`),
  
  getById: (companyId, id) =>
    api.get(`/api/v1/companies/${companyId}/cash-registers/${id}`),
  
  open: (companyId, data) =>
    api.post(`/api/v1/companies/${companyId}/cash-registers`, data),
  
  close: (companyId, id, data) =>
    api.put(`/api/v1/companies/${companyId}/cash-registers/${id}/close`, data),
}