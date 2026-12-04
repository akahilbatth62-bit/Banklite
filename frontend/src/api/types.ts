// TypeScript mirrors of the backend DTOs (see backend/.../web/dto).
export type Role = 'CUSTOMER' | 'ADMIN';
export type AccountType = 'CHEQUING' | 'SAVINGS';
export type AccountStatus = 'ACTIVE' | 'FROZEN';
export type TransactionType = 'DEPOSIT' | 'WITHDRAWAL' | 'TRANSFER_IN' | 'TRANSFER_OUT' | 'BILL_PAYMENT' | 'INTEREST';
export type BillPaymentStatus = 'SCHEDULED' | 'PAID' | 'FAILED' | 'CANCELLED';

export interface User {
  id: number;
  email: string;
  firstName: string;
  lastName: string;
  role: Role;
}

export interface LoginResponse {
  token: string;
  tokenType: 'Bearer';
  expiresAt: string;
  user: User;
}

export interface Account {
  id: number;
  accountNumber: string;
  type: AccountType;
  displayName: string;
  balance: number;
  status: AccountStatus;
  createdAt: string;
}

export interface Transaction {
  id: number;
  accountId: number;
  type: TransactionType;
  amount: number;
  balanceAfter: number;
  description?: string;
  counterparty?: string;
  referenceId: string;
  createdAt: string;
}

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface TransferResponse {
  referenceId: string;
  status: string;
  fromAccountId: number;
  toAccount: string;
  recipientName?: string;
  amount: number;
  fromBalanceAfter: number;
  external: boolean;
  createdAt: string;
}

export interface Payee {
  id: number;
  name: string;
  category: string;
  payeeAccountNumber: string;
}

export interface BillerSuggestion {
  name: string;
  category: string;
}

export interface BillPayment {
  id: number;
  payeeId: number;
  payeeName: string;
  fromAccountId: number;
  fromAccountMasked: string;
  amount: number;
  scheduledDate: string;
  status: BillPaymentStatus;
  failureReason?: string;
  referenceId?: string;
}

export interface Customer {
  id: number;
  email: string;
  firstName: string;
  lastName: string;
  locked: boolean;
  createdAt: string;
  accounts: Account[];
}

export interface AuditLog {
  id: number;
  actorEmail: string;
  action: string;
  details?: string;
  createdAt: string;
}

export interface TransactionFilters {
  from?: string;
  to?: string;
  type?: TransactionType | '';
  minAmount?: string;
  maxAmount?: string;
}

/** RFC 7807 error body returned by the API. */
export interface Problem {
  status: number;
  title: string;
  detail: string;
  code: string;
  errors?: { field: string; message: string }[];
}
