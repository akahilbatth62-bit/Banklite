import { Link } from 'react-router-dom';

export function NotFoundPage() {
  return (
    <div className="auth-card">
      <h1>Page not found</h1>
      <p>The page you are looking for doesn’t exist.</p>
      <Link to="/" className="btn btn--primary">Go to my accounts</Link>
    </div>
  );
}
