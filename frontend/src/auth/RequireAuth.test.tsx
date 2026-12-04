import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { RequireAuth } from './RequireAuth';
import { aisha, jsonResponse, mockApi, renderAt, signedIn } from '../test/utils';

describe('RequireAuth', () => {
  it('redirects anonymous users to the login page', async () => {
    mockApi({});
    renderAt('/secret', '/secret', <RequireAuth><p>Secret</p></RequireAuth>, { '/login': <h1>Login</h1> });
    expect(await screen.findByRole('heading', { name: 'Login' })).toBeInTheDocument();
    expect(screen.queryByText('Secret')).not.toBeInTheDocument();
  });

  it('keeps customers out of admin-only routes', async () => {
    signedIn();
    mockApi({ 'GET /api/auth/me': () => jsonResponse(aisha) });
    renderAt('/admin', '/admin', <RequireAuth role="ADMIN"><p>Admin stuff</p></RequireAuth>, { '/': <h1>Customer home</h1> });
    expect(await screen.findByRole('heading', { name: 'Customer home' })).toBeInTheDocument();
  });

  it('signs the user out when the stored token is no longer valid', async () => {
    signedIn();
    mockApi({ 'GET /api/auth/me': () => jsonResponse({ status: 401, code: 'UNAUTHENTICATED', detail: 'Authentication required' }, 401) });
    renderAt('/secret', '/secret', <RequireAuth><p>Secret</p></RequireAuth>, { '/login': <h1>Login</h1> });
    expect(await screen.findByRole('heading', { name: 'Login' })).toBeInTheDocument();
    expect(sessionStorage.getItem('banklite.token')).toBeNull();
  });
});
