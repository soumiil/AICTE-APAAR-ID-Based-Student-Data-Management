import axiosClient from './axiosClient';

export const analyticsApi = {
  getInstitutionDashboard: async (institutionId, academicYear = '2026-27') => {
    const res = await axiosClient.get(`/analytics/institution/${institutionId}`, {
      params: { academicYear },
    });
    return res.data;
  },

  getBureauDashboard: async (academicYear = '2026-27') => {
    const res = await axiosClient.get('/analytics/bureau', {
      params: { academicYear },
    });
    return res.data;
  },

  runAnomalyScan: async (academicYear = '2026-27') => {
    const res = await axiosClient.post('/analytics/anomaly-scan', null, {
      params: { academicYear },
    });
    return res.data;
  },

  resolveAlert: async (alertId) => {
    const res = await axiosClient.post(`/analytics/anomalies/${alertId}/resolve`);
    return res.data;
  },

  exportReport: async (reportType, format = 'PDF', academicYear = '2026-27') => {
    const res = await axiosClient.get('/reports/export', {
      params: { reportType, format, academicYear },
      responseType: 'blob',
    });
    return res.data;
  },
};
