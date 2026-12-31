import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { noAnswer, renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import type { Appointment } from '../appointment/useAppointments';
import { defaultPlanningSettings } from '../planning/planningFixtures';
import { defaultWorkingHours } from '../workinghours/workingHoursFixtures';
import { AppointmentRequestsPage } from './AppointmentRequestsPage';
import { hugoAppointment, hugoRequest } from './requestFixtures';
import { RequestCalendarPage } from './RequestCalendarPage';

/** An hour with a customer named after the town, at a time of Paris in January. */
function visit(town: string, day: number, hour: number): Appointment {
  return {
    id: `visit-${town}`,
    customer: {
      id: `customer-${town}`,
      firstName: 'Jules',
      lastName: `Morel ${town}`,
      phone: '06 39 98 00 09',
      address: `1 Rue Haute 74000 ${town}`,
      hasEmail: true,
    },
    startsAt: new Date(Date.UTC(2027, 0, day, hour - 1)).toISOString(),
    durationMinutes: 60,
    services: ['chimney-sweeping'],
  };
}

// Around the second choice of the request, on Wednesday 20 from 10 h to 13 h, and on the day of the third one.
const visits = [visit('Meythet', 20, 8), visit('Seynod', 20, 9), visit('Rumilly', 20, 14), visit('Thônes', 21, 9)];

const road = (customerId: string, meters: number) => Response.json([{ customerId, meters, seconds: meters / 20 }]);

function renderPage(url = `/demandes-de-rendez-vous/${hugoRequest.id}?creneau=2`, overrides: ApiResponses = {}) {
  stubApi({
    'GET /appointment-requests': () => Response.json([hugoRequest]),
    'GET /appointments': (request) => {
      const from = new Date(new URL(request.url).searchParams.get('from') ?? '');
      return Response.json(from.getUTCDate() === 17 ? visits : []);
    },
    'GET /appointments/travels': () =>
      Response.json([
        { appointmentId: 'visit-Meythet', meters: 6000, seconds: 300 },
        { appointmentId: 'visit-Seynod', meters: 15000, seconds: 900 },
      ]),
    'GET /planning-settings': () => Response.json(defaultPlanningSettings),
    'GET /working-hours': () => Response.json(defaultWorkingHours),
    'GET /absences': () => Response.json([]),
    'GET /customers/customer-Seynod/distances': () => road(hugoRequest.customer.id, 7000),
    [`GET /customers/${hugoRequest.customer.id}/distances`]: (request) =>
      road(new URL(request.url).searchParams.get('to') ?? '', 12000),
    ...overrides,
  });
  return renderRoutes(
    [
      { path: '/demandes-de-rendez-vous', element: <AppointmentRequestsPage /> },
      { path: '/demandes-de-rendez-vous/:requestId', element: <RequestCalendarPage /> },
    ],
    url,
  );
}

/** The block of the agenda that holds the text. */
const block = (text: string | RegExp) => screen.getByText(text).parentElement;

describe('RequestCalendarPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the free slots of the request among the appointments, the chosen one selected', async () => {
    renderPage();

    expect(await screen.findByRole('heading', { level: 1, name: 'Demande de Hugo Roux' })).toBeInTheDocument();
    expect(screen.getByText('18–23 janv.')).toBeInTheDocument();
    expect(await screen.findByText('Morel Seynod Jules')).toBeInTheDocument();
    const slots = screen.getAllByRole('button', { name: /Roux Hugo/ });
    expect(slots.map((slot) => slot.getAttribute('aria-pressed'))).toEqual(['true', 'false']);
    expect(slots[0]).toHaveTextContent('10 h – 13 h Roux Hugo Annecy-le-Vieux');
    expect(slots[1]).toHaveTextContent('14 h – 17 h Roux Hugo 3e choix');
    const panel = screen.getByRole('region', { name: 'Demande de rendez-vous' });
    expect(panel).toHaveTextContent('Ramonage, Nettoyage de toit');
    expect(panel).toHaveTextContent('06 39 98 00 04');
    expect(within(panel).getByRole('button', { name: /^Ven\. 29 janv\. · 9 h/ })).toBeDisabled();
  });

  it('gives the road from the appointment before and to the one after, which stand out', async () => {
    renderPage();

    await vi.waitFor(() => {
      expect(block('Morel Seynod Jules')).toHaveTextContent('7 km');
    });
    // The road to the next appointment, not to the slot, would be wrong here.
    expect(block('Morel Seynod Jules')).not.toHaveTextContent('15 km');
    expect(block('Morel Meythet Jules')).toHaveTextContent('6 km');
    await vi.waitFor(() => {
      expect(screen.getByRole('button', { name: /Roux Hugo Annecy-le-Vieux/ })).toHaveTextContent('12 km');
    });
    const near = block('Morel Seynod Jules')?.className;
    expect(block('Morel Rumilly Jules')?.className).toBe(near);
    expect(block('Morel Meythet Jules')?.className).not.toBe(near);
  });

  it('only shows the agenda: no appointment can be opened or added', async () => {
    renderPage();
    await screen.findByText('Morel Seynod Jules');

    expect(screen.queryByRole('button', { name: /Morel/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /^Nouveau rendez-vous/ })).not.toBeInTheDocument();
  });

  it('chooses another slot from the agenda or from the panel, and goes to its week', async () => {
    const free = { ...hugoRequest, slots: hugoRequest.slots.map((slot) => ({ ...slot, state: 'free' })) };
    const router = renderPage(undefined, { 'GET /appointment-requests': () => Response.json([free]) });

    await userEvent.click(await screen.findByRole('button', { name: /Roux Hugo 3e choix/ }));
    expect(router.state.location.search).toBe('?creneau=3');
    expect(await screen.findByRole('button', { name: /Roux Hugo 2e choix/ })).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: /^Ven\. 29 janv\. · 9 h/ }));
    expect(router.state.location.search).toBe('?creneau=1');
    expect(await screen.findByText('25–30 janv.')).toBeInTheDocument();
  });

  it('shows the weeks around, and keeps the slot chosen', async () => {
    const router = renderPage();

    await userEvent.click(await screen.findByRole('button', { name: 'Semaine suivante' }));
    expect(screen.getByText('25–30 janv.')).toBeInTheDocument();
    expect(router.state.location.search).toBe('?creneau=2&semaine=2027-01-25');
    await userEvent.click(screen.getByRole('button', { name: 'Semaine précédente' }));
    expect(screen.getByText('18–23 janv.')).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: /Roux Hugo Annecy-le-Vieux/ })).toBeInTheDocument();
  });

  it('chooses the first free slot when the one asked is taken or unknown', async () => {
    renderPage(`/demandes-de-rendez-vous/${hugoRequest.id}?creneau=1`);

    expect(await screen.findByRole('button', { name: /Roux Hugo Annecy-le-Vieux/ })).toHaveTextContent('10 h – 13 h');
  });

  it('shows the week of the first choice when no slot is free any more', async () => {
    const taken = { ...hugoRequest, slots: hugoRequest.slots.map((slot) => ({ ...slot, state: 'taken' })) };
    renderPage(undefined, { 'GET /appointment-requests': () => Response.json([taken]) });

    expect(await screen.findByText('25–30 janv.')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Roux Hugo/ })).not.toBeInTheDocument();
  });

  it('accepts the slot chosen, then says so once on the page of the requests', async () => {
    const accepted = vi.fn(() => Response.json(hugoAppointment, { status: 201 }));
    const router = renderPage(undefined, {
      [`POST /appointment-requests/${hugoRequest.id}/acceptance`]: accepted,
    });

    await userEvent.click(await screen.findByRole('button', { name: 'Valider le créneau choisi pour Hugo Roux' }));

    expect(await screen.findByRole('heading', { name: /^Demandes de rendez-vous/ })).toBeInTheDocument();
    expect(screen.getByText(/Le rendez-vous de Hugo Roux est créé : jeudi 21 janvier 2027 à 14 h/)).toBeInTheDocument();
    expect(accepted).toHaveBeenCalledTimes(1);
    expect(router.state.location.state).toBeNull();
  });

  it('refuses the request, then says so on the page of the requests', async () => {
    renderPage(undefined, {
      [`POST /appointment-requests/${hugoRequest.id}/refusal`]: () => new Response(null, { status: 204 }),
    });

    await userEvent.click(await screen.findByRole('button', { name: 'Refuser la demande de Hugo Roux' }));

    expect(await screen.findByRole('heading', { name: /^Demandes de rendez-vous/ })).toBeInTheDocument();
    expect(screen.getByText('La demande de Hugo Roux est refusée.')).toBeInTheDocument();
  });

  it('says at the top of the page that the slot is no longer free, and stays there', async () => {
    renderPage(undefined, {
      [`POST /appointment-requests/${hugoRequest.id}/acceptance`]: () =>
        Response.json({ code: 'slot_taken' }, { status: 409 }),
    });

    await userEvent.click(await screen.findByRole('button', { name: /^Valider/ }));

    expect(await screen.findByRole('alert')).toHaveTextContent("Le créneau choisi pour Hugo Roux n'est plus libre");
    expect(screen.getByRole('heading', { name: 'Demande de Hugo Roux' })).toBeInTheDocument();
  });

  it('says that the request no longer waits, with a link back to the others', async () => {
    renderPage('/demandes-de-rendez-vous/unknown');

    expect(await screen.findByRole('alert')).toHaveTextContent("Cette demande n'attend plus de réponse.");
    await userEvent.click(screen.getByRole('link', { name: '‹ Retour aux demandes' }));
    expect(await screen.findByRole('heading', { name: /^Demandes de rendez-vous/ })).toBeInTheDocument();
  });

  it('says that the request is loading', async () => {
    renderPage(undefined, { 'GET /appointment-requests': noAnswer });

    expect(await screen.findByText('Chargement…')).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('says when the appointments cannot be loaded', async () => {
    const failing = () => new Response(null, { status: 500 });
    renderPage(undefined, { 'GET /appointments': failing });
    expect(await screen.findByRole('alert')).toHaveTextContent("Les rendez-vous n'ont pas pu être chargés.");
  });
});
