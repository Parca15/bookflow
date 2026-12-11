import api from './api'

export const authService = {
  login: (email, password) =>
    api.post('/api/v1/auth/login', { email, password }),
  
  // Despierta la base de datos (Neon se suspende cuando no se usa) mientras la
  // persona escribe su correo y contraseña. No importa la respuesta.
  warmUp: () =>
    api.get('/actuator/health', { timeout: 15000 }),

  logout: () =>
    api.post('/api/v1/auth/logout'),

  me: () =>
    api.get('/api/v1/auth/me'),

  register: (data) =>
    api.post('/api/v1/auth/register', data),

  getUsersByCompany: (companyId) =>
    api.get(`/api/v1/auth/companies/${companyId}/users`),

  createUser: (data) =>
    api.post('/api/v1/auth/register', data),

  deactivate: (id) =>
    api.patch(`/api/v1/auth/users/${id}/deactivate`),

  activate: (id) =>
    api.patch(`/api/v1/auth/users/${id}/activate`),

  delete: (id) =>
    api.delete(`/api/v1/auth/users/${id}`),

  // Vincula un usuario con rol Empleado a su ficha de empleado
  linkEmployee: (id, employeeId) =>
    api.patch(`/api/v1/auth/users/${id}/employee`, { employeeId }),
}