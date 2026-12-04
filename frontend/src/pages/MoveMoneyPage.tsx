import { useEffect, useMemo, useState, type FormEvent } from 'react';
import { useSearchParams } from 'react-router-dom';
import { api, ApiError } from '../api/client';
import type { Account } from '../api/types';
import { Alert } from '../components/Alert';
import { SelectField, TextField } from '../components/Field';
import { Spinner } from '../components/Spinner';
import { formatMoney, newIdempotencyKey, validateAmount } from '../utils/format';

type Tab = 'transfer' | 'deposit' | 'withdraw';
const TABS: { id: Tab; label: string }[] = [
  { id: 'transfer', label: 'Transfer' },
  { id: 'deposit', label: 'Deposit' },
  { id: 'withdraw', label: 'Withdraw' },
];

export function MoveMoneyPage() {
  const [params, setParams] = useSearchParams();
  const tab = (TABS.find((t) => t.id === params.get('tab'))?.id ?? 'transfer') as Tab;
  const [accounts, setAccounts] = useState<Account[] | null>(null);
  const [remaining, setRemaining] = useState<number | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);

  const refresh = () => {
    api.accounts().then(setAccounts).catch((e: Error) => setLoadError(e.message));
    api.limits().then((l) => setRemaining(l.remainingDailyExternalTransfer)).catch(() => setRemaining(null));
  };
  useEffect(refresh, []);

  if (loadError) return <Alert kind="error">{loadError}</Alert>;
  if (!accounts) return <Spinner label="Loading accounts" />;

  return (
    <>
      <h1>Move money</h1>
      <div role="tablist" aria-label="Money movement type" className="tabs">
        {TABS.map((t) => (
          <button key={t.id} role="tab" type="button" id={`tab-${t.id}`} aria-selected={tab === t.id}
                  aria-controls={`panel-${t.id}`} className={`tabs__tab ${tab === t.id ? 'is-active' : ''}`}
                  onClick={() => setParams({ tab: t.id })} data-testid={`tab-${t.id}`}>
            {t.label}
          </button>
        ))}
      </div>
      <section role="tabpanel" id={`panel-${tab}`} aria-labelledby={`tab-${tab}`} className="panel">
        {tab === 'transfer'
          ? <TransferForm accounts={accounts} remaining={remaining} onDone={refresh} />
          : <CashForm key={tab} kind={tab} accounts={accounts} onDone={refresh} />}
      </section>
    </>
  );
}

function TransferForm({ accounts, remaining, onDone }: { accounts: Account[]; remaining: number | null; onDone: () => void }) {
  const [mode, setMode] = useState<'own' | 'other'>('own');
  const [fromId, setFromId] = useState(String(accounts[0]?.id ?? ''));
  const [toId, setToId] = useState(String(accounts[1]?.id ?? ''));
  const [email, setEmail] = useState('');
  const [amount, setAmount] = useState('');
  const [description, setDescription] = useState('');
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [result, setResult] = useState<{ kind: 'success' | 'error'; text: string } | null>(null);
  const [submitting, setSubmitting] = useState(false);
  // One idempotency key per *intended* transfer: a double-click or network retry re-sends the SAME key,
  // so the server executes it once. It changes only when the user edits the form or after success.
  const [idempotencyKey, setIdempotencyKey] = useState(newIdempotencyKey);
  const formSignature = useMemo(() => [mode, fromId, toId, email, amount, description].join('|'), [mode, fromId, toId, email, amount, description]);
  useEffect(() => setIdempotencyKey(newIdempotencyKey()), [formSignature]);

  const fromAccount = accounts.find((a) => String(a.id) === fromId);

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (submitting) return;
    setResult(null);
    const next: Record<string, string> = {};
    const amountError = validateAmount(amount);
    if (amountError) next.amount = amountError;
    if (mode === 'own' && fromId === toId) next.to = 'Choose a different account';
    if (mode === 'other' && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) next.email = 'Enter the recipient’s email';
    setErrors(next);
    if (Object.keys(next).length) return;

    setSubmitting(true);
    try {
      const response = await api.transfer({
        fromAccountId: Number(fromId),
        ...(mode === 'own' ? { toAccountId: Number(toId) } : { toEmail: email.trim() }),
        amount: amount.trim(),
        description: description.trim() || undefined,
      }, idempotencyKey);
      setResult({
        kind: 'success',
        text: `Transferred ${formatMoney(response.amount)} to ${response.recipientName ?? 'account'} ${response.toAccount}. Reference ${response.referenceId.slice(0, 8)}.`,
      });
      setAmount('');
      setDescription('');
      setIdempotencyKey(newIdempotencyKey());
      onDone();
    } catch (err) {
      setResult({ kind: 'error', text: err instanceof ApiError ? err.message : 'Transfer failed. Please try again.' });
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <form onSubmit={onSubmit} noValidate aria-label="Transfer money" className="form-narrow">
      <fieldset className="radio-group">
        <legend>Send to</legend>
        <label><input type="radio" name="mode" value="own" checked={mode === 'own'} onChange={() => setMode('own')} data-testid="mode-own" /> My other account</label>
        <label><input type="radio" name="mode" value="other" checked={mode === 'other'} onChange={() => setMode('other')} data-testid="mode-other" /> Another BankLite customer</label>
      </fieldset>
      <SelectField id="from-account" label="From account" value={fromId} onChange={(e) => setFromId(e.target.value)}>
        {accounts.map((a) => <option key={a.id} value={a.id}>{a.displayName} ({a.accountNumber}) — {formatMoney(a.balance)}</option>)}
      </SelectField>
      {mode === 'own' ? (
        <SelectField id="to-account" label="To account" value={toId} onChange={(e) => setToId(e.target.value)} error={errors.to}>
          {accounts.map((a) => <option key={a.id} value={a.id}>{a.displayName} ({a.accountNumber})</option>)}
        </SelectField>
      ) : (
        <TextField id="recipient-email" label="Recipient email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} error={errors.email}
                   hint={remaining !== null ? <>Daily limit remaining for other customers: <strong data-testid="remaining-limit">{formatMoney(remaining)}</strong></> : undefined} />
      )}
      <TextField id="amount" label="Amount (CAD)" inputMode="decimal" placeholder="0.00" value={amount} onChange={(e) => setAmount(e.target.value)} error={errors.amount}
                 hint={fromAccount ? `Available: ${formatMoney(fromAccount.balance)}` : undefined} />
      <TextField id="description" label="Message (optional)" maxLength={140} value={description} onChange={(e) => setDescription(e.target.value)} />
      <button type="submit" className="btn btn--primary" disabled={submitting} data-testid="transfer-submit">
        {submitting ? 'Sending…' : 'Transfer'}
      </button>
      {result && <Alert kind={result.kind} testId={`transfer-${result.kind}`}>{result.text}</Alert>}
    </form>
  );
}

