import type {
  Account, AuditLog, BillerSuggestion, BillPayment, Customer, LoginResponse, Page, Payee, Problem,
  Transaction, TransactionFilters, TransferResponse, User,
} from './types';

const TOKEN_KEY = 'banklite.token';

/**
 * The token lives in sessionStorage: it disappears when the tab closes (bank-like behaviour).
 * Trade-off: any script on the page can read it, which is why the backend sends a strict
 * Content-Security-Policy. An httpOnly cookie would be the next hardening step (see README).
 */
export const tokenStore = {
  get: () => sessionStorage.getItem(TOKEN_KEY),
  set: (token: string) => sessionStorage.setItem(TOKEN_KEY, token),
  clear: () => sessionStorage.removeItem(TOKEN_KEY),
};

/** Error thrown for any non-2xx response; carries the API's machine-readable code. */
export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fieldErrors: Record<string, string>;

  constructor(problem: Problem) {
    super(problem.detail || problem.title || 'Request failed');
    this.status = problem.status;
    this.code = problem.code ?? 'UNKNOWN';
    this.fieldErrors = Object.fromEntries((problem.errors ?? []).map((e) => [e.field, e.message]));
  }
}

let onUnauthorized: () => void = () => {};
/** Lets the auth context react to an expired/revoked token anywhere in the app. */
export function setUnauthorizedHandler(handler: () => void) {
  onUnauthorized = handler;
}

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers);
  const token = tokenStore.get();
  if (token) headers.set('Authorization', `Bearer ${token}`);
  if (options.body && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json');

  const response = await fetch(path, { ...options, headers });
  if (response.status === 401 && token) {
    onUnauthorized();
  }
  if (!response.ok) {
    let problem: Problem;
    try {
      problem = await response.json();
    } catch {
      problem = { status: response.status, title: response.statusText, detail: 'Unexpected server error', code: 'UNKNOWN' };
    }
    throw new ApiError(problem);
  }
  if (response.status === 204) return undefined as T;
  const type = response.headers.get('Content-Type') ?? '';
  return (type.includes('json') ? response.json() : response.text()) as Promise<T>;
}

function query(params: Record<string, string | number | undefined>): string {
  const q = new URLSearchParams();
  Object.entries(params).forEach(([k, v]) => {
    if (v !== undefined && v !== '') q.set(k, String(v));
  });
  const s = q.toString();
  return s ? `?${s}` : '';
}

const json = (body: unknown) => JSON.stringify(body);

export const api = {
  login: (email: string, password: string) =>
    request<LoginResponse>('/api/auth/login', { method: 'POST', body: json({ email, password }) }),
  register: (data: { email: string; password: string; firstName: string; lastName: string }) =>
    request<User>('/api/auth/register', { method: 'POST', body: json(data) }),
  logout: () => request<void>('/api/auth/logout', { method: 'POST' }),
  me: () => request<User>('/api/auth/me'),

  accounts: () => request<Account[]>('/api/accounts'),
  account: (id: number) => request<Account>(`/api/accounts/${id}`),
  limits: () => request<{ remainingDailyExternalTransfer: number }>('/api/accounts/limits'),
  transactions: (id: number, filters: TransactionFilters, page: number, size = 10) =>
    request<Page<Transaction>>(`/api/accounts/${id}/transactions${query({ ...filters, page, size })}`),
  exportCsv: (id: number, filters: TransactionFilters) =>
    request<string>(`/api/accounts/${id}/transactions/export${query({ ...filters })}`, { headers: { Accept: 'text/csv' } }),

  deposit: (accountId: number, amount: string, description: string, key: string) =>
    request<Transaction>('/api/transactions/deposit', {
      method: 'POST', headers: { 'Idempotency-Key': key }, body: json({ accountId, amount, description }),
    }),
  withdraw: (accountId: number, amount: string, description: string, key: string) =>
    request<Transaction>('/api/transactions/withdraw', {
      method: 'POST', headers: { 'Idempotency-Key': key }, body: json({ accountId, amount, description }),
    }),
  transfer: (body: { fromAccountId: number; toAccountId?: number; toEmail?: string; amount: string; description?: string }, key: string) =>
    request<TransferResponse>('/api/transactions/transfer', {
      method: 'POST', headers: { 'Idempotency-Key': key }, body: json(body),
    }),

  payees: () => request<Payee[]>('/api/payees'),
  billers: () => request<BillerSuggestion[]>('/api/payees/billers'),
  addPayee: (data: { name: string; category: string; payeeAccountNumber: string }) =>
    request<Payee>('/api/payees', { method: 'POST', body: json(data) }),
  deletePayee: (id: number) => request<void>(`/api/payees/${id}`, { method: 'DELETE' }),
  billPayments: () => request<BillPayment[]>('/api/bill-payments'),
  scheduleBill: (data: { payeeId: number; fromAccountId: number; amount: string; scheduledDate: string }) =>
    request<BillPayment>('/api/bill-payments', { method: 'POST', body: json(data) }),
  cancelBill: (id: number) => request<BillPayment>(`/api/bill-payments/${id}/cancel`, { method: 'POST' }),

  customers: () => request<Customer[]>('/api/admin/customers'),
  freeze: (accountId: number, reason: string) =>
    request<Account>(`/api/admin/accounts/${accountId}/freeze`, { method: 'POST', body: json({ reason }) }),
  unfreeze: (accountId: number) => request<Account>(`/api/admin/accounts/${accountId}/unfreeze`, { method: 'POST' }),
  unlockUser: (userId: number) => request<void>(`/api/admin/users/${userId}/unlock`, { method: 'POST' }),
  auditLogs: (action: string, page: number) =>
    request<Page<AuditLog>>(`/api/admin/audit-logs${query({ action, page, size: 15 })}`),
};
