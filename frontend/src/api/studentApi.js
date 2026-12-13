import axiosClient from './axiosClient';

export const studentApi = {
  submitSelfService: async (payload) => {
    const res = await axiosClient.post('/students/self-service', payload);
    return res.data;
  },

  mySubmissions: async () => {
    const res = await axiosClient.get('/students/my-submissions');
    return res.data;
  },

  ingestManual: async (payload) => {
    const res = await axiosClient.post('/students/manual', payload);
    return res.data;
  },

  listStudents: async (institutionId, status = '') => {
    const params = { institutionId };
    if (status) params.status = status;
    const res = await axiosClient.get('/students', { params });
    return res.data;
  },

  approveStudent: async (studentId) => {
    const res = await axiosClient.post(`/students/${studentId}/approve`);
    return res.data;
  },

  rejectStudent: async (studentId, reason = '') => {
    const res = await axiosClient.post(`/students/${studentId}/reject`, null, { params: { reason } });
    return res.data;
  },

  updateLifecycle: async (studentId, targetStatus) => {
    const res = await axiosClient.post(`/students/${studentId}/lifecycle`, null, {
      params: { targetStatus },
    });
    return res.data;
  },

  bulkUpload: async (institutionId, file) => {
    const formData = new FormData();
    formData.append('file', file);
    const res = await axiosClient.post('/students/bulk-upload', formData, {
      params: { institutionId },
      headers: { 'Content-Type': 'multipart/form-data' },
    });
    return res.data;
  },

  listBatches: async (institutionId) => {
    const res = await axiosClient.get('/students/batches', { params: { institutionId } });
    return res.data;
  },

  getBatchErrors: async (batchId) => {
    const res = await axiosClient.get(`/students/batches/${batchId}/errors`);
    return res.data;
  },

  downloadBatchErrors: async (batchId, format = 'csv') => {
    const res = await axiosClient.get(`/students/batches/${batchId}/errors/export`, {
      params: { format },
      responseType: 'blob',
    });
    return res.data;
  },

  downloadTemplate: async (format = 'csv') => {
    const res = await axiosClient.get('/students/template', {
      params: { format },
      responseType: 'blob',
    });
    return res.data;
  },

  sendErpBatch: async (payload, idempotencyKey) => {
    const res = await axiosClient.post('/integrations/erp/students/batch', payload, {
      headers: idempotencyKey ? { 'X-Idempotency-Key': idempotencyKey } : {},
    });
    return res.data;
  },
};
