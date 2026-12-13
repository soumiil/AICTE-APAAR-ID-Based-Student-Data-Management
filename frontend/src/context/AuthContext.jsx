import { createContext, useContext, useEffect, useState } from 'react';
import { authApi } from '../api/authApi';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(() => {
    const raw = localStorage.getItem('apaar_user');
    try {
      return raw ? JSON.parse(raw) : null;
    } catch {
      return null;
    }
  });
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    const token = localStorage.getItem('apaar_access_token');
    if (!token) {
      setLoading(false);
      return;
    }
    authApi
      .getProfile()
      .then((res) => {
        if (res?.data) {
          setUser(res.data);
          localStorage.setItem('apaar_user', JSON.stringify(res.data));
        }
      })
      .catch(() => {
        clearSession();
      })
      .finally(() => setLoading(false));
  }, []);

  const saveSession = (loginData) => {
    localStorage.setItem('apaar_access_token', loginData.accessToken);
    localStorage.setItem('apaar_refresh_token', loginData.refreshToken);
    localStorage.setItem('apaar_user', JSON.stringify(loginData.user));
    setUser(loginData.user);
  };

  const clearSession = () => {
    localStorage.removeItem('apaar_access_token');
    localStorage.removeItem('apaar_refresh_token');
    localStorage.removeItem('apaar_user');
    setUser(null);
  };

  const login = async (email, password) => {
    const res = await authApi.login(email, password);
    const data = res.data;
    if (!data.mfaRequired && data.accessToken) {
      saveSession(data);
    }
    return data;
  };

  const verifyMfa = async (challengeToken, otpCode) => {
    const res = await authApi.verifyMfa(challengeToken, otpCode);
    const data = res.data;
    if (data.accessToken) {
      saveSession(data);
    }
    return data;
  };

  const register = async (payload) => {
    const res = await authApi.register(payload);
    return res.data;
  };

  const logout = async () => {
    const refreshToken = localStorage.getItem('apaar_refresh_token');
    try {
      await authApi.logout(refreshToken);
    } catch {
      // Ignore network errors during logout cleanup
    } finally {
      clearSession();
    }
  };

  return (
    <AuthContext.Provider
      value={{
        user,
        loading,
        isAuthenticated: Boolean(user),
        login,
        verifyMfa,
        register,
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}
