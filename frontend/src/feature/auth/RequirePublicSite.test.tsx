import { act, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import fr from '../../i18n/locales/fr.json';
import { noAnswer, renderRoutes, stubApi } from '../../test/api';
import { RequirePublicSite } from './RequirePublicSite';

const session = (publicSiteOpen: boolean) => () => Response.json({ signedInAs: 'nobody', publicSiteOpen });

function renderPublicPage() {
  return renderRoutes(
    [
      { path: '/clients', element: <p>Application</p> },
      {
        path: '/',
        element: (
          <RequirePublicSite appPath="/clients">
            <p>Page publique</p>
          </RequirePublicSite>
        ),
      },
    ],
    '/',
  );
}

describe('RequirePublicSite', () => {
  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('shows the page while the public site is open', async () => {
    stubApi({ 'GET /session': session(true) });
    renderPublicPage();

    expect(await screen.findByText('Page publique')).toBeInTheDocument();
  });

  it('leads to the app while the public site is closed, without showing the page', async () => {
    stubApi({ 'GET /session': session(false) });
    const router = renderPublicPage();

    expect(await screen.findByText('Application')).toBeInTheDocument();
    expect(screen.queryByText('Page publique')).not.toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/clients');
  });

  it('shows the name of the company at once, then tells after 3 seconds that the server is waking up', async () => {
    vi.useFakeTimers();
    stubApi({ 'GET /session': noAnswer });
    renderPublicPage();

    expect(screen.getByText(fr.company.name)).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('Chargement…');
    await act(() => vi.advanceTimersByTimeAsync(3100));
    expect(screen.getByRole('status')).toHaveTextContent('Le serveur se réveille, encore quelques secondes.');
    expect(screen.queryByText('Page publique')).not.toBeInTheDocument();
  });

  it('shows nothing of the page when the server cannot be reached, until trying again succeeds', async () => {
    let respond = () => new Response(null, { status: 503 });
    stubApi({ 'GET /session': () => respond() });
    renderPublicPage();

    expect(await screen.findByRole('alert')).toHaveTextContent('Serveur injoignable');
    expect(screen.queryByText('Page publique')).not.toBeInTheDocument();

    respond = session(true);
    await userEvent.click(screen.getByRole('button', { name: 'Réessayer' }));
    expect(await screen.findByText('Page publique')).toBeInTheDocument();
  });
});
