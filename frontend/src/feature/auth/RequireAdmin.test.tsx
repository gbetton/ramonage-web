import { act, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { noAnswer, notSignedIn, renderRoutes, signedInAdmin, signedInAsCustomer, stubApi } from '../../test/api';
import { RequireAdmin } from './RequireAdmin';

function renderProtectedPage() {
  return renderRoutes(
    [
      { path: '/connexion', element: <p>Écran de connexion</p> },
      {
        path: '/',
        element: (
          <RequireAdmin>
            <p>Page protégée</p>
          </RequireAdmin>
        ),
      },
    ],
    '/',
  );
}

describe('RequireAdmin', () => {
  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('shows the page to a signed-in administrator', async () => {
    stubApi({ 'GET /me': () => Response.json(signedInAdmin) });
    renderProtectedPage();

    expect(await screen.findByText('Page protégée')).toBeInTheDocument();
  });

  it.each([
    ['nobody', notSignedIn],
    ['a customer', signedInAsCustomer],
  ])('sends %s to the sign-in screen', async (_, me) => {
    stubApi({ 'GET /me': me });
    const router = renderProtectedPage();

    expect(await screen.findByText('Écran de connexion')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/connexion');
  });

  it('shows the loading screen at once, then tells after 3 seconds that the server is waking up', async () => {
    vi.useFakeTimers();
    let answer: (response: Response) => void = () => undefined;
    stubApi({ 'GET /me': () => new Promise((resolve) => (answer = resolve)) });
    renderProtectedPage();

    expect(screen.getByRole('status')).toHaveTextContent('Chargement…');
    await act(() => vi.advanceTimersByTimeAsync(2900));
    expect(screen.getByRole('status')).toHaveTextContent('Chargement…');
    await act(() => vi.advanceTimersByTimeAsync(200));
    expect(screen.getByRole('status')).toHaveTextContent('Le serveur se réveille, encore quelques secondes.');

    answer(Response.json(signedInAdmin));
    await act(() => vi.advanceTimersByTimeAsync(100));
    expect(screen.getByText('Page protégée')).toBeInTheDocument();
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });

  it.each([
    ['cannot be reached', () => Promise.reject(new TypeError('Failed to fetch'))],
    ['fails', () => new Response(null, { status: 503 })],
  ])('tells that the server %s, and waits again when asked to try again', async (_, failure) => {
    let respond: () => Response | Promise<Response> = failure;
    stubApi({ 'GET /me': () => respond() });
    const router = renderProtectedPage();

    expect(await screen.findByRole('alert')).toHaveTextContent('Serveur injoignable');
    expect(router.state.location.pathname).toBe('/');

    respond = noAnswer;
    await userEvent.click(screen.getByRole('button', { name: 'Réessayer' }));
    expect(await screen.findByRole('status')).toHaveTextContent('Chargement…');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('opens the app when trying again succeeds', async () => {
    let respond = () => new Response(null, { status: 503 });
    stubApi({ 'GET /me': () => respond() });
    renderProtectedPage();

    const retry = await screen.findByRole('button', { name: 'Réessayer' });
    respond = () => Response.json(signedInAdmin);
    await userEvent.click(retry);

    expect(await screen.findByText('Page protégée')).toBeInTheDocument();
  });
});
