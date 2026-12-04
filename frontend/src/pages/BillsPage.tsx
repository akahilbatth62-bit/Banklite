import { useEffect, useState, type FormEvent } from 'react';
import { api, ApiError } from '../api/client';
import type { Account, BillerSuggestion, BillPayment, Payee } from '../api/types';
import { Alert } from '../components/Alert';
import { SelectField, TextField } from '../components/Field';
import { Spinner } from '../components/Spinner';
import { formatMoney, todayInToronto, validateAmount } from '../utils/format';

export function BillsPage() {
  const [payees, setPayees] = useState<Payee[] | null>(null);
  const [accounts, setAccounts] = useState<Account[]>([]);
  const [billers, setBillers] = useState<BillerSuggestion[]>([]);
  const [payments, setPayments] = useState<BillPayment[]>([]);
  const [message, setMessage] = useState<{ kind: 'success' | 'error'; text: string } | null>(null);

  const reload = () => {
    api.payees().then(setPayees).catch((e: Error) => setMessage({ kind: 'error', text: e.message }));
    api.billPayments().then(setPayments).catch(() => {});
    api.accounts().then(setAccounts).catch(() => {});
  };
  useEffect(() => {
    reload();
    api.billers().then(setBillers).catch(() => {});
  }, []);

  const cancel = async (id: number) => {
    try {
      await api.cancelBill(id);
      setMessage({ kind: 'success', text: 'Payment cancelled.' });
      reload();
    } catch (err) {
      setMessage({ kind: 'error', text: err instanceof ApiError ? err.message : 'Could not cancel' });
    }
  };

  if (!payees) return <Spinner label="Loading payees" />;
  return (
    <>
      <h1>Pay bills</h1>
      {message && <Alert kind={message.kind} testId={`bills-${message.kind}`}>{message.text}</Alert>}
      <div className="grid-2 grid-2--wide">
        <section aria-labelledby="pay-heading" className="panel">
          <h2 id="pay-heading">Schedule a payment</h2>
          {payees.length === 0
            ? <p>Add a payee first.</p>
            : <PayBillForm payees={payees} accounts={accounts} onDone={(text) => { setMessage({ kind: 'success', text }); reload(); }} />}
        </section>
        <section aria-labelledby="add-payee-heading" className="panel">
          <h2 id="add-payee-heading">Add a payee</h2>
          <AddPayeeForm billers={billers} onDone={(p) => { setMessage({ kind: 'success', text: `${p.name} added.` }); reload(); }} />
          <h3>My payees</h3>
          <ul className="plain-list" data-testid="payee-list">
            {payees.map((p) => <li key={p.id}>{p.name} <span className="muted">· {p.category} · #{p.payeeAccountNumber}</span></li>)}
          </ul>
        </section>
      </div>
      <section aria-labelledby="payments-heading">
        <h2 id="payments-heading">Payments</h2>
        <div className="table-wrap">
          <table className="table" data-testid="bill-payments-table">
            <thead><tr><th scope="col">Date</th><th scope="col">Payee</th><th scope="col">From</th><th scope="col" className="num">Amount</th><th scope="col">Status</th><th scope="col"><span className="visually-hidden">Actions</span></th></tr></thead>
            <tbody>
              {payments.map((p) => (
                <tr key={p.id} data-testid="bill-payment-row">
                  <td>{p.scheduledDate}</td>
                  <td>{p.payeeName}</td>
                  <td>{p.fromAccountMasked}</td>
                  <td className="num">{formatMoney(p.amount)}</td>
                  <td><span className={`badge badge--${p.status.toLowerCase()}`} data-testid="bill-status">{p.status}</span>
                    {p.failureReason && <div className="muted small">{p.failureReason}</div>}</td>
                  <td>{p.status === 'SCHEDULED' && <button type="button" className="btn btn--small" onClick={() => cancel(p.id)} aria-label={`Cancel payment to ${p.payeeName} on ${p.scheduledDate}`}>Cancel</button>}</td>
                </tr>
              ))}
              {payments.length === 0 && <tr><td colSpan={6} className="empty">No bill payments yet.</td></tr>}
            </tbody>
          </table>
        </div>
      </section>
    </>
  );
}

function PayBillForm({ payees, accounts, onDone }: { payees: Payee[]; accounts: Account[]; onDone: (msg: string) => void }) {
  const [payeeId, setPayeeId] = useState(String(payees[0].id));
  const [accountId, setAccountId] = useState('');
  const [amount, setAmount] = useState('');
  const [date, setDate] = useState(todayInToronto());
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const selectedAccount = accountId || String(accounts.find((a) => a.type === 'CHEQUING')?.id ?? accounts[0]?.id ?? '');

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    const next: Record<string, string> = {};
    const amountError = validateAmount(amount);
    if (amountError) next.amount = amountError;
    if (!date) next.date = 'Choose a date';
    else if (date < todayInToronto()) next.date = 'Date cannot be in the past';
    setErrors(next);
    if (Object.keys(next).length) return;
    setSubmitting(true);
    try {
      const bp = await api.scheduleBill({ payeeId: Number(payeeId), fromAccountId: Number(selectedAccount), amount: amount.trim(), scheduledDate: date });
      onDone(bp.status === 'PAID'
        ? `Paid ${formatMoney(bp.amount)} to ${bp.payeeName}.`
        : `Payment of ${formatMoney(bp.amount)} to ${bp.payeeName} scheduled for ${bp.scheduledDate}.`);
      setAmount('');
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Payment failed');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <form onSubmit={onSubmit} noValidate aria-label="Pay a bill">
      <SelectField id="bill-payee" label="Payee" value={payeeId} onChange={(e) => setPayeeId(e.target.value)}>
        {payees.map((p) => <option key={p.id} value={p.id}>{p.name} (#{p.payeeAccountNumber})</option>)}
      </SelectField>
      <SelectField id="bill-account" label="From account" value={selectedAccount} onChange={(e) => setAccountId(e.target.value)}>
        {accounts.map((a) => <option key={a.id} value={a.id}>{a.displayName} — {formatMoney(a.balance)}</option>)}
      </SelectField>
      <TextField id="bill-amount" label="Amount (CAD)" inputMode="decimal" placeholder="0.00" value={amount} onChange={(e) => setAmount(e.target.value)} error={errors.amount} />
      <TextField id="bill-date" label="Payment date" type="date" min={todayInToronto()} value={date} onChange={(e) => setDate(e.target.value)} error={errors.date}
                 hint="Today = paid immediately. A future date is paid automatically on that day." />
      <button type="submit" className="btn btn--primary" disabled={submitting} data-testid="pay-bill-submit">{submitting ? 'Submitting…' : 'Pay bill'}</button>
      {error && <Alert kind="error" testId="pay-bill-error">{error}</Alert>}
    </form>
  );
}

function AddPayeeForm({ billers, onDone }: { billers: BillerSuggestion[]; onDone: (p: Payee) => void }) {
  const [name, setName] = useState('');
  const [number, setNumber] = useState('');
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [error, setError] = useState<string | null>(null);

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    const next: Record<string, string> = {};
    if (!name.trim()) next.name = 'Choose or type a payee';
    if (!/^\d{5,20}$/.test(number.trim())) next.number = 'Account number must be 5–20 digits';
    setErrors(next);
    if (Object.keys(next).length) return;
    const category = billers.find((b) => b.name.toLowerCase() === name.trim().toLowerCase())?.category ?? 'Other';
    try {
      const payee = await api.addPayee({ name: name.trim(), category, payeeAccountNumber: number.trim() });
      setName('');
      setNumber('');
      onDone(payee);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not add payee');
    }
  };

  return (
    <form onSubmit={onSubmit} noValidate aria-label="Add payee">
      <TextField id="payee-name" label="Payee" list="biller-list" value={name} onChange={(e) => setName(e.target.value)} error={errors.name} hint="e.g. Hydro One, Rogers, Enbridge Gas" />
      <datalist id="biller-list">{billers.map((b) => <option key={b.name} value={b.name} />)}</datalist>
      <TextField id="payee-number" label="Your account number with this payee" inputMode="numeric" value={number} onChange={(e) => setNumber(e.target.value)} error={errors.number} />
      <button type="submit" className="btn" data-testid="add-payee-submit">Add payee</button>
      {error && <Alert kind="error" testId="add-payee-error">{error}</Alert>}
    </form>
  );
}
