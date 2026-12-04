import { useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { Alert } from '../components/Alert';
import { TextField } from '../components/Field';

export function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const state = (location.state ?? {}) as { from?: string; loggedOut?: boolean; registered?: string };
  const [email, setEmail] = useState(state.registered ?? '');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    if (!email.trim() || !password) {
      setError('Enter your email and password');
      return;
    }
    setSubmitting(true);
    try {
      const user = await login(email.trim(), password);
      navigate(state.from ?? (user.role === 'ADMIN' ? '/admin' : '/'), { replace: true });
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Unable to sign in. Please try again.');
      setSubmitting(false);
    }
  };

  return (
    <div className="auth-card">
      <h1>Sign in to BankLite</h1>
      {state.loggedOut && <Alert kind="info" testId="logged-out-message">You have been signed out.</Alert>}
      {state.registered && <Alert kind="success" testId="registered-message">Account created. Please sign in.</Alert>}
      {error && <Alert kind="error" testId="login-error">{error}</Alert>}
      <form onSubmit={onSubmit} noValidate aria-label="Sign in">
        <TextField id="email" label="Email" type="email" autoComplete="username" value={email}
                   onChange={(e) => setEmail(e.target.value)} required />
        <TextField id="password" label="Password" type="password" autoComplete="current-password" value={password}
                   onChange={(e) => setPassword(e.target.value)} required />
        <button type="submit" className="btn btn--primary btn--block" disabled={submitting} data-testid="login-submit">
          {submitting ? 'Signing in…' : 'Sign in'}
        </button>
      </form>
      <p className="auth-card__footer">New to BankLite? <Link to="/register">Open an account</Link></p>
      <details className="demo-hint">
        <summary>Demo logins</summary>
        <p>Customer: <code>aisha.khan@demo.banklite.ca</code> / <code>Demo123!</code><br />
          Admin: <code>admin@banklite.ca</code> / <code>Admin123!</code></p>
      </details>
    </div>
  );
}
