import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { AccountDetailsPage } from './AccountDetailsPage';
import { accounts, aisha, jsonResponse, mockApi, renderAt, signedIn } from '../test/utils';

const tx = (id: number, type: string, amount: number) => ({
  id, accountId: 1, type, amount, balanceAfter: 1000, description: `Tx ${id}`, counterparty: 'Point of sale',
  referenceId: `ref-${id}`, createdAt: '2026-03-01T15:00:00Z',
});

describe('AccountDetailsPage', () => {
  it('shows the balance, transactions and pagination, and sends filters to the API', async () => {
    signedIn();
    const fetchMock = mockApi({
      'GET /api/auth/me': () => jsonResponse(aisha),
      'GET /api/accounts/1': () => jsonResponse(accounts[0]),
      'GET /api/accounts/1/transactions': (_init, url) => {
        const page = Number(new URL(url!, 'http://x').searchParams.get('page'));
        return jsonResponse({ content: [tx(page * 10 + 1, 'WITHDRAWAL', 42.5), tx(page * 10 + 2, 'DEPOSIT', 100)], page, size: 10, totalElements: 12, totalPages: 2 });
      },
    });
    renderAt('/accounts/1', '/accounts/:id', <AccountDetailsPage />);

    expect(await screen.findByTestId('account-balance')).toHaveTextContent('$1,500.50');
    const rows = await screen.findAllByTestId('transaction-row');
    expect(rows).toHaveLength(2);
    expect(within(rows[0]).getByTestId('transaction-amount')).toHaveTextContent('−$42.50');
    expect(within(rows[1]).getByTestId('transaction-amount')).toHaveTextContent('+$100.00');
    expect(screen.getByTestId('page-indicator')).toHaveTextContent('Page 1 of 2');

    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    expect(await screen.findByTestId('page-indicator')).toHaveTextContent('Page 2 of 2');
    expect(screen.getByRole('button', { name: 'Next' })).toBeDisabled();

    await userEvent.selectOptions(screen.getByLabelText('Type'), 'BILL_PAYMENT');
    await userEvent.type(screen.getByLabelText('Min amount'), '50');
    await userEvent.click(screen.getByRole('button', { name: 'Apply' }));
    await screen.findByTestId('page-indicator');
    const lastUrl = String(fetchMock.mock.calls.at(-1)![0]);
    expect(lastUrl).toContain('type=BILL_PAYMENT');
    expect(lastUrl).toContain('minAmount=50');
    expect(lastUrl).toContain('page=0');
  });

  it('shows an error for an account that does not belong to the user', async () => {
    signedIn();
    mockApi({
      'GET /api/auth/me': () => jsonResponse(aisha),
      'GET /api/accounts/99': () => jsonResponse({ status: 404, title: 'Not Found', detail: 'Account not found', code: 'NOT_FOUND' }, 404),
      'GET /api/accounts/99/transactions': () => jsonResponse({ status: 404, title: 'Not Found', detail: 'Account not found', code: 'NOT_FOUND' }, 404),
    });
    renderAt('/accounts/99', '/accounts/:id', <AccountDetailsPage />);
    expect(await screen.findByRole('alert')).toHaveTextContent('Account not found');
  });
});
