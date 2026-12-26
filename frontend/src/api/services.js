import api from './client';

export const authApi = {
  register: (payload) => api.post('/auth/register', payload).then((r) => r.data),
  login: (payload) => api.post('/auth/login', payload).then((r) => r.data),
  logout: () => api.post('/auth/logout'),
  me: () => api.get('/users/me').then((r) => r.data),
  updateProfile: (payload) => api.patch('/users/me', payload).then((r) => r.data)
};

export const dashboardApi = {
  overview: () => api.get('/dashboard').then((r) => r.data),
  project: (projectId) => api.get(`/dashboard/projects/${projectId}`).then((r) => r.data)
};

export const projectsApi = {
  list: (params) => api.get('/projects', { params }).then((r) => r.data),
  get: (projectId) => api.get(`/projects/${projectId}`).then((r) => r.data),
  create: (payload) => api.post('/projects', payload).then((r) => r.data),
  update: (projectId, payload) => api.patch(`/projects/${projectId}`, payload).then((r) => r.data),
  archive: (projectId) => api.delete(`/projects/${projectId}`),
  members: (projectId) => api.get(`/projects/${projectId}/members`).then((r) => r.data),
  addMember: (projectId, payload) => api.post(`/projects/${projectId}/members`, payload).then((r) => r.data),
  updateMemberRole: (projectId, userId, role) =>
    api.patch(`/projects/${projectId}/members/${userId}`, { role }).then((r) => r.data),
  removeMember: (projectId, userId) => api.delete(`/projects/${projectId}/members/${userId}`),
  activities: (projectId, params) => api.get(`/projects/${projectId}/activities`, { params }).then((r) => r.data)
};

export const issuesApi = {
  list: (projectId, params) => api.get(`/projects/${projectId}/issues`, { params }).then((r) => r.data),
  get: (projectId, issueId) => api.get(`/projects/${projectId}/issues/${issueId}`).then((r) => r.data),
  create: (projectId, payload) => api.post(`/projects/${projectId}/issues`, payload).then((r) => r.data),
  update: (projectId, issueId, payload) =>
    api.patch(`/projects/${projectId}/issues/${issueId}`, payload).then((r) => r.data),
  assign: (projectId, issueId, payload) =>
    api.patch(`/projects/${projectId}/issues/${issueId}/assignee`, payload).then((r) => r.data),
  updateStatus: (projectId, issueId, payload) =>
    api.patch(`/projects/${projectId}/issues/${issueId}/status`, payload).then((r) => r.data),
  updatePriority: (projectId, issueId, payload) =>
    api.patch(`/projects/${projectId}/issues/${issueId}/priority`, payload).then((r) => r.data),
  remove: (projectId, issueId) => api.delete(`/projects/${projectId}/issues/${issueId}`),
  comments: (projectId, issueId) =>
    api.get(`/projects/${projectId}/issues/${issueId}/comments`).then((r) => r.data),
  addComment: (projectId, issueId, content) =>
    api.post(`/projects/${projectId}/issues/${issueId}/comments`, { content }).then((r) => r.data),
  updateComment: (projectId, issueId, commentId, content) =>
    api.patch(`/projects/${projectId}/issues/${issueId}/comments/${commentId}`, { content }).then((r) => r.data),
  deleteComment: (projectId, issueId, commentId) =>
    api.delete(`/projects/${projectId}/issues/${issueId}/comments/${commentId}`),
  activities: (projectId, issueId, params) =>
    api.get(`/projects/${projectId}/issues/${issueId}/activities`, { params }).then((r) => r.data)
};
