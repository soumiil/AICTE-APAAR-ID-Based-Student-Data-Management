import axiosClient from './axiosClient';

export const authApi = {
  login: async (email, password) => {
    const response = await axiosClient.post('/auth/login', { email, password });
    return response.data;
  },

  verifyMfa: async (challengeToken, otpCode) => {
    const response = await axiosClient.post('/auth/mfa/verify', { challengeToken, otpCode });
    return response.data;
  },

  register: async (payload) => {
    const response = await axiosClient.post('/auth/register', payload);
    return response.data;
  },

  getProfile: async () => {
    const response = await axiosClient.get('/auth/me');
    return response.data;
  },

  logout: async (refreshToken) => {
    const response = await axiosClient.post('/auth/logout', { refreshToken });
    return response.data;
  },
};
