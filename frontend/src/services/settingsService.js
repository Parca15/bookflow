import api from './api'

// Configuración del negocio del usuario que inició sesión (sin companyId en la URL:
// el backend siempre usa la empresa del usuario).
export const settingsService = {
  getBusiness: () => api.get('/api/v1/settings/business'),
  updateBusiness: (data) => api.put('/api/v1/settings/business', data),

  getWhatsapp: () => api.get('/api/v1/settings/whatsapp'),
  updateWhatsapp: (data) => api.put('/api/v1/settings/whatsapp', data),
  connectWhatsapp: () => api.post('/api/v1/settings/whatsapp/connect'),
  whatsappStatus: () => api.get('/api/v1/settings/whatsapp/status'),
  disconnectWhatsapp: () => api.post('/api/v1/settings/whatsapp/disconnect'),
  sendTest: (phone) => api.post('/api/v1/settings/whatsapp/test', { phone }),
  // Chats de WhatsApp atendidos por una persona (el bot está en pausa)
  getHandoffs: () => api.get('/api/v1/whatsapp/handoffs'),
  releaseHandoff: (id) => api.post(`/api/v1/whatsapp/handoffs/${id}/release`),

  einvoiceStatus: () => api.get('/api/v1/settings/einvoice/status'),
  getEInvoice: () => api.get('/api/v1/settings/einvoice'),
  updateEInvoice: (data) => api.put('/api/v1/settings/einvoice', data),
}
