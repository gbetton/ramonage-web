import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { RequireCustomerAccount } from '../auth/RequireCustomerAccount';
import { CustomerSpacePage } from './CustomerSpacePage';

const camille = () => Response.json({ firstName: 'Camille', lastName: 'Durand' });

/** Opens the space with a session that says who is signed in, one answer after the other. */
function renderPage(sessions: string[], responses: ApiResponses = {}) {
  const session = vi.fn(() => {
    const signedInAs = sessions[Math.min(session.mock.calls.length, sessions.length) - 1];
    return Response.json({ signedInAs, publicSiteOpen: true, customerAccountOpen: true });
  });
  stubApi({ 'GET /session': session, 'GET /customer-space/me': camille, ...responses });
  // As inside RequireCustomerAccount, which waits for the session.
  return renderRoutes(
    [
      {
        path: '/espace-client',
        element: (
          <RequireCustomerAccount homePath="/">
            <CustomerSpacePage />
          </RequireCustomerAccount>
        ),
      },
      { path: '/espace-client/connexion', element: <p>Connexion</p> },
    ],
    '/espace-client',
  );
}

describe('CustomerSpacePage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('greets the customer by their name', async () => {
    renderPage(['customer']);

    expect(await screen.findByRole('heading', { name: 'Bonjour Camille Durand' })).toBeInTheDocument();
  });

  it('greets a customer recorded without a first name', async () => {
    renderPage(['customer'], { 'GET /customer-space/me': () => Response.json({ lastName: 'Durand' }) });

    expect(await screen.findByRole('heading', { name: 'Bonjour Durand' })).toBeInTheDocument();
  });

  it.each(['nobody', 'administrator'])('leads to the sign-in when %s is signed in', async (kind) => {
    renderPage([kind]);

    expect(await screen.findByText('Connexion')).toBeInTheDocument();
  });

  it('leads to the sign-in once the session has ended', async () => {
    renderPage(['customer', 'nobody'], { 'GET /customer-space/me': () => new Response(null, { status: 401 }) });

    expect(await screen.findByText('Connexion')).toBeInTheDocument();
  });

  it('offers to try again when the server fails', async () => {
    const answers = [new Response(null, { status: 500 }), camille()];
    renderPage(['customer'], { 'GET /customer-space/me': () => answers.shift() ?? camille() });

    await userEvent.click(await screen.findByRole('button', { name: 'Réessayer' }));

    expect(await screen.findByRole('heading', { name: 'Bonjour Camille Durand' })).toBeInTheDocument();
  });

  it('signs out, then leads to the sign-in', async () => {
    renderPage(['customer'], { 'POST /logout': () => new Response(null, { status: 204 }) });

    await userEvent.click(await screen.findByRole('button', { name: 'Se déconnecter' }));

    expect(await screen.findByText('Connexion')).toBeInTheDocument();
  });

  it('says that signing out failed while the session goes on', async () => {
    renderPage(['customer'], { 'POST /logout': () => new Response(null, { status: 500 }) });

    await userEvent.click(await screen.findByRole('button', { name: 'Se déconnecter' }));

    expect(await screen.findByRole('alert')).toHaveTextContent("La déconnexion n'a pas abouti. Réessayez.");
    expect(screen.getByRole('button', { name: 'Se déconnecter' })).toBeEnabled();
  });

  it('leads to the sign-in when the session had ended before signing out', async () => {
    renderPage(['customer', 'nobody'], { 'POST /logout': () => new Response(null, { status: 403 }) });

    await userEvent.click(await screen.findByRole('button', { name: 'Se déconnecter' }));

    expect(await screen.findByText('Connexion')).toBeInTheDocument();
  });
});
