const cad = new Intl.NumberFormat('en-CA', { style: 'currency', currency: 'CAD' });
const dateTime = new Intl.DateTimeFormat('en-CA', {
  year: 'numeric', month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit', timeZone: 'America/Toronto',
});

export const formatMoney = (amount: number) => cad.format(amount);
export const formatDateTime = (iso: string) => dateTime.format(new Date(iso));

/** Debits are shown with a minus sign, credits with a plus sign. */
export const isDebit = (type: string) => ['WITHDRAWAL', 'TRANSFER_OUT', 'BILL_PAYMENT'].includes(type);

export const typeLabel: Record<string, string> = {
  DEPOSIT: 'Deposit',
  WITHDRAWAL: 'Withdrawal',
  TRANSFER_IN: 'Transfer in',
  TRANSFER_OUT: 'Transfer out',
  BILL_PAYMENT: 'Bill payment',
  INTEREST: 'Interest',
};

/** Client-side mirror of the backend's amount rules, for instant feedback (the server re-checks). */
export function validateAmount(value: string): string | null {
  if (!value.trim()) return 'Enter an amount';
  if (!/^\d+(\.\d{1,2})?$/.test(value.trim())) return 'Enter a positive amount with at most 2 decimals';
  if (Number(value) <= 0) return 'Amount must be greater than zero';
  if (Number(value) > 10000) return 'Maximum per transaction is $10,000.00';
  return null;
}

/** Same rules as the backend's StrongPasswordValidator. */
export function passwordProblems(password: string): string[] {
  const problems: string[] = [];
  if (password.length < 8) problems.push('At least 8 characters');
  if (!/[A-Z]/.test(password)) problems.push('An uppercase letter');
  if (!/[a-z]/.test(password)) problems.push('A lowercase letter');
  if (!/\d/.test(password)) problems.push('A digit');
  if (!/[^A-Za-z0-9]/.test(password)) problems.push('A special character');
  return problems;
}

/** A fresh idempotency key per form submission "intent". */
export const newIdempotencyKey = () =>
  typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? crypto.randomUUID()
    : `k-${Date.now()}-${Math.random().toString(36).slice(2, 12)}`;

export const todayInToronto = () =>
  new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Toronto' }).format(new Date()); // en-CA -> YYYY-MM-DD
