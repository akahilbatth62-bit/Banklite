import { screen } from '@testing-library/react';
import axe from 'axe-core';
import { describe, expect, it } from 'vitest';
import { LoginPage } from '../pages/LoginPage';
import { RegisterPage } from '../pages/RegisterPage';
import { MoveMoneyPage } from '../pages/MoveMoneyPage';
import { accounts, aisha, jsonResponse, mockApi, renderAt, signedIn } from './utils';

/**
 * Component-level accessibility smoke checks with axe-core (the same engine the Selenium suite
 * runs against the real pages). jsdom has no layout engine, so colour-contrast is checked in the
 * browser-based E2E suite instead.
 */
async function violations(container: HTMLElement) {
  const result = await axe.run(container, { rules: { 'color-contrast': { enabled: false }, region: { enabled: false } } });
  return result.violations.map((v) => `${v.id}: ${v.help} (${v.nodes.length} nodes)`);
}

describe('accessibility (axe-core)', () => {
  it('login page has no detectable violations', async () => {
    mockApi({});
    const { container } = renderAt('/login', '/login', <LoginPage />);
    expect(await violations(container)).toEqual([]);
  });

  it('register page has no detectable violations, including with errors shown', async () => {
    mockApi({});
    const { container } = renderAt('/register', '/register', <RegisterPage />);
    screen.getByRole('button', { name: 'Create account' }).click();
    await screen.findByText('First name is required');
    expect(await violations(container)).toEqual([]);
  });

  it('move-money page has no detectable violations', async () => {
    signedIn();
    mockApi({
      'GET /api/auth/me': () => jsonResponse(aisha),
      'GET /api/accounts': () => jsonResponse(accounts),
      'GET /api/accounts/limits': () => jsonResponse({ remainingDailyExternalTransfer: 3000 }),
    });
    const { container } = renderAt('/move-money', '/move-money', <MoveMoneyPage />);
    await screen.findByLabelText('Amount (CAD)');
    expect(await violations(container)).toEqual([]);
  });
});
