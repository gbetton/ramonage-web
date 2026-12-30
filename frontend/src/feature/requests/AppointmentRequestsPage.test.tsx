import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { noAnswer, renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { AppointmentRequestsPage } from './AppointmentRequestsPage';
import { hugoAppointment, hugoRequest, louisRequest } from './requestFixtures';

function renderPage(answer: () => Response | Promise<Response>, others: ApiResponses = {}) {
  stubApi({ 'GET /appointment-requests': answer, ...others });
  return renderRoutes(
    [
      { path: '/demandes-de-rendez-vous', element: <AppointmentRequestsPage /> },
      { path: '/rendez-vous', element: <h1>Agenda</h1> },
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

  it('accepts the slot chosen at once, says so in green, and takes the request off the list', async () => {
    let waiting = [hugoRequest, louisRequest];
    const bodies: unknown[] = [];
    const counts = vi.fn(() => Response.json({ callbackRequests: 0, appointmentRequests: waiting.length }));
    const router = renderPage(() => Response.json(waiting), {
      'GET /waiting-counts': counts,
      [`POST /appointment-requests/${hugoRequest.id}/acceptance`]: async (request) => {
        bodies.push(await request.json());
        waiting = [louisRequest];
        return Response.json(hugoAppointment, { status: 201 });
      },
    });

    await userEvent.click(await screen.findByRole('button', { name: /^Jeu\. 21 janv\. · 14 h/ }));
    await userEvent.click(screen.getByRole('button', { name: 'Valider le créneau choisi pour Hugo Roux' }));

    expect(await screen.findByText(/Le rendez-vous de Hugo Roux est créé/)).toHaveTextContent(
      'Le rendez-vous de Hugo Roux est créé : jeudi 21 janvier 2027 à 14 h. Voir le rendez-vous',
    );
    expect(bodies).toEqual([{ startsAt: '2027-01-21T13:00:00Z' }]);
    await vi.waitFor(() => {
      expect(screen.queryByRole('heading', { name: 'Hugo Roux' })).not.toBeInTheDocument();
    });
    expect(screen.getByRole('heading', { name: 'Louis Bernard' })).toBeInTheDocument();
    expect(counts).toHaveBeenCalledTimes(2);

    await userEvent.click(screen.getByRole('link', { name: 'Voir le rendez-vous' }));
    expect(await screen.findByRole('heading', { name: 'Agenda' })).toBeInTheDocument();
    expect(router.state.location.search).toBe(`?semaine=2027-01-18&rdv=${hugoAppointment.id}`);
  });

  it.each([
    [
      409,
      { code: 'slot_taken' },
      "Le créneau choisi pour Hugo Roux n'est plus libre : aucun rendez-vous n'a été créé.",
    ],
    [409, { code: 'not_waiting' }, "La demande de Hugo Roux n'attend plus de réponse"],
    [404, {}, "La demande de Hugo Roux n'attend plus de réponse"],
    [500, {}, "La réponse à la demande de Hugo Roux n'a pas pu être enregistrée. Réessayez."],
  ])('says above the requests why nothing was done (%i %j)', async (status, body, message) => {
    const list = vi.fn(() => Response.json([hugoRequest]));
    renderPage(list, {
      [`POST /appointment-requests/${hugoRequest.id}/acceptance`]: () => Response.json(body, { status }),
    });

    await userEvent.click(await screen.findByRole('button', { name: /^Valider/ }));

    expect(await screen.findByRole('alert')).toHaveTextContent(message);
    // The slots may have changed.
    await vi.waitFor(() => {
      expect(list).toHaveBeenCalledTimes(2);
    });
  });

  it('refuses a request at once, says so in green, and takes it off the list', async () => {
    let waiting = [hugoRequest, louisRequest];
    renderPage(() => Response.json(waiting), {
      [`POST /appointment-requests/${hugoRequest.id}/refusal`]: () => {
        waiting = [louisRequest];
        return new Response(null, { status: 204 });
      },
    });

    await userEvent.click(await screen.findByRole('button', { name: 'Refuser la demande de Hugo Roux' }));

    expect(await screen.findByText('La demande de Hugo Roux est refusée.')).toBeInTheDocument();
    await vi.waitFor(() => {
      expect(screen.queryByRole('heading', { name: 'Hugo Roux' })).not.toBeInTheDocument();
    });
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('says above the requests that a refused one no longer waited', async () => {
    renderPage(() => Response.json([hugoRequest]), {
      [`POST /appointment-requests/${hugoRequest.id}/refusal`]: () =>
        Response.json({ code: 'not_waiting' }, { status: 409 }),
    });

    await userEvent.click(await screen.findByRole('button', { name: /^Refuser/ }));

    expect(await screen.findByRole('alert')).toHaveTextContent("La demande de Hugo Roux n'attend plus de réponse");
  });

  it('goes up to what came of each answer, as the request may be far below', async () => {
    const scroll = vi.spyOn(Element.prototype, 'scrollIntoView');
    renderPage(() => Response.json([hugoRequest]));

    // The page has no other answer than a 404 for it.
    await userEvent.click(await screen.findByRole('button', { name: /^Refuser/ }));
    const notice = await screen.findByRole('alert');
    expect(scroll.mock.contexts).toEqual([notice]);

    await userEvent.click(screen.getByRole('button', { name: /^Valider/ }));
    await vi.waitFor(() => {
      expect(scroll).toHaveBeenCalledTimes(2);
    });
  });

  it('says that the answer failed when the server cannot be reached', async () => {
    renderPage(() => Response.json([hugoRequest]), {
      [`POST /appointment-requests/${hugoRequest.id}/acceptance`]: () => Promise.reject(new TypeError('Failed')),
    });

    await userEvent.click(await screen.findByRole('button', { name: /^Valider/ }));

    expect(await screen.findByRole('alert')).toHaveTextContent("n'a pas pu être enregistrée. Réessayez.");
  });

  it('accepts no slot when none is free', async () => {
    const taken = { ...hugoRequest, slots: hugoRequest.slots.map((slot) => ({ ...slot, state: 'taken' })) };
    renderPage(() => Response.json([taken]));

    expect(await screen.findByRole('button', { name: /^Valider/ })).toBeDisabled();
    expect(screen.getByRole('button', { name: /^Refuser/ })).toBeEnabled();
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
