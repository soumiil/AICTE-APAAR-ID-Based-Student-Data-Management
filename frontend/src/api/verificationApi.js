import axiosClient from './axiosClient';

export const verificationApi = {
  issueCredential: async (studentRecordId) => {
    const res = await axiosClient.post(`/credentials/issue/${studentRecordId}`);
    return res.data;
  },

  fetchQrBlob: async (studentRecordId) => {
    const res = await axiosClient.get(`/credentials/${studentRecordId}/qr`, {
      responseType: 'blob',
    });
    return res.data;
  },

  downloadCertificatePdf: async (studentRecordId) => {
    const res = await axiosClient.get(`/credentials/${studentRecordId}/certificate.pdf`, {
      responseType: 'blob',
    });
    return res.data;
  },

  grantConsent: async (payload) => {
    const res = await axiosClient.post('/credentials/consents', payload);
    return res.data;
  },

  revokeConsent: async (consentId) => {
    const res = await axiosClient.post(`/credentials/consents/${consentId}/revoke`);
    return res.data;
  },

  listMyConsents: async () => {
    const res = await axiosClient.get('/credentials/consents/my');
    return res.data;
  },

  verifyLookup: async (lookupKey, consentToken = '') => {
    const encoded = encodeURIComponent(lookupKey.trim());
    const params = consentToken ? { consentToken: consentToken.trim() } : {};
    const res = await axiosClient.get(`/verify/${encoded}`, { params });
    return res.data;
  },
};
