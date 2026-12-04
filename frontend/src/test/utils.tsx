import { render } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import type { ReactElement } from 'react';
import { vi } from 'vitest';
import { AuthProvider } from '../auth/AuthContext';

/** Builds a fetch Response the way the real API would send it. */
export function jsonResponse(body: unknown, status = 200, headers: Record<string, string> = {}) {
  return new Response(status === 204 ? null : JSON.stringify(body), {
    status,
    headers: { 'Content-Type': status >= 400 ? 'application/problem+json' : 'application/json', ...headers },
  });
}

export function problem(status: number, code: string, detail: string, errors?: { field: string; message: string }[]) {
  return jsonResponse({ status, title: 'Error', detail, code, errors }, status);
}

/**
 * Replaces window.fetch with a router of fake endpoints: "METHOD /path" -> handler.
 * Unmatched calls fail loudly so a test never silently hits the network.
 */
export function mockApi(routes: Record<string, (init?: RequestInit, url?: string) => Response | Promise<Response>>) {
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const url = String(input);
    const method = (init?.method ?? 'GET').toUpperCase();
    const path = url.split('?')[0];
    const handler = routes[`${method} ${path}`];
    if (!handler) throw new Error(`Unmocked request: ${method} ${url}`);
    return handler(init, url);
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

export function renderAt(path: string, routePattern: string, element: ReactElement, extraRoutes: Record<string, ReactElement> = {}) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <AuthProvider>
        <Routes>
          <Route path={routePattern} element={element} />
          {Object.entries(extraRoutes).map(([p, el]) => <Route key={p} path={p} element={el} />)}
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  );
}

export const aisha = { id: 2, email: 'aisha.khan@demo.banklite.ca', firstName: 'Aisha', lastName: 'Khan', role: 'CUSTOMER' as const };

export const accounts = [
  { id: 1, accountNumber: '00412-1234567', type: 'CHEQUING', displayName: 'Chequing', balance: 1500.5, status: 'ACTIVE', createdAt: '2026-01-01T00:00:00Z' },
  { id: 2, accountNumber: '00412-7654321', type: 'SAVINGS', displayName: 'High-Interest Savings', balance: 10000, status: 'ACTIVE', createdAt: '2026-01-01T00:00:00Z' },
];

/** Pretend the user is already signed in (token present, /me answers). */
export function signedIn() {
  sessionStorage.setItem('banklite.token', 'test-token');
}
