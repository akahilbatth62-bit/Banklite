import { describe, expect, it } from 'vitest';
import { formatMoney, isDebit, newIdempotencyKey, passwordProblems, validateAmount } from './format';

describe('validateAmount', () => {
  it.each([
    ['', 'Enter an amount'],
    ['abc', 'Enter a positive amount with at most 2 decimals'],
    ['-5', 'Enter a positive amount with at most 2 decimals'],
    ['10.999', 'Enter a positive amount with at most 2 decimals'],
    ['0', 'Amount must be greater than zero'],
    ['0.00', 'Amount must be greater than zero'],
    ['10000.01', 'Maximum per transaction is $10,000.00'],
  ])('rejects "%s"', (input, message) => {
    expect(validateAmount(input)).toBe(message);
  });

  it.each(['0.01', '10', '10.5', '99.99', '10000', '10000.00'])('accepts "%s"', (input) => {
    expect(validateAmount(input)).toBeNull();
  });
});

describe('passwordProblems', () => {
  it('lists every missing rule', () => {
    expect(passwordProblems('abc')).toEqual(['At least 8 characters', 'An uppercase letter', 'A digit', 'A special character']);
  });
  it('accepts a strong password', () => {
    expect(passwordProblems('Demo123!')).toEqual([]);
  });
});

describe('formatting helpers', () => {
  it('formats Canadian dollars', () => {
    expect(formatMoney(1234.5)).toBe('$1,234.50');
  });
  it('knows which types are debits', () => {
    expect(isDebit('WITHDRAWAL')).toBe(true);
    expect(isDebit('BILL_PAYMENT')).toBe(true);
    expect(isDebit('TRANSFER_IN')).toBe(false);
    expect(isDebit('INTEREST')).toBe(false);
  });
  it('generates unique idempotency keys', () => {
    const keys = new Set(Array.from({ length: 100 }, newIdempotencyKey));
    expect(keys.size).toBe(100);
  });
});
