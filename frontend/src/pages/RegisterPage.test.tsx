import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { RegisterPage } from './RegisterPage';
import { jsonResponse, mockApi, problem, renderAt } from '../test/utils';

const renderRegister = () => renderAt('/register', '/register', <RegisterPage />, { '/login': <h1>Login page</h1> });

async function fill(password: string, confirm = password) {
  await userEvent.type(screen.getByLabelText('First name'), 'Nia');
  await userEvent.type(screen.getByLabelText('Last name'), 'Ray');
  await userEvent.type(screen.getByLabelText('Email'), 'nia@example.ca');
  await userEvent.type(screen.getByLabelText('Password'), password);
  await userEvent.type(screen.getByLabelText('Confirm password'), confirm);
  await userEvent.click(screen.getByRole('button', { name: 'Create account' }));
}

describe('RegisterPage', () => {
  it('shows live password rules and blocks a weak password', async () => {
    const fetchMock = mockApi({});
    renderRegister();
    await fill('weakpass');
    expect(screen.getByTestId('password-error')).toHaveTextContent(/uppercase letter, a digit, a special character/);
    expect(screen.getByLabelText('Password')).toHaveAttribute('aria-invalid', 'true');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('requires matching passwords', async () => {
    mockApi({});
    renderRegister();
    await fill('Str0ng!pass', 'Str0ng!pasz');
    expect(screen.getByText('Passwords do not match')).toBeInTheDocument();
  });

  it('registers and redirects to login', async () => {
    mockApi({ 'POST /api/auth/register': () => jsonResponse({ id: 9, email: 'nia@example.ca' }, 201) });
    renderRegister();
    await fill('Str0ng!pass');
    expect(await screen.findByRole('heading', { name: 'Login page' })).toBeInTheDocument();
  });

  it('shows a duplicate-email error from the server', async () => {
    mockApi({ 'POST /api/auth/register': () => problem(409, 'EMAIL_IN_USE', 'An account with this email already exists') });
    renderRegister();
    await fill('Str0ng!pass');
    expect(await screen.findByRole('alert')).toHaveTextContent('already exists');
  });
});
