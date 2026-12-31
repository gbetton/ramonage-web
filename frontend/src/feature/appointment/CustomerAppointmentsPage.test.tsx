import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { camille } from '../customer/customerFixtures';
import { CustomerAppointmentsPage } from './CustomerAppointmentsPage';
import { useDeleteAppointment, type Appointment } from './useAppointments';

const customer = {
  id: camille.id,
  firstName: 'Camille',
  lastName: 'Durand',
  phone: camille.phone,
  address: camille.address,
  hasEmail: true,
};
const upcoming: Appointment = {
  id: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
  customer,
  // Thursday 10 December 2026, 9 h to 10 h in Paris.
  startsAt: '2026-12-10T08:00:00Z',
  durationMinutes: 60,
  services: ['chimney-sweeping'],
};
const past: Appointment = {
  id: 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb',
  customer,
  // Tuesday 18 November 2025, 10 h to 11 h 30 in Paris.
  startsAt: '2025-11-18T09:00:00Z',
  durationMinutes: 90,
  services: ['chimney-sweeping'],
  notes: 'Suie abondante.\nPrévoir un hérisson neuf.',
};

const path = `/clients/${camille.id}/rendez-vous`;

/** Deletes the upcoming appointment, as the agenda does. */
function DeleteUpcoming() {
  const deleteAppointment = useDeleteAppointment();
  return (
    <button
      type="button"
      onClick={() => {
        deleteAppointment.mutate(upcoming.id);
      }}
    >
      Supprimer le prochain
    </button>
  );
}

function renderPage() {
  return renderRoutes(
    [
      {
        path: '/clients/:customerId/rendez-vous',
        element: (
          <>
            <CustomerAppointmentsPage />
            <DeleteUpcoming />
          </>
        ),
      },
      { path: '/clients/:customerId', element: <h1>Fiche du client</h1> },
      { path: '/rendez-vous', element: <h1>Agenda</h1> },
    ],
    path,
  );
}

/** A back end with Camille and her appointments; the list follows the deletions. */
function stubHistory(initial: Appointment[], overrides: ApiResponses = {}) {
  let appointments = initial;
  return stubApi({
    [`GET /customers/${camille.id}`]: () => Response.json(camille),
    [`GET /customers/${camille.id}/appointments`]: () => Response.json(appointments),
    [`DELETE /appointments/${upcoming.id}`]: () => {
      appointments = appointments.filter((appointment) => appointment.id !== upcoming.id);
      return new Response(null, { status: 204 });
    },
    ...overrides,
  });
}

describe('CustomerAppointmentsPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('lists the appointments of the customer, the most recent first, with their times and notes', async () => {
    stubHistory([upcoming, past]);
    renderPage();

    expect(await screen.findByRole('heading', { name: /^Rendez-vous de Camille Durand/ })).toHaveTextContent('2');
    const rows = screen.getAllByRole('row');
    expect(rows).toHaveLength(3);
    expect(rows[1]).toHaveTextContent('jeu. 10 déc. 2026');
    expect(rows[1]).toHaveTextContent('9 h – 10 h');
    expect(rows[2]).toHaveTextContent('mar. 18 nov. 2025');
    expect(rows[2]).toHaveTextContent('10 h – 11 h 30');
    expect(rows[2]).toHaveTextContent('Suie abondante. Prévoir un hérisson neuf.');
  });

  it('opens an appointment in the agenda', async () => {
    stubHistory([upcoming, past]);
    const router = renderPage();

    await userEvent.click(await screen.findByRole('link', { name: 'mar. 18 nov. 2025' }));

    expect(router.state.location.pathname).toBe('/rendez-vous');
    expect(router.state.location.search).toBe(`?semaine=2025-11-17&rdv=${past.id}`);
  });

  it('goes back to the customer', async () => {
    stubHistory([]);
    const router = renderPage();

    await userEvent.click(screen.getByRole('link', { name: '‹ Retour au client' }));

    expect(router.state.location.pathname).toBe(`/clients/${camille.id}`);
  });

  it('follows the changes of the appointments', async () => {
    stubHistory([upcoming, past]);
    renderPage();
    await screen.findByRole('link', { name: 'jeu. 10 déc. 2026' });

    await userEvent.click(screen.getByRole('button', { name: 'Supprimer le prochain' }));

    await vi.waitFor(() => {
      expect(screen.queryByRole('link', { name: 'jeu. 10 déc. 2026' })).not.toBeInTheDocument();
    });
    expect(screen.getAllByRole('row')).toHaveLength(2);
  });

  it('shows no table while the appointments are loading', async () => {
    let answer: (response: Response) => void = () => undefined;
    stubHistory([], {
      [`GET /customers/${camille.id}/appointments`]: () =>
        new Promise<Response>((resolve) => {
          answer = resolve;
        }),
    });
    renderPage();

    await screen.findByRole('heading', { name: /^Rendez-vous de Camille Durand/ });
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
    expect(screen.queryByText('Aucun rendez-vous pour ce client.')).not.toBeInTheDocument();
    answer(Response.json([past]));
    expect(await screen.findByRole('table')).toBeInTheDocument();
  });

  it('tells when the customer has no appointment', async () => {
    stubHistory([]);
    renderPage();

    expect(await screen.findByText('Aucun rendez-vous pour ce client.')).toBeInTheDocument();
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
    expect(screen.getByRole('heading', { name: /^Rendez-vous de Camille Durand/ })).toHaveTextContent('0');
  });

  it('tells when the customer does not exist, or the appointments could not be loaded', async () => {
    stubHistory([], {
      [`GET /customers/${camille.id}`]: () => new Response(null, { status: 404 }),
      [`GET /customers/${camille.id}/appointments`]: () => new Response(null, { status: 404 }),
    });
    renderPage();

    expect(await screen.findByRole('alert')).toHaveTextContent("Ce client n'existe pas ou a été supprimé.");
    expect(screen.getByRole('heading', { name: 'Rendez-vous du client' })).toBeInTheDocument();
  });

  it('tells when the appointments could not be loaded', async () => {
    stubHistory([], { [`GET /customers/${camille.id}/appointments`]: () => new Response(null, { status: 500 }) });
    renderPage();

    expect(await screen.findByRole('alert')).toHaveTextContent("Les rendez-vous n'ont pas pu être chargés.");
    expect(within(screen.getByRole('heading', { level: 1 })).queryByText('0')).not.toBeInTheDocument();
  });
});
