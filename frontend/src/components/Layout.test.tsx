import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { AuthProvider } from '../auth/AuthContext';
import { RequireAuth } from '../auth/RequireAuth';
import { LoginPage } from '../pages/LoginPage';
import { Layout } from './Layout';
import { aisha, jsonResponse, mockApi, signedIn } from '../test/utils';

/** Regression test for BUG-002 (sign-out confirmation lost; previous user's page remembered). */
describe('Sign out', () => {
  it('lands on the login page with a confirmation and forgets the previous page', async () => {
    signedIn();
    const fetchMock = mockApi({
      'GET /api/auth/me': () => jsonResponse(aisha),
      'POST /api/auth/logout': () => jsonResponse(null, 204),
      'POST /api/auth/login': () => jsonResponse({ token: 'new', user: { ...aisha, firstName: 'Liam' } }),
    });
    render(
      <MemoryRouter initialEntries={['/accounts/1']}>
        <AuthProvider>
          <Routes>
            <Route element={<Layout />}>
              <Route path="/login" element={<LoginPage />} />
              <Route path="/" element={<RequireAuth><h1>Home</h1></RequireAuth>} />
              <Route path="/accounts/:id" element={<RequireAuth><h1>Aisha's account</h1></RequireAuth>} />
            </Route>
          </Routes>
        </AuthProvider>
      </MemoryRouter>,
    );
    await screen.findByRole('heading', { name: "Aisha's account" });

    await userEvent.click(screen.getByRole('button', { name: 'Sign out' }));

    expect(await screen.findByTestId('logged-out-message')).toHaveTextContent('You have been signed out.');
    expect(sessionStorage.getItem('banklite.token')).toBeNull();
    expect(fetchMock).toHaveBeenCalledWith('/api/auth/logout', expect.objectContaining({ method: 'POST' }));

    // the next user signing in must NOT be sent to the previous user's account page
    await userEvent.type(screen.getByLabelText('Email'), 'liam@x.ca');
    await userEvent.type(screen.getByLabelText('Password'), 'Demo123!');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('heading', { name: 'Home' })).toBeInTheDocument();
  });
});
