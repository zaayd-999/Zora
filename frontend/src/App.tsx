import ServersPage from './pages/ServersPage';
import OraclePage from './pages/OraclePage';
import { useEffect, useState } from 'react';
import LoginPage from './pages/LoginPage';
import {
     clearAuthSession,
     getAuthSession,
     saveAuthSession,
     type AuthSession,
} from './graphql/authSession';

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
          clearAuthSession();
          setSession(null);
     };
     if (path === '#/oracle' || path.startsWith('#/oracle/')) {
          const view = path === '#/oracle' ? 'overview' : path.slice('#/oracle/'.length);
          return <OraclePage view={view} onLogout={logout} />;
     }
     return <ServersPage onLogout={logout} />;
}

export default App;
