import { useCallback, useEffect, useState } from 'react';
import { api, ApiError } from '../api/client';
import type { AuditLog, Customer, Page } from '../api/types';
import { Alert } from '../components/Alert';
import { Spinner } from '../components/Spinner';
import { formatDateTime, formatMoney } from '../utils/format';

const ACTIONS = ['', 'LOGIN_SUCCESS', 'LOGIN_FAILED', 'ACCOUNT_LOCKED', 'TRANSFER', 'ACCOUNT_FROZEN', 'ACCOUNT_UNFROZEN',
  'BILL_PAYMENT_SCHEDULED', 'PAYEE_ADDED', 'REGISTER', 'USER_UNLOCKED'];

export function AdminPage() {
  const [customers, setCustomers] = useState<Customer[] | null>(null);
  const [audit, setAudit] = useState<Page<AuditLog> | null>(null);
  const [auditPage, setAuditPage] = useState(0);
  const [action, setAction] = useState('');
  const [message, setMessage] = useState<{ kind: 'success' | 'error'; text: string } | null>(null);

  const loadCustomers = useCallback(() => {
    api.customers().then(setCustomers).catch((e: Error) => setMessage({ kind: 'error', text: e.message }));
  }, []);
  const loadAudit = useCallback(() => {
    api.auditLogs(action, auditPage).then(setAudit).catch(() => {});
  }, [action, auditPage]);

  useEffect(loadCustomers, [loadCustomers]);
  useEffect(loadAudit, [loadAudit]);

  const run = async (fn: () => Promise<unknown>, success: string) => {
    try {
      await fn();
      setMessage({ kind: 'success', text: success });
      loadCustomers();
      loadAudit();
    } catch (err) {
      setMessage({ kind: 'error', text: err instanceof ApiError ? err.message : 'Action failed' });
    }
  };

  if (!customers) return <Spinner label="Loading customers" />;
  return (
    <>
      <h1>Administration</h1>
      {message && <Alert kind={message.kind} testId={`admin-${message.kind}`}>{message.text}</Alert>}
      <section aria-labelledby="customers-heading">
        <h2 id="customers-heading">Customers ({customers.length})</h2>
        <div className="table-wrap">
          <table className="table" data-testid="customers-table">
            <thead><tr><th scope="col">Customer</th><th scope="col">Account</th><th scope="col" className="num">Balance</th><th scope="col">Status</th><th scope="col">Action</th></tr></thead>
            <tbody>
              {customers.flatMap((c) => c.accounts.map((a, i) => (
                <tr key={a.id} data-testid={`account-row-${a.accountNumber}`} data-customer={c.email}>
                  {i === 0 && (
                    <th scope="row" rowSpan={c.accounts.length}>
                      {c.firstName} {c.lastName}<div className="muted small">{c.email}</div>
                      {c.locked && (
                        <button type="button" className="btn btn--small" onClick={() => run(() => api.unlockUser(c.id), `${c.email} unlocked.`)}>
                          Unlock sign-in
                        </button>
                      )}
                    </th>
                  )}
                  <td>{a.displayName}<div className="muted small">{a.accountNumber}</div></td>
                  <td className="num">{formatMoney(a.balance)}</td>
                  <td><span className={`badge ${a.status === 'FROZEN' ? 'badge--danger' : 'badge--ok'}`} data-testid="account-status">{a.status}</span></td>
                  <td>
                    {a.status === 'ACTIVE'
                      ? <button type="button" className="btn btn--small btn--danger" data-testid="freeze-button"
                                aria-label={`Freeze ${a.displayName} ${a.accountNumber} of ${c.firstName} ${c.lastName}`}
                                onClick={() => run(() => api.freeze(a.id, 'Frozen by administrator'), `Account ${a.accountNumber} frozen.`)}>Freeze</button>
                      : <button type="button" className="btn btn--small" data-testid="unfreeze-button"
                                aria-label={`Unfreeze ${a.displayName} ${a.accountNumber} of ${c.firstName} ${c.lastName}`}
                                onClick={() => run(() => api.unfreeze(a.id), `Account ${a.accountNumber} unfrozen.`)}>Unfreeze</button>}
                  </td>
                </tr>
              )))}
            </tbody>
          </table>
        </div>
      </section>

      <section aria-labelledby="audit-heading">
        <h2 id="audit-heading">Audit log</h2>
        <div className="field field--inline">
          <label htmlFor="audit-action">Action</label>
          <select id="audit-action" value={action} onChange={(e) => { setAction(e.target.value); setAuditPage(0); }}>
            {ACTIONS.map((a) => <option key={a} value={a}>{a || 'All actions'}</option>)}
          </select>
        </div>
        {!audit ? <Spinner label="Loading audit log" /> : (
          <>
            <div className="table-wrap">
              <table className="table" data-testid="audit-table">
                <thead><tr><th scope="col">When</th><th scope="col">Who</th><th scope="col">Action</th><th scope="col">Details</th></tr></thead>
                <tbody>
                  {audit.content.map((l) => (
                    <tr key={l.id} data-testid="audit-row">
                      <td>{formatDateTime(l.createdAt)}</td><td>{l.actorEmail}</td>
                      <td><code>{l.action}</code></td><td>{l.details}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <nav className="pagination" aria-label="Audit log pagination">
              <button type="button" className="btn" disabled={auditPage === 0} onClick={() => setAuditPage((p) => p - 1)}>Previous</button>
              <span>Page {audit.page + 1} of {Math.max(audit.totalPages, 1)}</span>
              <button type="button" className="btn" disabled={audit.page + 1 >= audit.totalPages} onClick={() => setAuditPage((p) => p + 1)}>Next</button>
            </nav>
          </>
        )}
      </section>
    </>
  );
}
