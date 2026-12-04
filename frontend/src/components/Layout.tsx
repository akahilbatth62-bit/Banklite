import { NavLink, Outlet } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';

export function Layout() {
  const { user, logout } = useAuth();
  // The route guard redirects to /login once the user is cleared; the login page reads
  // `justSignedOut` from the auth context to show the confirmation.
  const handleLogout = () => logout();

  return (
    <>
      <a href="#main" className="skip-link">Skip to main content</a>
      <header className="topbar">
        <div className="topbar__inner">
          <NavLink to={user?.role === 'ADMIN' ? '/admin' : '/'} className="brand" aria-label="BankLite home">
            <span className="brand__mark" aria-hidden="true">B</span> BankLite
          </NavLink>
          {user && (
            <nav aria-label="Main">
              <ul className="nav">
                {user.role === 'CUSTOMER' && (
                  <>
                    <li><NavLink to="/" end>Accounts</NavLink></li>
                    <li><NavLink to="/move-money">Move money</NavLink></li>
                    <li><NavLink to="/bills">Pay bills</NavLink></li>
                  </>
                )}
                {user.role === 'ADMIN' && <li><NavLink to="/admin">Admin</NavLink></li>}
              </ul>
            </nav>
          )}
          {user && (
            <div className="topbar__user">
              <span data-testid="current-user">{user.firstName} {user.lastName}</span>
              <button type="button" className="btn btn--ghost" onClick={handleLogout} data-testid="logout-button">
                Sign out
              </button>
            </div>
          )}
        </div>
      </header>
      <div className="demo-banner" role="note">Demo bank — simulated money only. No real payments are made.</div>
      <main id="main" className="container" tabIndex={-1}>
        <Outlet />
      </main>
      <footer className="footer">BankLite portfolio project · <a href="/swagger-ui.html">API docs</a></footer>
    </>
  );
}
