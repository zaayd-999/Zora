import ServersPage from './pages/ServersPage';
import OraclePage from './pages/OraclePage';
import ServerSettingsPage from './pages/ServerSettingsPage';
import { useEffect, useState } from 'react';
import LoginPage from './pages/LoginPage';
import {
     clearAuthSession,
     getAuthSession,
     saveAuthSession,
     type AuthSession,
} from './graphql/authSession';
import { logout as revokeServerSession } from './graphql/auth';

function App() {
     const [path, setPath] = useState(window.location.hash);
     const [session, setSession] = useState<AuthSession | null>(() => getAuthSession());
     useEffect(() => {
          const updatePath = () => setPath(window.location.hash);
          window.addEventListener('hashchange', updatePath);
          return () => window.removeEventListener('hashchange', updatePath);
     }, []);
     if (!session) {
          return (
               <LoginPage
                    onLogin={(authenticatedSession) => {
                         saveAuthSession(authenticatedSession);
                         setSession(authenticatedSession);
                    }}
               />
          );
     }
     const logout = () => {
          const refreshToken = session.refreshToken;
          if (refreshToken) {
               void revokeServerSession(refreshToken).catch(() => undefined);
          }
          clearAuthSession();
          setSession(null);
     };
     if (path === '#/oracle' || path.startsWith('#/oracle/')) {
          const view = path === '#/oracle' ? 'overview' : path.slice('#/oracle/'.length);
          return <OraclePage view={view} onLogout={logout} />;
     }
     if (path === '#/settings') {
          return <ServerSettingsPage onLogout={logout} />;
     }
     return <ServersPage onLogout={logout} />;
}

export default App;
