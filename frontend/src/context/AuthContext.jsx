import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
} from "react";
import {
  clearAuthSession,
  getStoredRole,
  getStoredUser,
  isAuthenticated,
  logout as logoutService,
} from "../services/authService";

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(() => getStoredUser());
  const [role, setRole] = useState(() => getStoredRole());
  const [authenticated, setAuthenticated] = useState(() => isAuthenticated());

  const refreshAuth = useCallback(() => {
    setUser(getStoredUser());
    setRole(getStoredRole());
    setAuthenticated(isAuthenticated());
  }, []);

  useEffect(() => {
    window.addEventListener("storage", refreshAuth);
    window.addEventListener("eams:auth-changed", refreshAuth);
    window.addEventListener("eams:unauthorized", refreshAuth);
    return () => {
      window.removeEventListener("storage", refreshAuth);
      window.removeEventListener("eams:auth-changed", refreshAuth);
      window.removeEventListener("eams:unauthorized", refreshAuth);
    };
  }, [refreshAuth]);

  const logout = useCallback(async () => {
    try {
      await logoutService();
    } catch (error) {
      // The local session is cleared by logoutService even if the API fails.
      throw error;
    } finally {
      setUser(null);
      setRole(null);
      setAuthenticated(false);
    }
  }, []);

  const value = useMemo(
    () => ({ user, role, authenticated, refreshAuth, logout }),
    [user, role, authenticated, refreshAuth, logout]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error("useAuth must be used inside AuthProvider.");
  }
  return context;
}
