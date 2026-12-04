import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api, ApiError } from '../api/client';
import type { Account, Page, Transaction, TransactionFilters, TransactionType } from '../api/types';
import { Alert } from '../components/Alert';
import { SelectField, TextField } from '../components/Field';
import { Spinner } from '../components/Spinner';
import { formatDateTime, formatMoney, isDebit, typeLabel } from '../utils/format';

const PAGE_SIZE = 10;
const EMPTY: TransactionFilters = { from: '', to: '', type: '', minAmount: '', maxAmount: '' };

export function AccountDetailsPage() {
  const id = Number(useParams().id);
  const [account, setAccount] = useState<Account | null>(null);
  const [page, setPage] = useState<Page<Transaction> | null>(null);
  const [pageNumber, setPageNumber] = useState(0);
  const [draft, setDraft] = useState<TransactionFilters>(EMPTY);
  const [filters, setFilters] = useState<TransactionFilters>(EMPTY);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    api.account(id).then(setAccount).catch((e: Error) => setError(e.message));
  }, [id]);

  const load = useCallback(() => {
    setLoading(true);
    api.transactions(id, filters, pageNumber, PAGE_SIZE)
      .then((p) => { setPage(p); setError(null); })
      .catch((e: Error) => setError(e.message))
      .finally(() => setLoading(false));
  }, [id, filters, pageNumber]);

  useEffect(load, [load]);

  const applyFilters = (e: FormEvent) => {
    e.preventDefault();
    setPageNumber(0);
    setFilters(draft);
  };

  const clearFilters = () => {
    setDraft(EMPTY);
    setFilters(EMPTY);
    setPageNumber(0);
  };

  const exportCsv = async () => {
    try {
      const csv = await api.exportCsv(id, filters);
      const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8' }));
      const link = document.createElement('a');
      link.href = url;
      link.download = `banklite-${account?.accountNumber ?? id}.csv`;
      link.click();
      URL.revokeObjectURL(url);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Export failed');
    }
  };

  if (error && !account) return <Alert kind="error">{error}</Alert>;
  if (!account) return <Spinner label="Loading account" />;

  return (
    <>
      <p><Link to="/">← All accounts</Link></p>
      <header className="account-header">
        <div>
          <h1>{account.displayName}</h1>
          <p className="muted">Account {account.accountNumber} · {account.type === 'CHEQUING' ? 'Chequing' : 'Savings'}
            {account.status === 'FROZEN' && <span className="badge badge--danger" data-testid="frozen-badge">Frozen</span>}</p>
        </div>
        <div className="account-header__balance">
          <span className="muted">Available balance</span>
          <strong data-testid="account-balance">{formatMoney(account.balance)}</strong>
        </div>
      </header>

      <section aria-labelledby="history-heading">
        <h2 id="history-heading">Transaction history</h2>
        <form className="filters" onSubmit={applyFilters} aria-label="Filter transactions">
          <TextField id="filter-from" label="From" type="date" value={draft.from} onChange={(e) => setDraft({ ...draft, from: e.target.value })} />
          <TextField id="filter-to" label="To" type="date" value={draft.to} onChange={(e) => setDraft({ ...draft, to: e.target.value })} />
          <SelectField id="filter-type" label="Type" value={draft.type} onChange={(e) => setDraft({ ...draft, type: e.target.value as TransactionType | '' })}>
            <option value="">All types</option>
            {Object.entries(typeLabel).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </SelectField>
          <TextField id="filter-min" label="Min amount" inputMode="decimal" value={draft.minAmount} onChange={(e) => setDraft({ ...draft, minAmount: e.target.value })} />
          <TextField id="filter-max" label="Max amount" inputMode="decimal" value={draft.maxAmount} onChange={(e) => setDraft({ ...draft, maxAmount: e.target.value })} />
          <div className="filters__actions">
            <button type="submit" className="btn btn--primary" data-testid="apply-filters">Apply</button>
            <button type="button" className="btn" onClick={clearFilters}>Clear</button>
            <button type="button" className="btn" onClick={exportCsv} data-testid="export-csv">Export CSV</button>
          </div>
        </form>

        {error && <Alert kind="error" testId="history-error">{error}</Alert>}
        {loading && <Spinner label="Loading transactions" />}
        {!loading && page && (
          <>
            <p className="muted" aria-live="polite" data-testid="result-count">{page.totalElements} transaction{page.totalElements === 1 ? '' : 's'}</p>
            <div className="table-wrap">
              <table className="table" data-testid="transactions-table">
                <caption className="visually-hidden">Transactions, newest first</caption>
                <thead>
                  <tr><th scope="col">Date</th><th scope="col">Description</th><th scope="col">Type</th>
                    <th scope="col" className="num">Amount</th><th scope="col" className="num">Balance</th></tr>
                </thead>
                <tbody>
                  {page.content.map((t) => (
                    <tr key={t.id} data-testid="transaction-row">
                      <td>{formatDateTime(t.createdAt)}</td>
                      <td>{t.description}<div className="muted small">{t.counterparty}</div></td>
                      <td data-testid="transaction-type">{typeLabel[t.type]}</td>
                      <td className={`num ${isDebit(t.type) ? 'debit' : 'credit'}`} data-testid="transaction-amount">
                        {isDebit(t.type) ? '−' : '+'}{formatMoney(t.amount)}
                      </td>
                      <td className="num">{formatMoney(t.balanceAfter)}</td>
                    </tr>
                  ))}
                  {page.content.length === 0 && <tr><td colSpan={5} className="empty">No transactions match these filters.</td></tr>}
                </tbody>
              </table>
            </div>
            <nav className="pagination" aria-label="Pagination">
              <button type="button" className="btn" disabled={pageNumber === 0} onClick={() => setPageNumber((p) => p - 1)} data-testid="prev-page">Previous</button>
              <span data-testid="page-indicator">Page {page.totalPages === 0 ? 0 : page.page + 1} of {page.totalPages}</span>
              <button type="button" className="btn" disabled={page.page + 1 >= page.totalPages} onClick={() => setPageNumber((p) => p + 1)} data-testid="next-page">Next</button>
            </nav>
          </>
        )}
      </section>
    </>
  );
}
