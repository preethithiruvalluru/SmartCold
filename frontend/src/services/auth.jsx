import { createContext, useContext, useEffect, useState } from 'react';
import { api, getToken, setToken } from './api.js';

const AuthContext = createContext(null);
export const useAuth = () => useContext(AuthContext);

/** Remembers who is logged in and shares it with every page. */
export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [checking, setChecking] = useState(Boolean(getToken()));
  const [notice, setNotice] = useState('');

  // After a page refresh, ask the backend who the saved token belongs to
  useEffect(() => {
    if (!getToken()) return;
    api.get('/auth/me').then(setUser).catch((e) => setNotice(e.message)).finally(() => setChecking(false));
  }, []);

  // The backend refused the token: it expired, or an Admin disabled the account
  useEffect(() => {
    const onLoggedOut = () => {
      setUser(null);
      setNotice('Your login has ended. Please log in again.');
    };
    window.addEventListener('smartcold:logged-out', onLoggedOut);
    return () => window.removeEventListener('smartcold:logged-out', onLoggedOut);
  }, []);

  async function login(email, password) {
    const result = await api.post('/auth/login', { email, password });
    setToken(result.token);
    setNotice('');
    setUser(result.user);
  }

  function logout() {
    setToken(null);
    setNotice('');
    setUser(null);
  }

  const value = { user, checking, notice, login, logout, isAdmin: user?.role === 'ADMIN' };
  return <AuthContext value={value}>{children}</AuthContext>;
}
