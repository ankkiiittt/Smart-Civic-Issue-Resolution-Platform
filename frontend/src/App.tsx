import { useState, useEffect } from 'react';
import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom';
import { api } from './services/api';
import type { User } from './services/api';
import { connectWebSocket } from './services/websocket';
import type { WsMessage } from './services/websocket';
import {
  initKeycloak,
  loginWithKeycloak,
  logoutWithKeycloak,
  keycloak,
  getTokenRole,
  getTokenSubject,
} from './auth/keycloak';
import { Navbar } from './components/Navbar';
import { ToastList } from './components/Toast';
import type { ToastItem } from './components/Toast';
import { Dashboard } from './pages/Dashboard';
import { OfficerPortal } from './pages/OfficerPortal';
import { Analytics } from './pages/Analytics';

function LoginRedirect() {
  useEffect(() => {
    loginWithKeycloak();
  }, []);
  return (
    <div style={{ display: 'flex', justifyContent: 'center', alignItems: 'center', minHeight: '60vh', color: 'var(--text-secondary)' }}>
      Redirecting to Keycloak Sign In...
    </div>
  );
}

function App() {
  const [user, setUser] = useState<User | null>(null);
  const [loading, setLoading] = useState(true);
  const [notifications, setNotifications] = useState<string[]>([]);
  const [toasts, setToasts] = useState<ToastItem[]>([]);

  // 1. Initialize Keycloak OIDC (Authorization Code + PKCE) and sync user profile
  useEffect(() => {
    let active = true;

    initKeycloak()
      .then(async (authenticated) => {
        if (!active) return;
        if (authenticated) {
          try {
            const userData = await api.getMe();
            if (active) setUser(userData);
          } catch (err) {
            console.warn('Backend /auth/me sync fallback to token claims:', err);
            const parsed = keycloak.tokenParsed;
            if (active && parsed) {
              setUser({
                id: 0,
                sub: getTokenSubject(),
                username: (parsed.preferred_username as string) || parsed.sub || 'user',
                email: (parsed.email as string) || '',
                firstName: (parsed.given_name as string) || (parsed.preferred_username as string) || 'Civic',
                lastName: (parsed.family_name as string) || 'User',
                role: getTokenRole(),
              });
            }
          }
        }
      })
      .catch((err) => {
        console.error('Keycloak initialization error:', err);
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    return () => {
      active = false;
    };
  }, []);

  // 2. Establish authenticated STOMP WebSocket listener when logged in
  useEffect(() => {
    if (!user) return;

    const onUpdate = (msg: WsMessage) => {
      const displayMsg = `[Ticket #${msg.issueId}]: ${msg.message}`;
      setNotifications((prev) => [displayMsg, ...prev]);

      const newToast: ToastItem = {
        id: Math.random().toString(36).substring(2, 11),
        message: msg.message,
        type: 'UPDATE',
      };
      setToasts((prev) => [newToast, ...prev]);
    };

    const onEscalation = (msg: WsMessage) => {
      const displayMsg = `[BREACH]: Issue #${msg.issueId} escalated to Critical SLA status!`;
      setNotifications((prev) => [displayMsg, ...prev]);

      const newToast: ToastItem = {
        id: Math.random().toString(36).substring(2, 11),
        message: `Issue #${msg.issueId} has breached SLA deadline!`,
        type: 'ESCALATION',
      };
      setToasts((prev) => [newToast, ...prev]);
    };

    const disconnect = connectWebSocket(onUpdate, onEscalation);

    return () => {
      disconnect();
    };
  }, [user]);

  const handleLogout = () => {
    setUser(null);
    setNotifications([]);
    logoutWithKeycloak();
  };

  const removeToast = (id: string) => {
    setToasts((prev) => prev.filter((t) => t.id !== id));
  };

  if (loading) {
    return (
      <div style={{ display: 'flex', justifyContent: 'center', alignItems: 'center', minHeight: '100vh', background: 'var(--bg-primary)', color: 'var(--text-secondary)' }}>
        Initializing authentication...
      </div>
    );
  }

  return (
    <BrowserRouter>
      <div className="main-layout">
        <Navbar
          user={user}
          onLogin={() => loginWithKeycloak()}
          onLogout={handleLogout}
          notifications={notifications}
          clearNotifications={() => setNotifications([])}
        />

        <main className="content-body">
          <Routes>
            <Route path="/" element={<Dashboard user={user} />} />

            <Route
              path="/auth"
              element={user ? <Navigate to="/" replace /> : <LoginRedirect />}
            />

            <Route
              path="/portal"
              element={
                user ? (
                  user.role === 'OFFICER' || user.role === 'ADMIN' ? (
                    <OfficerPortal user={user} />
                  ) : (
                    <Navigate to="/" replace />
                  )
                ) : (
                  <LoginRedirect />
                )
              }
            />

            <Route
              path="/analytics"
              element={
                user ? (
                  user.role === 'OFFICER' || user.role === 'ADMIN' ? (
                    <Analytics user={user} />
                  ) : (
                    <Navigate to="/" replace />
                  )
                ) : (
                  <LoginRedirect />
                )
              }
            />

            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </main>

        <ToastList toasts={toasts} onRemove={removeToast} />
      </div>
    </BrowserRouter>
  );
}

export default App;
