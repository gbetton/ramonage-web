import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { noAnswer, renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { AppointmentRequestsPage } from './AppointmentRequestsPage';
import { hugoRequest, louisRequest } from './requestFixtures';

function renderPage(answer: () => Response | Promise<Response>, others: ApiResponses = {}) {
  stubApi({ 'GET /appointment-requests': answer, ...others });
  return renderRoutes(
    [
      { path: '/demandes-de-rendez-vous', element: <AppointmentRequestsPage /> },
      { path: '/demandes-de-rendez-vous/:requestId', element: <h1>Calendrier de la demande</h1> },
    ],
    '/demandes-de-rendez-vous',
  );
}

describe('AppointmentRequestsPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('lists the appointment requests in the order given, with what each customer sent', async () => {
    renderPage(() => Response.json([hugoRequest, louisRequest]));

    expect(await screen.findByRole('heading', { level: 1, name: /^Demandes de rendez-vous\s*2$/ })).toBeInTheDocument();
    const items = screen.getAllByRole('listitem');
    const [hugo, louis] = items;
    expect(items).toHaveLength(2);
    expect(hugo).toHaveTextContent('Ramonage, Nettoyage de toit');
    expect(screen.getByRole('heading', { level: 2, name: 'Hugo Roux' })).toBeInTheDocument();
    expect(hugo).toHaveTextContent('06 39 98 00 04');
    expect(hugo).toHaveTextContent('3 Rue du Lac 74940 Annecy-le-Vieux');
    expect(hugo).toHaveTextContent('Reçue le 21 déc.');
    expect(hugo).toHaveTextContent('Message du client');
    expect(screen.getByText('Sonnez au portail.')).toBeInTheDocument();
    expect(louis).toHaveTextContent('Louis Bernard');
    expect(louis).not.toHaveTextContent('Message du client');
  });

  it('shows the slots in order of preference, those no longer free as such, and chooses the first free one', async () => {
    const [first, second, third] = hugoRequest.slots;
    if (first === undefined || second === undefined || third === undefined) {
      throw new Error('Three slots expected');
    }
    renderPage(() => Response.json([{ ...hugoRequest, slots: [first, { ...second, state: 'past' }, third] }]));

    const slots = within(await screen.findByRole('group', { name: 'Créneaux proposés' })).getAllByRole('button');
    expect(slots.map((slot) => slot.textContent)).toEqual([
      'Ven. 29 janv. · 9 h – 12 h Déjà pris',
      'Mer. 20 janv. · 10 h – 13 h Passé',
      'Jeu. 21 janv. · 14 h – 17 h 3e choix',
    ]);
    expect(slots.map((slot) => slot.hasAttribute('disabled'))).toEqual([true, true, false]);
    expect(slots.map((slot) => slot.getAttribute('aria-pressed'))).toEqual(['false', 'false', 'true']);
  });

  it('opens the calendar on the slot chosen', async () => {
    const router = renderPage(() => Response.json([hugoRequest]));

    const link = await screen.findByRole('link', { name: 'Voir dans le calendrier la demande de Hugo Roux' });
    expect(link).toHaveAttribute('href', `/demandes-de-rendez-vous/${hugoRequest.id}?creneau=2`);
    await userEvent.click(screen.getByRole('button', { name: /^Jeu\. 21 janv\. · 14 h/ }));
    await userEvent.click(link);

    expect(await screen.findByRole('heading', { name: 'Calendrier de la demande' })).toBeInTheDocument();
    expect(router.state.location.search).toBe('?creneau=3');
  });

  it('counts the requests again when it opens, for the number in the menu', async () => {
    const counts = vi.fn(() => Response.json({ callbackRequests: 0, appointmentRequests: 1 }));
    renderPage(() => Response.json([hugoRequest]), { 'GET /waiting-counts': counts });

    await vi.waitFor(() => {
      expect(counts).toHaveBeenCalledTimes(1);
    });
  });

  it('says that there is no request', async () => {
    renderPage(() => Response.json([]));

    expect(await screen.findByText('Aucune demande de rendez-vous.')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Demandes de rendez-vous' })).toBeInTheDocument();
  });

  it('says that the requests are loading', async () => {
    renderPage(noAnswer);
    expect(await screen.findByText('Chargement…')).toBeInTheDocument();
    expect(screen.queryByText('Aucune demande de rendez-vous.')).not.toBeInTheDocument();
  });

  it('says when the requests cannot be loaded', async () => {
    renderPage(() => new Response(null, { status: 500 }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      "Les demandes de rendez-vous n'ont pas pu être chargées. Rechargez la page.",
    );
  });
});
