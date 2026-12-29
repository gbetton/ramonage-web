import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import { RequireCustomerAccount } from '../auth/RequireCustomerAccount';
import { AppointmentRequestPage } from './AppointmentRequestPage';
import { spaceCustomer, waitingRequest } from './customerSpaceFixtures';
import { CustomerSpacePage } from './CustomerSpacePage';

/** From Friday 29 January to Tuesday 2 February 2027: only Saturday 30 and Monday 1 have free slots. */
const days = [
  { date: '2027-01-29', starts: [] },
  { date: '2027-01-30', starts: ['2027-01-30T07:00:00Z', '2027-01-30T07:30:00Z'] },
  { date: '2027-01-31', starts: [] },
  { date: '2027-02-01', starts: ['2027-02-01T13:00:00Z'] },
  { date: '2027-02-02', starts: [] },
];

function renderPage(responses: ApiResponses = {}) {
  const fetchMock = stubApi({
    'GET /session': () => Response.json({ signedInAs: 'customer', publicSiteOpen: true, customerAccountOpen: true }),
    'GET /customer-space/me': () => Response.json(spaceCustomer),
    'GET /customer-space/free-slots': () => Response.json(days),
    ...responses,
  });
  const router = renderRoutes(
    [
      {
        path: '/espace-client/rendez-vous',
        element: (
          <RequireCustomerAccount homePath="/">
            <AppointmentRequestPage />
          </RequireCustomerAccount>
        ),
      },
      { path: '/espace-client', element: <CustomerSpacePage /> },
      { path: '/espace-client/connexion', element: <p>Connexion</p> },
    ],
    '/espace-client/rendez-vous',
  );
  return { fetchMock, router };
}

const choose = async (service: string) => userEvent.click(await screen.findByRole('checkbox', { name: service }));
const pick = async (time: string) => userEvent.click(await screen.findByRole('button', { name: time }));
const send = () => screen.getByRole('button', { name: 'Envoyer la demande' });
/** The services of each request for the free slots. */
const asked = (fetchMock: ReturnType<typeof stubApi>) =>
  fetchMock.mock.calls
    .map(([request]) => new URL(request.url))
    .filter((url) => url.pathname === '/api/customer-space/free-slots')
    .map((url) => url.searchParams.getAll('services'));

