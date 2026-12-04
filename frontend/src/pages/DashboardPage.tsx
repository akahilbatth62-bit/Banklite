import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import type { Account } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { Alert } from '../components/Alert';
import { Spinner } from '../components/Spinner';
import { formatMoney } from '../utils/format';

export function DashboardPage() {
  const { user } = useAuth();
  const [accounts, setAccounts] = useState<Account[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    api.accounts().then(setAccounts).catch((e: Error) => setError(e.message));
  }, []);

  if (error) return <Alert kind="error">{error}</Alert>;
  if (!accounts) return <Spinner label="Loading accounts" />;

  const total = accounts.reduce((sum, a) => sum + a.balance, 0);
  return (
    <>
      <h1>Welcome back, {user?.firstName}</h1>
      <p className="lead">Total balance <strong data-testid="total-balance">{formatMoney(total)}</strong></p>
      <section aria-labelledby="accounts-heading">
        <h2 id="accounts-heading">Your accounts</h2>
        <ul className="account-grid">
          {accounts.map((a) => (
            <li key={a.id} className="account-card" data-testid={`account-card-${a.type.toLowerCase()}`}>
              <Link to={`/accounts/${a.id}`} className="account-card__link" aria-label={`${a.displayName}, balance ${formatMoney(a.balance)}`}>
                <span className="account-card__type">{a.displayName}</span>
                <span className="account-card__number">{a.accountNumber}</span>
                <span className="account-card__balance" data-testid={`balance-${a.type.toLowerCase()}`}>{formatMoney(a.balance)}</span>
                {a.status === 'FROZEN' && <span className="badge badge--danger">Frozen</span>}
              </Link>
            </li>
          ))}
        </ul>
      </section>
      <section aria-labelledby="quick-heading" className="quick-actions">
        <h2 id="quick-heading">Quick actions</h2>
        <Link className="btn btn--primary" to="/move-money?tab=transfer">Transfer money</Link>
        <Link className="btn" to="/move-money?tab=deposit">Deposit</Link>
        <Link className="btn" to="/bills">Pay a bill</Link>
      </section>
    </>
  );
}
