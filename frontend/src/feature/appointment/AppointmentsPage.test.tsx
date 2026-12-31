import { act, fireEvent, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { noAnswer, renderRoutes, stubApi, type ApiResponses } from '../../test/api';
import type { Customer } from '../customer/useCustomers';
import { AppointmentsPage } from './AppointmentsPage';
import hidden from '../../ui/VisuallyHidden.module.css';
import styles from './AppointmentsPage.module.css';
import type { Appointment, AppointmentDetails } from './useAppointments';
import { camille } from '../customer/customerFixtures';
import { defaultWorkingHours } from '../workinghours/workingHoursFixtures';
import { customerReads } from '../customer/testing';

const paul: Customer = {
  ...camille,
  id: '22222222-2222-4222-8222-222222222222',
  firstName: 'Paul',
  lastName: 'Lefèvre',
  phone: '04 50 11 22 33',
  address: '3 Chemin du Lac 74600 Seynod',
};

const camilleVisit: Appointment = {
  id: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
  customer: {
    id: camille.id,
    firstName: 'Camille',
    lastName: 'Durand',
    phone: camille.phone,
    address: camille.address,
    hasEmail: true,
  },
  // Monday 7 December, 9 h to 10 h in Paris.
  startsAt: '2026-12-07T08:00:00Z',
  durationMinutes: 60,
  services: ['chimney-sweeping'],
};
const paulVisit: Appointment = {
  id: 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb',
  customer: {
    id: paul.id,
    firstName: 'Paul',
    lastName: 'Lefèvre',
    phone: paul.phone,
    address: paul.address,
    hasEmail: true,
  },
  // Tuesday 8 December, 14 h to 15 h 30 in Paris.
  startsAt: '2026-12-08T13:00:00Z',
  durationMinutes: 90,
  services: ['chimney-sweeping'],
  notes: 'Chaudière à mazout, prévoir le hérisson de 150.',
};

const withoutEmail: Appointment = { ...paulVisit, customer: { ...paulVisit.customer, hasEmail: false } };

/** Saves the changes of the appointment of Paul. */
const savingPaulVisit: ApiResponses = {
  [`PUT /appointments/${paulVisit.id}`]: async (request) =>
    Response.json({ ...paulVisit, ...((await request.clone().json()) as AppointmentDetails) }),
};

/** A back end with the given appointments, whatever the week asked; the list follows the changes. */
function stubAgenda(initial: Appointment[], overrides: ApiResponses = {}) {
  let appointments = initial;
  return stubApi({
    'GET /appointments': () => Response.json(appointments),
    ...customerReads(() => [camille, paul], [camille, paul]),
    'GET /working-hours': () => Response.json(defaultWorkingHours),
    'POST /appointments': async (request) => {
      const details = (await request.clone().json()) as AppointmentDetails;
      const created: Appointment = { ...camilleVisit, id: 'cccccccc-cccc-4ccc-8ccc-cccccccccccc', ...details };
      appointments = [...appointments, created];
      return Response.json(created, { status: 201 });
    },
    [`DELETE /appointments/${paulVisit.id}`]: () => {
      appointments = appointments.filter((appointment) => appointment.id !== paulVisit.id);
      return new Response(null, { status: 204 });
    },
    ...overrides,
  });
}

function renderPage(url = '/rendez-vous') {
  return renderRoutes(
    [
      { path: '/rendez-vous', element: <AppointmentsPage /> },
      { path: '/clients/:customerId', element: <h1>Page du client</h1> },
    ],
    url,
  );
}

describe('AppointmentsPage', () => {
  beforeEach(() => {
    // Tuesday 8 December 2026, 10 h in Paris; only the date is faked, so that the timers of the tests still run.
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date('2026-12-08T09:00:00Z'));
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('shows that the week is being loaded', async () => {
    stubAgenda([], { 'GET /appointments': noAnswer });
    renderPage();

    expect(await screen.findAllByTestId('appointment-loading')).not.toHaveLength(0);
    expect(screen.getByRole('status')).toHaveTextContent('Chargement…');
  });

  it('shows no outline once the week is loaded, even without an appointment', async () => {
    stubAgenda([]);
    renderPage();

    await vi.waitFor(() => {
      expect(screen.getByRole('status')).toBeEmptyDOMElement();
    });
    expect(screen.queryByTestId('appointment-loading')).not.toBeInTheDocument();
  });

  it('shows the working hours, with the break shaded in every day', async () => {
    stubAgenda([], {
      'GET /working-hours': () =>
        Response.json({ morning: { start: '07:30', end: '12:00' }, afternoon: { start: '13:30', end: '17:00' } }),
    });
    renderPage();

    expect(await screen.findByText('7 h')).toBeInTheDocument();
    expect(screen.getByText('16 h')).toBeInTheDocument();
    expect(screen.queryByText('17 h')).not.toBeInTheDocument();
    const pauses = screen.getAllByTestId('pause');
    expect(pauses).toHaveLength(6);
    // From 12 h to 13 h 30, on a grid that starts at 7 h, 104 px per hour.
    expect(pauses[0]).toHaveStyle({ top: '520px', height: '156px' });
  });

  it('shows the absences of the week as gray bands, and keeps their half hours bookable', async () => {
    const fetchMock = stubAgenda([], {
      'GET /absences': () =>
        Response.json([
          { id: 'ab1', date: '2026-12-09', text: 'Congés' },
          { id: 'ab2', date: '2026-12-10', start: '10:00', end: '11:00', text: 'Formation' },
          { id: 'ab3', date: '2026-12-11', start: '14:00', end: '15:00' },
        ]),
    });
    renderPage();

    expect(await screen.findByText('Formation')).toBeInTheDocument();
    const bands = screen.getAllByTestId('absence');
    expect(bands).toHaveLength(3);
    // A whole day takes the whole column, from 8 h to 18 h, 104 px per hour.
    expect(bands[0]).toHaveTextContent('Congés');
    expect(bands[0]).toHaveStyle({ top: '0px', height: '1040px' });
    expect(bands[1]).toHaveStyle({ top: '208px', height: '104px' });
    // Without a text, the band is empty.
    expect(bands[2]).toHaveTextContent('');
    expect(
      screen.getByRole('button', { name: 'Nouveau rendez-vous le jeudi 10 décembre 2026 à 10 h 30' }),
    ).toBeInTheDocument();
    const request = fetchMock.mock.calls.find(([call]) => new URL(call.url).pathname === '/api/absences')?.[0];
    const url = new URL(request?.url ?? '');
    expect(url.searchParams.get('from')).toBe('2026-12-07');
    expect(url.searchParams.get('to')).toBe('2026-12-14');
  });

  it('shows the appointments of the current week on their days and hours', async () => {
    const fetchMock = stubAgenda([camilleVisit, paulVisit]);
    renderPage();

    expect(screen.getByRole('heading', { name: 'Rendez-vous' })).toBeInTheDocument();
    expect(screen.getByText('7–12 déc.')).toBeInTheDocument();
    const camilleBlock = await screen.findByRole('button', { name: /Durand Camille/ });
    // The place of the block shows its times, which are only read out.
    expect(camilleBlock).toHaveAccessibleName('9 h – 10 h Durand Camille Annecy');
    expect(within(camilleBlock).getByText('9 h – 10 h')).toHaveClass(hidden.visuallyHidden);
    expect(camilleBlock).toHaveTextContent('Annecy');
    expect(screen.getByRole('button', { name: /Lefèvre Paul/ })).toHaveTextContent('14 h – 15 h 30');
    expect(screen.getByText('sam.')).toBeInTheDocument();
    expect(screen.queryByText('dim.')).not.toBeInTheDocument();
    const url = new URL(fetchMock.mock.calls[0]?.[0].url ?? '');
    expect(url.searchParams.get('from')).toBe('2026-12-07T00:00:00+01:00');
    expect(url.searchParams.get('to')).toBe('2026-12-14T00:00:00+01:00');
  });

  it('shows the distance to the next appointment of the day after the town, as the planning settings say', async () => {
    stubAgenda([camilleVisit, paulVisit], {
      'GET /appointments/travels': () =>
        Response.json([{ appointmentId: camilleVisit.id, meters: 12_400, seconds: 1080 }]),
      'GET /planning-settings': () => Response.json({ travel: 'distance' }),
    });
    renderPage();

    const camilleBlock = await screen.findByRole('button', { name: /12 km jusqu'au rendez-vous suivant/ });
    expect(camilleBlock).toHaveTextContent('Annecy · 12 km ↓');
    expect(screen.getByRole('button', { name: /Lefèvre Paul/ })).not.toHaveTextContent('↓');
  });

  it('shows the driving time to the next appointment when the planning settings ask for it', async () => {
    stubAgenda([camilleVisit, paulVisit], {
      'GET /appointments/travels': () =>
        Response.json([{ appointmentId: camilleVisit.id, meters: 12_400, seconds: 1080 }]),
      'GET /planning-settings': () => Response.json({ travel: 'time' }),
    });
    renderPage();

    const camilleBlock = await screen.findByRole('button', { name: /18 min jusqu'au rendez-vous suivant/ });
    expect(camilleBlock).toHaveTextContent('Annecy · 18 min ↓');
  });

  it('shows no road when the roads could not be loaded', async () => {
    stubAgenda([camilleVisit, paulVisit], { 'GET /planning-settings': () => Response.json({ travel: 'distance' }) });
    renderPage();

    expect(await screen.findByRole('button', { name: /Durand Camille/ })).not.toHaveTextContent('↓');
  });

  it('links each day with appointments to its route', async () => {
    stubAgenda([camilleVisit, paulVisit]);
    const router = renderRoutes(
      [
        { path: '/rendez-vous', element: <AppointmentsPage /> },
        { path: '/rendez-vous/tournee/:day', element: <h1>Tournée</h1> },
      ],
      '/rendez-vous?semaine=2026-12-07',
    );

    const monday = await screen.findByRole('link', { name: 'Voir la tournée du lundi 7 décembre 2026' });
    expect(screen.getByRole('link', { name: 'Voir la tournée du mardi 8 décembre 2026' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /mercredi 9 décembre/ })).not.toBeInTheDocument();
    await userEvent.click(monday);

    expect(router.state.location.pathname).toBe('/rendez-vous/tournee/2026-12-07');
  });

  it('shows the appointment clicked next to the agenda, and keeps it in the address', async () => {
    stubAgenda([camilleVisit, paulVisit]);
    const router = renderPage();

    await userEvent.click(await screen.findByRole('button', { name: /Lefèvre Paul/ }));

    const details = screen.getByRole('region', { name: 'Paul Lefèvre' });
    expect(details).toHaveTextContent('Mardi 8 décembre · 14 h – 15 h 30');
    expect(details).toHaveTextContent('1 h 30');
    expect(details).toHaveTextContent('PrestationsRamonage');
    expect(details).toHaveTextContent('04 50 11 22 33');
    expect(details).toHaveTextContent('3 Chemin du Lac 74600 Seynod');
    expect(details).toHaveTextContent('Chaudière à mazout, prévoir le hérisson de 150.');
    expect(screen.getByRole('button', { name: /Lefèvre Paul/ })).toHaveAttribute('aria-pressed', 'true');
    expect(router.state.location.search).toBe(`?semaine=2026-12-07&rdv=${paulVisit.id}`);

    await userEvent.click(within(details).getByRole('link', { name: 'Paul Lefèvre' }));
    expect(await screen.findByRole('heading', { name: 'Page du client' })).toBeInTheDocument();
  });

  it('closes the details with the button beside the name, and stays on the week and the day chosen', async () => {
    stubAgenda([camilleVisit, paulVisit]);
    const router = renderPage(`/rendez-vous?semaine=2026-12-07&jour=2026-12-10&rdv=${paulVisit.id}`);

    const details = await screen.findByRole('region', { name: 'Paul Lefèvre' });
    await userEvent.click(within(details).getByRole('button', { name: 'Fermer le rendez-vous de Paul Lefèvre' }));

    expect(screen.queryByRole('region')).not.toBeInTheDocument();
    expect(router.state.location.search).toBe('?semaine=2026-12-07&jour=2026-12-10');
    expect(screen.getByRole('button', { name: /Lefèvre Paul/ })).toHaveAttribute('aria-pressed', 'false');
  });

  it('changes week, and comes back to the current one', async () => {
    stubAgenda([]);
    const router = renderPage();

    await userEvent.click(screen.getByRole('button', { name: 'Semaine suivante' }));
    expect(screen.getByText('14–19 déc.')).toBeInTheDocument();
    expect(router.state.location.search).toBe('?semaine=2026-12-14');

    await userEvent.click(screen.getByRole('button', { name: 'Semaine précédente' }));
    await userEvent.click(screen.getByRole('button', { name: 'Semaine précédente' }));
    expect(screen.getByText('30 nov. – 5 déc.')).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: "Aujourd'hui" }));
    expect(screen.getByText('7–12 déc.')).toBeInTheDocument();
    expect(router.state.location.search).toBe('');
  });

  it('goes to the week of a day chosen in the calendar, with that day circled until the week changes', async () => {
    stubAgenda([paulVisit]);
    const router = renderPage();

    await userEvent.click(screen.getByRole('button', { name: '7–12 déc.' }));
    await userEvent.click(screen.getByRole('button', { name: 'jeudi 17 décembre 2026' }));

    expect(screen.getByRole('button', { name: '14–19 déc.' })).toHaveFocus();
    expect(router.state.location.search).toBe('?semaine=2026-12-14&jour=2026-12-17');
    expect(screen.getByText('17')).toHaveClass(styles.activeNumber);

    // Selecting an appointment keeps the day chosen.
    await userEvent.click(screen.getByRole('button', { name: 'Semaine précédente' }));
    expect(router.state.location.search).toBe('?semaine=2026-12-07');
    expect(document.querySelector(`.${styles.activeNumber}`)).toBeNull();
    await userEvent.click(await screen.findByRole('button', { name: /Lefèvre Paul/ }));
    expect(router.state.location.search).toBe(`?semaine=2026-12-07&rdv=${paulVisit.id}`);
  });

  it('keeps the day chosen when an appointment is selected, and offers it for a new appointment', async () => {
    stubAgenda([paulVisit]);
    const router = renderPage('/rendez-vous?semaine=2026-12-07&jour=2026-12-10');

    await userEvent.click(await screen.findByRole('button', { name: /Lefèvre Paul/ }));
    expect(router.state.location.search).toBe(`?semaine=2026-12-07&jour=2026-12-10&rdv=${paulVisit.id}`);

    await userEvent.click(screen.getByRole('button', { name: '+ Nouveau rendez-vous' }));
    expect(await screen.findByRole('button', { name: /jeudi 10 décembre 2026/, pressed: true })).toBeInTheDocument();
  });

  it('marks today, and ignores a day chosen outside the week shown', async () => {
    stubAgenda([]);
    renderPage('/rendez-vous?semaine=2026-12-07&jour=2026-12-17');

    expect(await screen.findByText('8 h')).toBeInTheDocument();
    expect(document.querySelector('[aria-current="date"]')).toHaveTextContent('mar. 8');
    expect(document.querySelector(`.${styles.activeNumber}`)).toBeNull();
  });

  it('ignores a Sunday chosen, and opens the calendar on the Monday of the week', async () => {
    stubAgenda([]);
    renderPage('/rendez-vous?semaine=2026-12-07&jour=2026-12-13');

    expect(await screen.findByText('8 h')).toBeInTheDocument();
    expect(document.querySelector(`.${styles.activeNumber}`)).toBeNull();
    await userEvent.click(screen.getByRole('button', { name: '7–12 déc.' }));
    expect(screen.getByRole('button', { name: 'lundi 7 décembre 2026' })).toHaveFocus();
  });

  it('opens the week of the address, with Sunday when an appointment is that day', async () => {
    stubAgenda([{ ...camilleVisit, startsAt: '2026-12-20T09:00:00Z' }]);
    renderPage('/rendez-vous?semaine=2026-12-16');

    expect(await screen.findByText('dim.')).toBeInTheDocument();
    expect(screen.getByText('14–20 déc.')).toBeInTheDocument();
  });

  it('tells when the appointments could not be loaded', async () => {
    stubAgenda([], { 'GET /appointments': () => new Response(null, { status: 500 }) });
    renderPage();

    expect(await screen.findByRole('alert')).toHaveTextContent("Les rendez-vous n'ont pas pu être chargés.");
  });

  it('adds an appointment with a customer found by name, and selects it', async () => {
    const fetchMock = stubAgenda([]);
    const router = renderPage();

    await userEvent.click(screen.getByRole('button', { name: '+ Nouveau rendez-vous' }));
    const dialog = screen.getByRole('dialog', { name: 'Nouveau rendez-vous' });
    expect(within(dialog).getByRole('button', { name: /^mardi 8 décembre 2026/, pressed: true })).toBeInTheDocument();
    await userEvent.type(within(dialog).getByRole('combobox', { name: 'Client *' }), 'durand');
    await userEvent.click(await within(dialog).findByRole('option', { name: /Durand Camille/ }));
    expect(within(dialog).getByRole('combobox', { name: 'Client *' })).toHaveValue('Durand Camille - Annecy');
    await userEvent.selectOptions(within(dialog).getByRole('combobox', { name: 'Début *' }), '09:30');
    expect(within(dialog).getByRole('combobox', { name: 'Fin *' })).toHaveValue('10:30');
    expect(dialog).toHaveTextContent('Durée : 1 h');
    await userEvent.type(within(dialog).getByLabelText('Notes'), 'Chien.');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByRole('region', { name: 'Camille Durand' })).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    const post = fetchMock.mock.calls.find(([request]) => request.method === 'POST')?.[0];
    expect(await post?.json()).toEqual({
      customerId: camille.id,
      startsAt: '2026-12-08T08:30:00.000Z',
      durationMinutes: 60,
      services: ['chimney-sweeping'],
      notes: 'Chien.',
    });
    expect(router.state.location.search).toBe('?semaine=2026-12-07&rdv=cccccccc-cccc-4ccc-8ccc-cccccccccccc');
  });

  it('adds an appointment of 30 minutes on the free half hour of the grid clicked', async () => {
    const fetchMock = stubAgenda([camilleVisit]);
    renderPage();

    await screen.findByRole('button', { name: /Durand Camille/ });
    // Camille's appointment takes 9 h to 10 h on Monday: no free half hour there.
    expect(
      screen.queryByRole('button', { name: 'Nouveau rendez-vous le lundi 7 décembre 2026 à 9 h 30' }),
    ).not.toBeInTheDocument();
    // The break and the past can be chosen too.
    expect(
      screen.getByRole('button', { name: 'Nouveau rendez-vous le lundi 7 décembre 2026 à 12 h' }),
    ).toBeInTheDocument();
    await userEvent.click(
      screen.getByRole('button', { name: 'Nouveau rendez-vous le jeudi 10 décembre 2026 à 14 h 30' }),
    );
    const dialog = screen.getByRole('dialog', { name: 'Nouveau rendez-vous' });
    expect(within(dialog).getByRole('button', { name: /^jeudi 10 décembre 2026/, pressed: true })).toBeInTheDocument();
    expect(within(dialog).getByRole('combobox', { name: 'Début *' })).toHaveValue('14:30');
    expect(within(dialog).getByRole('combobox', { name: 'Fin *' })).toHaveValue('15:00');
    await userEvent.type(within(dialog).getByRole('combobox', { name: 'Client *' }), 'durand');
    await userEvent.click(await within(dialog).findByRole('option', { name: /Durand Camille/ }));
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    expect(await screen.findByRole('region', { name: 'Camille Durand' })).toBeInTheDocument();
    const post = fetchMock.mock.calls.find(([request]) => request.method === 'POST')?.[0];
    expect(await post?.json()).toMatchObject({ startsAt: '2026-12-10T13:30:00.000Z', durationMinutes: 30 });
  });

  it('chooses the duration by holding the pointer down over the next free half hours, up to an appointment', async () => {
    stubAgenda([camilleVisit]);
    renderPage();
    const user = userEvent.setup();
    const slot = (time: string) =>
      screen.getByRole('button', { name: `Nouveau rendez-vous le lundi 7 décembre 2026 à ${time}` });

    await screen.findByRole('button', { name: /Durand Camille/ });
    await user.pointer([
      { keys: '[MouseLeft>]', target: slot('10 h') },
      { target: slot('10 h 30') },
      { target: slot('11 h 30') },
    ]);
    expect(screen.getByTestId('selection')).toHaveStyle({ top: '208px', height: '208px' });
    // Back above the start, over Camille's appointment from 9 h to 10 h: the choice stays where it was.
    await user.pointer({ target: slot('8 h 30') });
    await user.pointer({ keys: '[/MouseLeft]', target: slot('8 h 30') });

    const dialog = screen.getByRole('dialog', { name: 'Nouveau rendez-vous' });
    expect(within(dialog).getByRole('combobox', { name: 'Début *' })).toHaveValue('10:00');
    expect(within(dialog).getByRole('combobox', { name: 'Fin *' })).toHaveValue('12:00');
    expect(screen.queryByTestId('selection')).not.toBeInTheDocument();
  });

  it('chooses nothing when the browser takes the gesture over, such as a touch that scrolls', async () => {
    stubAgenda([]);
    renderPage();

    const slot = await screen.findByRole('button', { name: 'Nouveau rendez-vous le lundi 7 décembre 2026 à 10 h' });
    fireEvent.pointerDown(slot, { button: 0, pointerId: 1 });
    expect(screen.getByTestId('selection')).toBeInTheDocument();
    fireEvent.pointerCancel(window, { pointerId: 1 });
    fireEvent.pointerUp(window, { pointerId: 1 });

    expect(screen.queryByTestId('selection')).not.toBeInTheDocument();
    expect(screen.queryByRole('dialog', { name: 'Nouveau rendez-vous' })).not.toBeInTheDocument();
  });

  it('changes the appointment selected', async () => {
    const fetchMock = stubAgenda([paulVisit], savingPaulVisit);
    renderPage(`/rendez-vous?semaine=2026-12-07&rdv=${paulVisit.id}`);

    const details = await screen.findByRole('region', { name: 'Paul Lefèvre' });
    await userEvent.click(within(details).getByRole('button', { name: 'Modifier' }));
    const dialog = screen.getByRole('dialog', { name: 'Modifier le rendez-vous' });
    expect(within(dialog).getByRole('combobox', { name: 'Client *' })).toHaveValue('Lefèvre Paul - Seynod');
    expect(within(dialog).getByRole('combobox', { name: 'Début *' })).toHaveValue('14:00');
    expect(within(dialog).getByRole('combobox', { name: 'Fin *' })).toHaveValue('15:30');
    await userEvent.selectOptions(within(dialog).getByRole('combobox', { name: 'Fin *' }), '16:00');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    await vi.waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    const put = fetchMock.mock.calls.find(([request]) => request.method === 'PUT')?.[0];
    expect(await put?.json()).toMatchObject({ customerId: paul.id, durationMinutes: 120 });
  });

  /** Moves the appointment of Paul from 14 h to 16 h, up to the confirmation, which it returns. */
  async function moveVisit() {
    const details = await screen.findByRole('region', { name: 'Paul Lefèvre' });
    await userEvent.click(within(details).getByRole('button', { name: 'Modifier' }));
    const form = screen.getByRole('dialog', { name: 'Modifier le rendez-vous' });
    const start = within(form).getByRole('combobox', { name: 'Début *' });
    await within(start).findByRole('option', { name: '16 h 00' });
    await userEvent.selectOptions(start, '16:00');
    await userEvent.click(within(form).getByRole('button', { name: 'Enregistrer' }));
    return screen.getByRole('dialog', { name: 'Déplacer ce rendez-vous ?' });
  }

  it('moves an appointment once confirmed, and says that an email tells the customer', async () => {
    const fetchMock = stubAgenda([paulVisit], savingPaulVisit);
    const puts = () => fetchMock.mock.calls.filter(([request]) => request.method === 'PUT');
    renderPage(`/rendez-vous?semaine=2026-12-07&rdv=${paulVisit.id}`);

    const dialog = await moveVisit();
    expect(dialog).toHaveTextContent(
      'Le rendez-vous de Paul Lefèvre passera du mardi 8 décembre à 14 h au mardi 8 décembre à 16 h.',
    );
    expect(dialog).toHaveTextContent('Un e-mail lui annoncera la nouvelle date.');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Annuler' }));
    expect(screen.queryByRole('dialog', { name: 'Déplacer ce rendez-vous ?' })).not.toBeInTheDocument();
    expect(puts()).toHaveLength(0);

    const form = screen.getByRole('dialog', { name: 'Modifier le rendez-vous' });
    await userEvent.click(within(form).getByRole('button', { name: 'Enregistrer' }));
    await userEvent.click(screen.getByRole('button', { name: 'Déplacer' }));

    await vi.waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(puts()).toHaveLength(1);
    expect(await puts()[0]?.[0].json()).toMatchObject({ startsAt: '2026-12-08T15:00:00.000Z' });
  });

  it('says to call the customer without an email address, before moving, then why the move failed', async () => {
    stubAgenda([withoutEmail], {
      [`PUT /appointments/${paulVisit.id}`]: () => new Response(null, { status: 409 }),
    });
    renderPage(`/rendez-vous?semaine=2026-12-07&rdv=${paulVisit.id}`);

    const dialog = await moveVisit();
    expect(dialog).toHaveTextContent("Ce client n'a pas d'adresse e-mail : prévenez-le au 04 50 11 22 33.");
    expect(dialog).not.toHaveTextContent('Un e-mail lui annoncera');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Déplacer' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Ce créneau est déjà pris par un autre rendez-vous.');
    expect(screen.queryByRole('dialog', { name: 'Déplacer ce rendez-vous ?' })).not.toBeInTheDocument();
  });

  it('says to call the customer without an email address before deleting, but not for a past appointment', async () => {
    const past = { ...withoutEmail, id: 'dddddddd-dddd-4ddd-8ddd-dddddddddddd', startsAt: '2026-12-08T08:00:00Z' };
    stubAgenda([withoutEmail, past]);
    const router = renderPage(`/rendez-vous?semaine=2026-12-07&rdv=${paulVisit.id}`);
    const askToDelete = async () => {
      const details = await screen.findByRole('region', { name: 'Paul Lefèvre' });
      await userEvent.click(within(details).getByRole('button', { name: 'Supprimer' }));
      return screen.getByRole('dialog', { name: 'Supprimer ce rendez-vous ?' });
    };

    const dialog = await askToDelete();
    expect(dialog).toHaveTextContent("Ce client n'a pas d'adresse e-mail : prévenez-le au 04 50 11 22 33.");
    await userEvent.click(within(dialog).getByRole('button', { name: 'Annuler' }));

    await act(() => router.navigate(`/rendez-vous?semaine=2026-12-07&rdv=${past.id}`));
    expect(await askToDelete()).not.toHaveTextContent('prévenez-le');
  });

  it('deletes an appointment after confirmation', async () => {
    stubAgenda([camilleVisit, paulVisit]);
    const router = renderPage(`/rendez-vous?semaine=2026-12-07&rdv=${paulVisit.id}`);

    const details = await screen.findByRole('region', { name: 'Paul Lefèvre' });
    await userEvent.click(within(details).getByRole('button', { name: 'Supprimer' }));
    const dialog = screen.getByRole('dialog', { name: 'Supprimer ce rendez-vous ?' });
    expect(dialog).toHaveTextContent(
      'Le rendez-vous de Paul Lefèvre du mardi 8 décembre sera supprimé définitivement.',
    );
    expect(dialog).not.toHaveTextContent('e-mail');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Supprimer' }));

    await vi.waitFor(() => {
      expect(screen.queryByRole('button', { name: /Lefèvre Paul/ })).not.toBeInTheDocument();
    });
    expect(screen.getByRole('button', { name: /Durand Camille/ })).toBeInTheDocument();
    expect(router.state.location.search).toBe('?semaine=2026-12-07');
  });

  it('keeps the appointment when the deletion fails', async () => {
    stubAgenda([paulVisit], { [`DELETE /appointments/${paulVisit.id}`]: () => new Response(null, { status: 500 }) });
    renderPage(`/rendez-vous?semaine=2026-12-07&rdv=${paulVisit.id}`);

    const details = await screen.findByRole('region', { name: 'Paul Lefèvre' });
    await userEvent.click(within(details).getByRole('button', { name: 'Supprimer' }));
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Supprimer' }));

    expect(await within(screen.getByRole('dialog')).findByRole('alert')).toHaveTextContent(
      "La suppression n'a pas abouti. Réessayez.",
    );
    await userEvent.click(screen.getByRole('button', { name: 'Annuler' }));
    expect(screen.getByRole('region', { name: 'Paul Lefèvre' })).toBeInTheDocument();
  });
});