describe('AppointmentRequestPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.unstubAllEnvs();
  });

  it('asks for the services first, then shows the free slots for them, from the first day that has one', async () => {
    const { fetchMock } = renderPage();

    expect(await screen.findByRole('heading', { name: 'Demander un rendez-vous' })).toBeInTheDocument();
    expect(screen.queryByRole('group', { name: 'Quel jour ?' })).not.toBeInTheDocument();
    expect(asked(fetchMock)).toEqual([]);

    await choose('Ramonage');
    expect(await screen.findByRole('heading', { name: 'Samedi 30 janvier' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '8 h' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '8 h 30' })).toBeInTheDocument();
    await choose('Nettoyage de toit');
    await vi.waitFor(() => {
      expect(asked(fetchMock)).toEqual([['chimney-sweeping'], ['chimney-sweeping', 'roof-cleaning']]);
    });
  });

  it('gives the times in France, whatever the time zone of the browser', async () => {
    vi.stubEnv('TZ', 'America/New_York');
    renderPage();
    await choose('Ramonage');

    await pick('8 h 30');

    expect(screen.getByText('Samedi 30 janvier 2027 à 8 h 30')).toBeInTheDocument();
  });

  it('says that a day has no free slot, and keeps to the months that can be asked for', async () => {
    renderPage();
    await choose('Ramonage');

    const calendar = await screen.findByRole('group', { name: 'Quel jour ?' });
    expect(within(calendar).getByRole('button', { name: 'Mois précédent' })).toBeDisabled();
    expect(within(calendar).getByRole('button', { name: 'jeudi 28 janvier 2027' })).toBeDisabled();
    await userEvent.click(
      within(calendar).getByRole('button', { name: 'vendredi 29 janvier 2027 : aucun créneau libre' }),
    );
    expect(screen.getByText('Aucun créneau libre ce jour-là.')).toBeInTheDocument();
    expect(send()).toBeDisabled();

    await userEvent.click(within(calendar).getByRole('button', { name: 'Mois suivant' }));
    expect(within(calendar).getByRole('button', { name: 'Mois suivant' })).toBeDisabled();
    await userEvent.click(within(calendar).getByRole('button', { name: 'lundi 1 février 2027' }));
    expect(screen.getByRole('heading', { name: 'Lundi 1 février' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '14 h' })).toBeInTheDocument();
  });

  it('sums the request up, sends it, and comes back to the space, which says that it is sent', async () => {
    let sent: unknown;
    const { router } = renderPage({
      'POST /customer-space/appointment-request': async (request) => {
        sent = await request.json();
        return Response.json({ ...spaceCustomer, appointmentRequest: waitingRequest }, { status: 201 });
      },
    });
    await choose('Ramonage');
    const summary = await screen.findByRole('region', { name: 'Votre demande' });
    expect(summary).toHaveTextContent('PrestationRamonageCréneauÀ choisir ci-dessus');

    await pick('8 h 30');
    expect(summary).toHaveTextContent('CréneauSamedi 30 janvier 2027 à 8 h 30');
    expect(summary).toHaveTextContent('Le ramoneur doit encore confirmer ce rendez-vous.');
    await userEvent.click(send());

    expect(await screen.findByText('Votre demande est envoyée.')).toHaveAttribute('role', 'status');
    expect(router.state.location.pathname).toBe('/espace-client');
    // Nothing left in the history of the browser, which would say it again each time the page is loaded.
    expect(router.state.location.state).toBeNull();
    expect(sent).toEqual({ services: ['chimney-sweeping'], slots: ['2027-01-30T07:30:00Z'] });
  });

  it('says that the slot was taken meanwhile, with the slots up to date', async () => {
    let taken = false;
    renderPage({
      'GET /customer-space/free-slots': () =>
        Response.json(taken ? [{ date: '2027-01-30', starts: ['2027-01-30T07:00:00Z'] }] : days),
      'POST /customer-space/appointment-request': () => {
        taken = true;
        return Response.json({ code: 'slot_taken' }, { status: 409 });
      },
    });
    await choose('Ramonage');
    await pick('8 h 30');
    await userEvent.click(send());

    expect(await screen.findByRole('alert')).toHaveTextContent("Ce créneau vient d'être pris.");
    expect(screen.queryByRole('button', { name: '8 h 30' })).not.toBeInTheDocument();
    expect(send()).toBeDisabled();
    await pick('8 h');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    expect(send()).toBeEnabled();
  });

  it('comes back to the space when a request already waits, sent from here or from elsewhere', async () => {
    let waiting = false;
    const { router } = renderPage({
      'GET /customer-space/me': () =>
        Response.json(waiting ? { ...spaceCustomer, appointmentRequest: waitingRequest } : spaceCustomer),
      'POST /customer-space/appointment-request': () => {
        waiting = true;
        return Response.json({ code: 'request_waiting' }, { status: 409 });
      },
    });
    await choose('Ramonage');
    await pick('8 h');
    await userEvent.click(send());

    expect(await screen.findByRole('region', { name: 'Demande de rendez-vous' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/espace-client');
    expect(screen.queryByText('Votre demande est envoyée.')).not.toBeInTheDocument();
  });

  it('starts from the services of a refused request', async () => {
    renderPage({
      'GET /customer-space/me': () =>
        Response.json({ ...spaceCustomer, appointmentRequest: { ...waitingRequest, state: 'refused' } }),
    });

    expect(await screen.findByRole('checkbox', { name: 'Nettoyage de toit' })).toBeChecked();
    expect(await screen.findByRole('button', { name: '8 h' })).toBeInTheDocument();
  });

  it('tells when the slots could not be loaded, and loads them again', async () => {
    let answers = 0;
    renderPage({
      'GET /customer-space/free-slots': () => {
        answers += 1;
        return answers === 1 ? new Response(null, { status: 500 }) : Response.json(days);
      },
    });
    await choose('Ramonage');

    expect(await screen.findByRole('alert')).toHaveTextContent("Les créneaux libres n'ont pas pu être chargés.");
    await userEvent.click(screen.getByRole('button', { name: 'Réessayer' }));
    expect(await screen.findByRole('button', { name: '8 h' })).toBeInTheDocument();
  });

  it('tells when no slot is free, and when the request could not be sent', async () => {
    renderPage({
      'GET /customer-space/free-slots': (request) =>
        Response.json(new URL(request.url).searchParams.getAll('services').length === 2 ? [days[0]] : days),
      'POST /customer-space/appointment-request': () => new Response(null, { status: 500 }),
    });
    await choose('Ramonage');
    await pick('8 h');
    await userEvent.click(send());
    expect(await screen.findByRole('alert')).toHaveTextContent("La demande n'a pas pu être envoyée. Réessayez.");
    expect(send()).toBeEnabled();

    await choose('Nettoyage de toit');
    expect(await screen.findByText(/Aucun créneau n'est libre dans les trois prochains mois/)).toBeInTheDocument();
  });

  it('leads to the sign-in once the session has ended', async () => {
    let ended = false;
    renderPage({
      'GET /session': () =>
        Response.json({ signedInAs: ended ? 'nobody' : 'customer', publicSiteOpen: true, customerAccountOpen: true }),
      'GET /customer-space/free-slots': () => {
        ended = true;
        return new Response(null, { status: 401 });
      },
    });
    await choose('Ramonage');

    expect(await screen.findByText('Connexion')).toBeInTheDocument();
  });
});
