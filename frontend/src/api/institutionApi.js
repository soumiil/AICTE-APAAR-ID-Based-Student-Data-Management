import axiosClient from './axiosClient';

export const institutionApi = {
  listInstitutions: async () => {
    const res = await axiosClient.get('/institutions');
    return res.data;
  },

  createInstitution: async (payload) => {
    const res = await axiosClient.post('/institutions', payload);
    return res.data;
  },

  listPrograms: async (institutionId) => {
    const res = await axiosClient.get(`/institutions/${institutionId}/programs`);
    return res.data;
  },

  createProgram: async (institutionId, payload) => {
    const res = await axiosClient.post(`/institutions/${institutionId}/programs`, payload);
    return res.data;
  },

  updateQuotas: async (institutionId, programId, quotas) => {
    const res = await axiosClient.put(`/institutions/${institutionId}/programs/${programId}/quotas`, quotas);
    return res.data;
  },

  pullFromAicte: async (academicYear = '2026-27') => {
    const res = await axiosClient.post('/integrations/aicte/pull', null, { params: { academicYear } });
    return res.data;
  },

  pushToAicte: async (institutionId, academicYear = '2026-27') => {
    const res = await axiosClient.post(`/integrations/aicte/push/${institutionId}`, null, {
      params: { academicYear },
    });
    return res.data;
  },

  lookupApaar: async (apaarId) => {
    const res = await axiosClient.get(`/integrations/apaar/lookup/${apaarId}`);
    return res.data;
  },
};
