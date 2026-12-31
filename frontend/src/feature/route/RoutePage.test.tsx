import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { noAnswer, renderRoutes, stubApi } from '../../test/api';
import type { Appointment } from '../appointment/useAppointments';
import type { MapStop } from './RouteMap';
import { RoutePage } from './RoutePage';
import type { DayRoute } from './useDayRoute';

// Leaflet needs a real layout: the map is replaced by its markers, as buttons.
vi.mock('./RouteMap', () => ({
  RouteMap: ({ stops, onSelect, line }: { stops: MapStop[]; onSelect: (n: number) => void; line?: number[][] }) => (
    <div aria-label="Carte" role="region" data-points={line?.length ?? 0}>
      {stops.map((stop) => (
        <button
          key={stop.number}
          type="button"
          onClick={() => {
            onSelect(stop.number);
          }}
        >
          {`Repère ${stop.label}`}
        </button>
      ))}
    </div>
  ),
}));

function visit(id: string, lastName: string, firstName: string, address: string, startsAt: string): Appointment {
  return {
    id,
    customer: { id: `c-${id}`, firstName, lastName, phone: '06 39 98 00 00', address, hasEmail: true },
    startsAt,
    durationMinutes: 30,
    services: ['chimney-sweeping'],
  };
}

const durand = visit('a1', 'Durand', 'Camille', '12 Rue des Lilas 74000 Annecy', '2026-12-10T08:00:00Z');
const martin = visit('a2', 'Martin', 'Élise', "8 Place de l'Église 74150 Rumilly", '2026-12-10T10:00:00Z');
const home = { latitude: 45.8992, longitude: 6.1294 };
const fullRoute: DayRoute = {
  departure: { address: '20 Rue de la Paix 74000 Annecy', location: home },
  stops: [{ appointment: durand, location: { latitude: 45.92, longitude: 6.14 } }, { appointment: martin }],
  road: {
    meters: 12_400,
    seconds: 1_500,
    line: [
      [6.1294, 45.8992],
      [6.14, 45.92],
      [6.1294, 45.8992],
    ],
  },
};

function renderPage(url = '/rendez-vous/tournee/2026-12-10') {
  return renderRoutes(
    [
      { path: '/rendez-vous/tournee/:day', element: <RoutePage /> },
      { path: '/rendez-vous', element: <h1>Agenda</h1> },
      { path: '/administrateurs', element: <h1>Administrateurs</h1> },
    ],
    url,
  );
}

describe('RoutePage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows that the route is being loaded', async () => {
    stubApi({ 'GET /day-route': noAnswer });
    renderPage();

    expect(await screen.findByTestId('route-loading')).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('Chargement…');
  });

  it('shows the stops of the day in order, between the departure and the return, with the road', async () => {
    const fetchMock = stubApi({ 'GET /day-route': () => Response.json(fullRoute) });
    renderPage();

    expect(
      await screen.findByRole('heading', { name: 'Tournée du jeudi 10 décembre 12 km · 25 min de route' }),
    ).toBeInTheDocument();
    const items = within(screen.getByRole('list')).getAllByRole('listitem');
    expect(items.map((item) => item.textContent)).toEqual([
      '⌂Départ20 Rue de la Paix 74000 Annecy',
      '19 h – 9 h 30Durand CamilleAnnecy',
      '211 h – 11 h 30Martin ÉliseRumillyAdresse introuvable sur la carte',
      '⌂Retour20 Rue de la Paix 74000 Annecy',
    ]);
    expect(screen.getByRole('button', { name: /Martin Élise/ })).toBeDisabled();
    expect(screen.getByRole('region', { name: 'Carte' })).toHaveAttribute('data-points', '3');
    const url = new URL(fetchMock.mock.calls[0]?.[0].url ?? '');
    expect(url.searchParams.get('from')).toBe('2026-12-10T00:00:00+01:00');
    expect(url.searchParams.get('to')).toBe('2026-12-11T00:00:00+01:00');
  });

  it('shows the stop chosen in the list or on the map', async () => {
    stubApi({ 'GET /day-route': () => Response.json(fullRoute) });
    renderPage();
    Element.prototype.scrollIntoView = vi.fn();

    const stop = await screen.findByRole('button', { name: /Durand Camille/, pressed: false });
    await userEvent.click(stop);
    expect(stop).toHaveAttribute('aria-pressed', 'true');
    await userEvent.click(screen.getByRole('button', { name: 'Repère 1 · Durand Camille' }));
    expect(stop).toHaveAttribute('aria-pressed', 'true');
  });

  it('goes to the previous and next days, and back to the week of the day', async () => {
    stubApi({ 'GET /day-route': () => Response.json(fullRoute) });
    const router = renderPage();

    await userEvent.click(await screen.findByRole('button', { name: 'Jour suivant' }));
    expect(router.state.location.pathname).toBe('/rendez-vous/tournee/2026-12-11');
    await userEvent.click(screen.getByRole('button', { name: 'Jour précédent' }));
    await userEvent.click(screen.getByRole('button', { name: 'Jour précédent' }));
    expect(router.state.location.pathname).toBe('/rendez-vous/tournee/2026-12-09');
    await userEvent.click(screen.getByRole('link', { name: '‹ Agenda' }));
    expect(router.state.location.search).toBe('?semaine=2026-12-07');
  });

  it('tells when the day has no appointment, and where to enter the departure address', async () => {
    stubApi({ 'GET /day-route': () => Response.json({ stops: [] }) });
    const router = renderPage();

    expect(await screen.findByText('Aucun rendez-vous ce jour.')).toBeInTheDocument();
    expect(screen.queryByRole('list')).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole('link', { name: 'Administrateurs, Tournée' }));
    expect(router.state.location.pathname).toBe('/administrateurs');
  });

  it('tells when the departure is not found, or the road could not be measured', async () => {
    stubApi({
      'GET /day-route': () =>
        Response.json({ ...fullRoute, departure: { address: 'Lieu-dit inconnu' }, road: undefined }),
    });
    renderPage();

    expect(await screen.findByText('Votre adresse de départ est introuvable sur la carte.')).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('tells when the road could not be measured', async () => {
    stubApi({ 'GET /day-route': () => Response.json({ ...fullRoute, road: undefined }) });
    renderPage();

    expect(await screen.findByRole('alert')).toHaveTextContent("La route n'a pas pu être calculée.");
    expect(screen.getByRole('heading', { name: 'Tournée du jeudi 10 décembre' })).toBeInTheDocument();
  });

  it('tells when the route could not be loaded, or the day does not exist', async () => {
    stubApi({});
    renderPage();
    expect(await screen.findByRole('alert')).toHaveTextContent("La tournée n'a pas pu être chargée.");
  });

  it('tells when the day does not exist', () => {
    stubApi({});
    renderPage('/rendez-vous/tournee/2026-13-45');
    expect(screen.getByRole('alert')).toHaveTextContent("Ce jour n'existe pas.");
  });
});
