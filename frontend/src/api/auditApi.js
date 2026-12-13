import axiosClient from './axiosClient';

export const auditApi = {
  getAllLogs: async ({ actionType = '', page = 0, size = 20 } = {}) => {
    const params = { page, size };
    if (actionType) {
      params.actionType = actionType;
    }
    const response = await axiosClient.get('/audit/logs', { params });
    return response.data;
  },

  getInstitutionLogs: async ({ institutionId, page = 0, size = 20 } = {}) => {
    const params = { page, size };
    if (institutionId) {
      params.institutionId = institutionId;
    }
    const response = await axiosClient.get('/audit/institution-logs', { params });
    return response.data;
  },

  verifyChain: async ({ fromSequence, toSequence } = {}) => {
    const params = {};
    if (fromSequence) params.fromSequence = fromSequence;
    if (toSequence) params.toSequence = toSequence;
    const response = await axiosClient.get('/audit/verify-chain', { params });
    return response.data;
  },
};
