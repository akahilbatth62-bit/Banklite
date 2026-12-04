import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { MoveMoneyPage } from './MoveMoneyPage';
import { accounts, aisha, jsonResponse, mockApi, problem, renderAt, signedIn } from '../test/utils';

const baseRoutes = {
  'GET /api/auth/me': () => jsonResponse(aisha),
  'GET /api/accounts': () => jsonResponse(accounts),
  'GET /api/accounts/limits': () => jsonResponse({ remainingDailyExternalTransfer: 3000 }),
};
const transferOk = { referenceId: 'abcdef12-0000-0000-0000-000000000000', status: 'COMPLETED', fromAccountId: 1, toAccount: '****4321', amount: 25, fromBalanceAfter: 1475.5, external: false, createdAt: '' };

describe('MoveMoneyPage - transfer', () => {
  it('sends an own-account transfer with an Idempotency-Key header', async () => {
    signedIn();
    const fetchMock = mockApi({ ...baseRoutes, 'POST /api/transactions/transfer': () => jsonResponse(transferOk, 201) });
    renderAt('/move-money', '/move-money', <MoveMoneyPage />);

    await userEvent.type(await screen.findByLabelText('Amount (CAD)'), '25');
    await userEvent.click(screen.getByRole('button', { name: 'Transfer' }));

    expect(await screen.findByTestId('transfer-success')).toHaveTextContent('Transferred $25.00');
    const call = fetchMock.mock.calls.find(([url]) => String(url).includes('/transfer'))!;
    expect(new Headers(call[1]!.headers).get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/);
    expect(JSON.parse(call[1]!.body as string)).toEqual({ fromAccountId: 1, toAccountId: 2, amount: '25' });
  });

  it('re-uses the SAME idempotency key when the user retries after a failure', async () => {
    signedIn();
    let attempts = 0;
    const fetchMock = mockApi({
      ...baseRoutes,
      'POST /api/transactions/transfer': () => (++attempts === 1 ? problem(500, 'INTERNAL_ERROR', 'Something went wrong') : jsonResponse(transferOk, 201)),
    });
    renderAt('/move-money', '/move-money', <MoveMoneyPage />);
    await userEvent.type(await screen.findByLabelText('Amount (CAD)'), '25');
    await userEvent.click(screen.getByRole('button', { name: 'Transfer' }));
    expect(await screen.findByTestId('transfer-error')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Transfer' }));
    await screen.findByTestId('transfer-success');

    const keys = fetchMock.mock.calls.filter(([url]) => String(url).includes('/transfer'))
      .map(([, init]) => new Headers(init!.headers).get('Idempotency-Key'));
    expect(keys).toHaveLength(2);
    expect(keys[0]).toBe(keys[1]);
  });

  it('validates amount and same-account selection client-side', async () => {
    signedIn();
    const fetchMock = mockApi(baseRoutes);
    renderAt('/move-money', '/move-money', <MoveMoneyPage />);
    await userEvent.type(await screen.findByLabelText('Amount (CAD)'), '10.999');
    await userEvent.selectOptions(screen.getByLabelText('To account'), '1');
    await userEvent.click(screen.getByRole('button', { name: 'Transfer' }));
    expect(screen.getByText('Enter a positive amount with at most 2 decimals')).toBeInTheDocument();
    expect(screen.getByText('Choose a different account')).toBeInTheDocument();
    expect(fetchMock.mock.calls.some(([url]) => String(url).includes('/transfer'))).toBe(false);
  });

  it('sends to another customer by email and shows the remaining daily limit', async () => {
    signedIn();
    const fetchMock = mockApi({ ...baseRoutes, 'POST /api/transactions/transfer': () => problem(422, 'DAILY_LIMIT_EXCEEDED', 'Daily transfer limit of $3000.00 exceeded. Remaining today: $3000.00') });
    renderAt('/move-money', '/move-money', <MoveMoneyPage />);
    await userEvent.click(await screen.findByLabelText('Another BankLite customer'));
    expect(await screen.findByTestId('remaining-limit')).toHaveTextContent('$3,000.00');
    await userEvent.type(screen.getByLabelText('Recipient email'), 'liam.tremblay@demo.banklite.ca');
    await userEvent.type(screen.getByLabelText('Amount (CAD)'), '3000.01');
    await userEvent.click(screen.getByRole('button', { name: 'Transfer' }));
    // 3000.01 passes client checks (< $10,000) so the server's limit error is shown
    expect(await screen.findByRole('alert')).toHaveTextContent('Daily transfer limit');
    const call = fetchMock.mock.calls.find(([url]) => String(url).includes('/transfer'))!;
    expect(JSON.parse(call[1]!.body as string).toEmail).toBe('liam.tremblay@demo.banklite.ca');
  });
});

describe('MoveMoneyPage - deposit and withdraw', () => {
  it('deposits money', async () => {
    signedIn();
    mockApi({ ...baseRoutes, 'POST /api/transactions/deposit': () => jsonResponse({ amount: 100, balanceAfter: 1600.5, type: 'DEPOSIT' }, 201) });
    renderAt('/move-money?tab=deposit', '/move-money', <MoveMoneyPage />);
    await userEvent.type(await screen.findByLabelText('Amount (CAD)'), '100');
    await userEvent.click(screen.getByRole('button', { name: 'Deposit' }));
    expect(await screen.findByTestId('deposit-success')).toHaveTextContent('New balance $1,600.50');
  });

  it('shows insufficient funds on withdraw', async () => {
    signedIn();
    mockApi({ ...baseRoutes, 'POST /api/transactions/withdraw': () => problem(422, 'INSUFFICIENT_FUNDS', 'Insufficient funds in account ending 4567') });
    renderAt('/move-money?tab=withdraw', '/move-money', <MoveMoneyPage />);
    await waitFor(() => expect(screen.getByRole('tab', { name: 'Withdraw' })).toHaveAttribute('aria-selected', 'true'));
    await userEvent.type(await screen.findByLabelText('Amount (CAD)'), '5000');
    await userEvent.click(screen.getByRole('button', { name: 'Withdraw' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Insufficient funds');
  });
});
