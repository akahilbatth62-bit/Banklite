import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { LoginPage } from './LoginPage';
import { aisha, jsonResponse, mockApi, problem, renderAt } from '../test/utils';

const renderLogin = () => renderAt('/login', '/login', <LoginPage />, { '/': <h1>Dashboard</h1>, '/admin': <h1>Admin home</h1> });

describe('LoginPage', () => {
  it('signs in and goes to the dashboard', async () => {
    const fetchMock = mockApi({
      'POST /api/auth/login': () => jsonResponse({ token: 'jwt', tokenType: 'Bearer', expiresAt: '', user: aisha }),
    });
    renderLogin();

    await userEvent.type(screen.getByLabelText('Email'), aisha.email);
    await userEvent.type(screen.getByLabelText('Password'), 'Demo123!');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByRole('heading', { name: 'Dashboard' })).toBeInTheDocument();
    expect(sessionStorage.getItem('banklite.token')).toBe('jwt');
    expect(JSON.parse(fetchMock.mock.calls[0][1]!.body as string)).toEqual({ email: aisha.email, password: 'Demo123!' });
  });

  it('sends admins to the admin page', async () => {
    mockApi({ 'POST /api/auth/login': () => jsonResponse({ token: 'jwt', user: { ...aisha, role: 'ADMIN' } }) });
    renderLogin();
    await userEvent.type(screen.getByLabelText('Email'), 'admin@banklite.ca');
    await userEvent.type(screen.getByLabelText('Password'), 'Admin123!');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('heading', { name: 'Admin home' })).toBeInTheDocument();
  });

  it('shows the server error for wrong credentials and keeps the user on the page', async () => {
    mockApi({ 'POST /api/auth/login': () => problem(401, 'INVALID_CREDENTIALS', 'Invalid email or password') });
    renderLogin();
    await userEvent.type(screen.getByLabelText('Email'), aisha.email);
    await userEvent.type(screen.getByLabelText('Password'), 'nope');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid email or password');
    expect(sessionStorage.getItem('banklite.token')).toBeNull();
  });

  it('shows the lockout message from the API', async () => {
    mockApi({ 'POST /api/auth/login': () => problem(423, 'ACCOUNT_LOCKED', 'Too many failed attempts. Your sign-in is locked for 15 minutes.') });
    renderLogin();
    await userEvent.type(screen.getByLabelText('Email'), aisha.email);
    await userEvent.type(screen.getByLabelText('Password'), 'x');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(/locked for 15 minutes/);
  });

  it('validates empty fields without calling the API', async () => {
    const fetchMock = mockApi({});
    renderLogin();
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(screen.getByRole('alert')).toHaveTextContent('Enter your email and password');
    await waitFor(() => expect(fetchMock).not.toHaveBeenCalled());
  });
});
