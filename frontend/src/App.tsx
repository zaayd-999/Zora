import ServersPage from './pages/ServersPage';
import OraclePage from './pages/OraclePage';
import ServerSettingsPage from './pages/ServerSettingsPage';
import { useEffect, useState } from 'react';
import LoginPage from './pages/LoginPage';
import {
     clearAuthSession,
     saveAuthSession,
     type AuthSession,
} from './graphql/authSession';
import { getMe, logout as revokeServerSession } from './graphql/auth';

function App() {
     const [path, setPath] = useState(window.location.hash);
     const [session, setSession] = useState<AuthSession | null>();
     const [failure, setFailure] = useState(false);
     useEffect(() => {
          let active = true;
          const signedOut = () => {
               clearAuthSession();
               setSession(null);
          };
          window.addEventListener('zora:expired', signedOut);
          getMe().then(user => {
               if (!active) return;
               if (!user) return signedOut();
               saveAuthSession({ user });
               setSession({ user });
          }).catch(error => {
               if (!active) return;
               if (error.message === 'UNAUTHENTICATED') signedOut();
               else setFailure(true);
          });
          return () => {
               active = false;
               window.removeEventListener('zora:expired', signedOut);
          };
     }, []);
     useEffect(() => {
          const updatePath = () => setPath(window.location.hash);
          window.addEventListener('hashchange', updatePath);
          return () => window.removeEventListener('hashchange', updatePath);
     }, []);
     if (failure) return <main role="alert">Could not verify your session. Check the backend connection. <button onClick={() => window.location.reload()}>Retry</button></main>;
     if (session === undefined) return <main role="status">Checking session...</main>;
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
          void revokeServerSession().then(() => {
               clearAuthSession();
               setSession(null);
          }).catch(error => {
               if (error.message !== "UNAUTHENTICATED") window.alert("Sign out failed. Check your connection and try again.");
          });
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