function CashForm({ kind, accounts, onDone }: { kind: 'deposit' | 'withdraw'; accounts: Account[]; onDone: () => void }) {
  const [accountId, setAccountId] = useState(String(accounts[0]?.id ?? ''));
  const [amount, setAmount] = useState('');
  const [description, setDescription] = useState('');
  const [amountError, setAmountError] = useState<string | null>(null);
  const [result, setResult] = useState<{ kind: 'success' | 'error'; text: string } | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [key, setKey] = useState(newIdempotencyKey);
  useEffect(() => setKey(newIdempotencyKey()), [accountId, amount, description]);

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (submitting) return;
    setResult(null);
    const problem = validateAmount(amount);
    setAmountError(problem);
    if (problem) return;
    setSubmitting(true);
    try {
      const call = kind === 'deposit' ? api.deposit : api.withdraw;
      const tx = await call(Number(accountId), amount.trim(), description.trim(), key);
      setResult({ kind: 'success', text: `${kind === 'deposit' ? 'Deposited' : 'Withdrew'} ${formatMoney(tx.amount)}. New balance ${formatMoney(tx.balanceAfter)}.` });
      setAmount('');
      setDescription('');
      onDone();
    } catch (err) {
      setResult({ kind: 'error', text: err instanceof ApiError ? err.message : 'Something went wrong' });
    } finally {
      setSubmitting(false);
    }
  };

  const verb = kind === 'deposit' ? 'Deposit' : 'Withdraw';
  return (
    <form onSubmit={onSubmit} noValidate aria-label={`${verb} money`} className="form-narrow">
      {kind === 'deposit' && <p className="muted">Simulated mobile cheque deposit — funds are available immediately.</p>}
      <SelectField id="cash-account" label={kind === 'deposit' ? 'To account' : 'From account'} value={accountId} onChange={(e) => setAccountId(e.target.value)}>
        {accounts.map((a) => <option key={a.id} value={a.id}>{a.displayName} ({a.accountNumber}) — {formatMoney(a.balance)}</option>)}
      </SelectField>
      <TextField id="cash-amount" label="Amount (CAD)" inputMode="decimal" placeholder="0.00" value={amount} onChange={(e) => setAmount(e.target.value)} error={amountError} />
      <TextField id="cash-description" label="Description (optional)" maxLength={140} value={description} onChange={(e) => setDescription(e.target.value)} />
      <button type="submit" className="btn btn--primary" disabled={submitting} data-testid={`${kind}-submit`}>{submitting ? 'Processing…' : verb}</button>
      {result && <Alert kind={result.kind} testId={`${kind}-${result.kind}`}>{result.text}</Alert>}
    </form>
  );
}
