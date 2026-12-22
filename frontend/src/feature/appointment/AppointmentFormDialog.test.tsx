import { fireEvent, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi } from '../../test/api';
import type { Customer } from '../customer/useCustomers';
import { AppointmentFormDialog } from './AppointmentFormDialog';
import { camille } from '../customer/customerFixtures';
import { defaultPlanningSettings } from '../planning/planningFixtures';
import { defaultWorkingHours } from '../workinghours/workingHoursFixtures';
import { customerReads } from '../customer/testing';

const elise: Customer = {
  ...camille,
  id: '33333333-3333-4333-8333-333333333333',
  firstName: 'Élise',
  lastName: 'Martin',
  address: "8 Place de l'Église 74150 Rumilly",
};

/** Answers the appointments of the period asked as the back end does: at most 31 days, or else 400. */
function appointmentsOf(appointments: { startsAt: string }[]) {
  return (request: Request) => {
    const query = new URL(request.url).searchParams;
    const from = Date.parse(query.get('from') ?? '');
    const to = Date.parse(query.get('to') ?? '');
    const days = (to - from) / 86_400_000;
    return days > 0 && days <= 31
      ? Response.json(appointments.filter(({ startsAt }) => Date.parse(startsAt) >= from && Date.parse(startsAt) < to))
      : new Response(null, { status: 400 });
  };
}

function renderDialog(onClose = vi.fn(), customer?: Customer) {
  renderRoutes(
    [
      {
        path: '/',
        element: (
          <AppointmentFormDialog
            appointment={undefined}
            day={new Date(2026, 11, 7)}
            customer={customer}
            onSaved={vi.fn()}
            onClose={onClose}
          />
        ),
      },
    ],
    '/',
  );
  return screen.getByRole('dialog', { name: 'Nouveau rendez-vous' });
}

describe('AppointmentFormDialog', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.useRealTimers();
  });

  it('tells which fields are missing, and goes to the first one', async () => {
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      ...customerReads(() => [camille], [camille]),
    });
    const dialog = renderDialog();

    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    expect(dialog).toHaveTextContent('Choisissez un client dans la liste.');
    expect(dialog).toHaveTextContent("Choisissez l'heure de début.");
    expect(dialog).toHaveTextContent("Choisissez l'heure de fin.");
    expect(within(dialog).getByRole('combobox', { name: 'Client *' })).toHaveFocus();
  });

  it('wants a customer from the list', async () => {
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      ...customerReads(() => [camille], [camille]),
    });
    const dialog = renderDialog();

    await userEvent.type(within(dialog).getByRole('combobox', { name: 'Client *' }), 'Inconnu');

    expect(within(dialog).queryByRole('listbox')).not.toBeInTheDocument();
    expect(dialog).not.toHaveTextContent('Choisissez un client dans la liste.');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));
    expect(dialog).toHaveTextContent('Choisissez un client dans la liste.');
  });

  it('offers slots of 30 minutes within the working hours, the end after the start, never across the break', async () => {
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      ...customerReads(() => [camille], [camille]),
    });
    const dialog = renderDialog();
    const start = within(dialog).getByRole('combobox', { name: 'Début *' });
    const end = within(dialog).getByRole('combobox', { name: 'Fin *' });

    expect(end).toBeDisabled();
    await within(start).findByRole('option', { name: '8 h 00' });
    const startTimes = within(start)
      .getAllByRole('option')
      .map((option) => option.textContent);
    expect(startTimes.slice(0, 4)).toEqual(['Choisir', '8 h 00', '8 h 30', '9 h 00']);
    expect(startTimes).toContain('11 h 30');
    expect(startTimes).not.toContain('12 h 00');
    expect(startTimes).not.toContain('12 h 30');
    expect(startTimes).toContain('13 h 00');
    expect(startTimes.at(-1)).toBe('17 h 30');
    expect(startTimes).toHaveLength(19);

    await userEvent.selectOptions(start, '10:30');
    expect(end).toHaveValue('11:30');
    expect(
      within(end)
        .getAllByRole('option')
        .map((option) => option.textContent),
    ).toEqual(['Choisir', '11 h 00', '11 h 30', '12 h 00']);
    await userEvent.selectOptions(end, '11:00');
    expect(dialog).toHaveTextContent('Durée : 30 min');

    // An end chosen stays while it can end the appointment, and another is proposed otherwise.
    await userEvent.selectOptions(start, '09:00');
    expect(end).toHaveValue('11:00');
    await userEvent.selectOptions(start, '17:30');
    expect(end).toHaveValue('18:00');
  });

  it('picks a customer with the keyboard, among those that match', async () => {
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      ...customerReads(() => [camille, elise], [camille, elise]),
    });
    const dialog = renderDialog();
    const field = within(dialog).getByRole('combobox', { name: 'Client *' });

    await userEvent.type(field, '74');
    expect(within(await within(dialog).findByRole('listbox')).getAllByRole('option')).toHaveLength(2);
    await userEvent.keyboard('{ArrowDown}{ArrowDown}{ArrowUp}{ArrowUp}{Enter}');
    expect(field).toHaveValue('Martin Élise - Rumilly');

    await userEvent.clear(field);
    await userEvent.type(field, 'Rumilly');
    expect(within(await within(dialog).findByRole('listbox')).getByRole('option')).toHaveTextContent('Martin Élise');
    await userEvent.keyboard('{Escape}');
    expect(within(dialog).queryByRole('listbox')).not.toBeInTheDocument();
    expect(screen.getByRole('dialog', { name: 'Nouveau rendez-vous' })).toBeInTheDocument();
  });

  it('suggests the first ten customers that match, asked once the typing pauses, and tells how many match', async () => {
    const many = Array.from({ length: 12 }, (_, index) => ({
      ...camille,
      id: `33333333-3333-4333-8333-3333333333${String(index).padStart(2, '0')}`,
      lastName: `Client${String(index).padStart(2, '0')}`,
    }));
    const fetchMock = stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      ...customerReads(() => [...many, elise], [...many, elise]),
    });
    const dialog = renderDialog();
    const field = within(dialog).getByRole('combobox', { name: 'Client *' });

    await userEvent.type(field, 'client');
    const options = within(await within(dialog).findByRole('listbox')).getAllByRole('option');
    expect(options).toHaveLength(10);
    expect(options[0]).toHaveTextContent('Client00 Camille');
    expect(dialog).toHaveTextContent('12 clients');
    // One request for the whole word, never the full list.
    const searches = fetchMock.mock.calls.map(([request]) => new URL(request.url));
    expect(
      searches.filter((url) => url.searchParams.has('search')).map((url) => url.searchParams.get('search')),
    ).toEqual(['client']);
    expect(searches.some((url) => url.pathname === '/api/customers')).toBe(false);

    // While the typing goes on, the suggestions and the count of the previous search are gone.
    await userEvent.type(field, '1');
    expect(within(dialog).queryByRole('listbox')).not.toBeInTheDocument();
    expect(dialog).not.toHaveTextContent('12 clients');
    await userEvent.type(field, '1');
    expect(within(await within(dialog).findByRole('listbox')).getByRole('option')).toHaveTextContent(
      'Client11 Camille',
    );
    expect(dialog).toHaveTextContent('1 client');

    await userEvent.clear(field);
    await userEvent.type(field, 'personne');
    await vi.waitFor(() => {
      expect(dialog).toHaveTextContent('Aucun client');
    });
    expect(within(dialog).queryByRole('listbox')).not.toBeInTheDocument();
  });

  it('colors the slots near another appointment, up to 10 km at each opening, or as far as chosen', async () => {
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      'GET /appointments': () =>
        Response.json([
          { id: 'a1', customer: elise, startsAt: new Date(2026, 11, 7, 9).toISOString(), durationMinutes: 60 },
        ]),
      [`GET /customers/${camille.id}/distances`]: () =>
        Response.json([{ customerId: elise.id, meters: 25_000, seconds: 1300 }]),
      'GET /planning-settings': () => Response.json(defaultPlanningSettings),
    });
    const dialog = renderDialog(vi.fn(), camille);

    const slider = within(dialog).getByRole('slider', { name: "Proche jusqu'à" });
    expect(slider).toHaveAttribute('aria-valuetext', '10 km');
    await vi.waitFor(() => {
      expect(within(dialog).getByRole('button', { name: 'Commencer à 8 h' }).className).toMatch(/far/);
    });
    fireEvent.change(slider, { target: { value: '30' } });

    expect(within(dialog).getByText('30 km')).toBeInTheDocument();
    expect(within(dialog).getByRole('button', { name: "Commencer à 8 h, près d'un rendez-vous" })).toBeInTheDocument();
  });

  it('suggests the earliest free slot and the earliest near one, and fills in the day and the start', async () => {
    vi.useFakeTimers({ toFake: ['Date'], now: new Date(2026, 11, 14, 10, 10) });
    const busy = (day: number, hours: number, durationMinutes: number) => ({
      id: `a-${String(day)}-${String(hours)}`,
      customer: elise,
      startsAt: new Date(2026, 11, day, hours, 30 * (day === 14 && hours === 10 ? 1 : 0)).toISOString(),
      durationMinutes,
    });
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      // Monday 14 is full from 10:30, and Élise, 25 km away, comes on Tuesday 15 from 8:00 to 9:00.
      'GET /appointments': appointmentsOf([busy(14, 10, 90), busy(14, 13, 300), busy(15, 8, 60)]),
      'GET /absences': () => Response.json([]),
      [`GET /customers/${camille.id}/distances`]: () =>
        Response.json([{ customerId: elise.id, meters: 25_000, seconds: 1300 }]),
      'GET /planning-settings': () => Response.json(defaultPlanningSettings),
    });
    const dialog = renderDialog(vi.fn(), camille);
    const suggestions = within(dialog).getByRole('group', { name: 'Prochains créneaux' });

    const earliest = await within(suggestions).findByRole('button', { name: 'Le plus tôt Mar. 15 déc. · 9 h' });
    // The afternoon of Tuesday has no appointment: near as a whole, as in the calendar.
    const near = await within(suggestions).findByRole('button', {
      name: 'Le plus tôt à moins de 10 km Mar. 15 déc. · 13 h',
    });
    await userEvent.click(near);
    expect(within(dialog).getByRole('combobox', { name: 'Début *' })).toHaveValue('13:00');
    expect(within(dialog).getByRole('combobox', { name: 'Fin *' })).toHaveValue('14:00');
    expect(dialog).toHaveTextContent('Mardi 15 décembre');
    await userEvent.click(earliest);
    expect(within(dialog).getByRole('combobox', { name: 'Début *' })).toHaveValue('09:00');

    // Another maximum asks the roads again: the customers answered as far may now be near.
    fireEvent.change(within(dialog).getByRole('slider', { name: "Proche jusqu'à" }), { target: { value: '30' } });
    expect(
      await within(suggestions).findByRole('button', { name: 'Le plus tôt à moins de 30 km Mar. 15 déc. · 9 h' }),
    ).toBeInTheDocument();
  });

  it('asks the roads in the order of the slots, and stops once a near slot is found', async () => {
    vi.useFakeTimers({ toFake: ['Date'], now: new Date(2026, 11, 14, 10, 10) });
    // From Tuesday 15, one visit a morning, each of another customer, the afternoons full.
    const days = [15, 16, 17, 18, 19, 21, 22, 23, 24, 25, 26];
    // Their identifiers sort the other way round, so that the order of the days shows.
    const others = days.map((_, index) => ({ ...elise, id: `c${String(days.length - index).padStart(2, '0')}` }));
    const appointments = [
      { id: 'mon-am', customer: elise, startsAt: new Date(2026, 11, 14, 8).toISOString(), durationMinutes: 240 },
      { id: 'mon-pm', customer: elise, startsAt: new Date(2026, 11, 14, 13).toISOString(), durationMinutes: 300 },
      ...days.flatMap((day, index) => [
        {
          id: `am-${String(day)}`,
          customer: others[index],
          startsAt: new Date(2026, 11, day, 9).toISOString(),
          durationMinutes: 60,
        },
        {
          id: `pm-${String(day)}`,
          customer: elise,
          startsAt: new Date(2026, 11, day, 13).toISOString(),
          durationMinutes: 300,
        },
      ]),
    ];
    const fetchMock = stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      'GET /appointments': appointmentsOf(appointments),
      'GET /absences': () => Response.json([]),
      // Only the customer of Wednesday 16 is near.
      [`GET /customers/${camille.id}/distances`]: (request) =>
        Response.json(
          new URL(request.url).searchParams
            .getAll('to')
            .map((id) => ({ customerId: id, meters: id === 'c10' ? 5000 : 25_000, seconds: 1300 })),
        ),
      'GET /planning-settings': () => Response.json(defaultPlanningSettings),
    });
    const dialog = renderDialog(vi.fn(), camille);
    const suggestions = within(dialog).getByRole('group', { name: 'Prochains créneaux' });

    expect(
      await within(suggestions).findByRole('button', { name: 'Le plus tôt à moins de 10 km Mer. 16 déc. · 8 h' }),
    ).toBeInTheDocument();
    const asked = fetchMock.mock.calls
      .map(([request]) => new URL(request.url))
      .filter((url) => url.pathname.endsWith('/distances'))
      .map((url) => url.searchParams.getAll('to'));
    // The first ten, in the order of their days; the eleventh is never asked on its own.
    expect(asked).toContainEqual(others.slice(0, 10).map((other) => other.id));
    // Those beyond 10 km as the crow flies are answered at once as far.
    const first = fetchMock.mock.calls
      .map(([request]) => new URL(request.url))
      .find((url) => url.pathname.endsWith('/distances') && url.searchParams.getAll('to').length === 10);
    expect(first?.searchParams.get('withinMeters')).toBe('10000');
    expect(asked).not.toContainEqual(['c01']);
  });

  it('asks for a customer before suggesting a near slot', async () => {
    vi.useFakeTimers({ toFake: ['Date'], now: new Date(2026, 11, 14, 10, 10) });
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      'GET /appointments': appointmentsOf([]),
      'GET /absences': () => Response.json([{ id: 'ab1', date: '2026-12-14', text: 'Congés' }]),
      'GET /planning-settings': () => Response.json(defaultPlanningSettings),
    });
    const dialog = renderDialog();
    const suggestions = within(dialog).getByRole('group', { name: 'Prochains créneaux' });

    // Monday 14 is an absence: the earliest slot is on Tuesday.
    expect(
      await within(suggestions).findByRole('button', { name: 'Le plus tôt Mar. 15 déc. · 8 h' }),
    ).toBeInTheDocument();
    expect(suggestions).toHaveTextContent("Le plus tôt à moins de 10 km Choisissez d'abord un client");
  });

  it('tells when no slot is free within 3 months', async () => {
    vi.useFakeTimers({ toFake: ['Date'], now: new Date(2026, 11, 14, 10, 10) });
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      // Every working half hour of the next 3 months taken.
      'GET /appointments': appointmentsOf(
        Array.from({ length: 92 }, (_, index) => [
          { day: 14 + index, hours: 8, durationMinutes: 240 },
          { day: 14 + index, hours: 13, durationMinutes: 300 },
        ]).flatMap((slots) =>
          slots.map(({ day, hours, durationMinutes }) => ({
            id: `a-${String(day)}-${String(hours)}`,
            customer: elise,
            startsAt: new Date(2026, 11, day, hours).toISOString(),
            durationMinutes,
          })),
        ),
      ),
      'GET /absences': () => Response.json([]),
      [`GET /customers/${camille.id}/distances`]: () => Response.json([]),
      'GET /planning-settings': () => Response.json(defaultPlanningSettings),
    });
    const dialog = renderDialog(vi.fn(), camille);
    const suggestions = within(dialog).getByRole('group', { name: 'Prochains créneaux' });

    await vi.waitFor(() => {
      expect(suggestions).toHaveTextContent("Le plus tôt Aucun créneau libre d'ici le 13 mars");
    });
    expect(suggestions).toHaveTextContent("Aucun créneau proche d'ici le 13 mars");
    expect(within(suggestions).queryByRole('button')).not.toBeInTheDocument();
  });

  it('starts with the customer given', () => {
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      ...customerReads(() => [camille], [camille]),
    });
    const dialog = renderDialog(vi.fn(), camille);

    expect(within(dialog).getByRole('combobox', { name: 'Client *' })).toHaveValue('Durand Camille - Annecy');
  });

  it('closes at once without change, and after a confirmation with one', async () => {
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      ...customerReads(() => [camille], [camille]),
    });
    const onClose = vi.fn();
    const dialog = renderDialog(onClose);

    await userEvent.click(within(dialog).getByRole('button', { name: 'Fermer' }));
    expect(onClose).toHaveBeenCalledTimes(1);

    await userEvent.type(within(dialog).getByLabelText('Notes'), 'Chien.');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Annuler' }));
    const confirm = screen.getByRole('dialog', { name: 'Abandonner les modifications ?' });
    await userEvent.click(within(confirm).getByRole('button', { name: 'Continuer la saisie' }));
    expect(onClose).toHaveBeenCalledTimes(1);
    await userEvent.click(within(dialog).getByRole('button', { name: 'Annuler' }));
    await userEvent.click(
      within(screen.getByRole('dialog', { name: 'Abandonner les modifications ?' })).getByRole('button', {
        name: 'Abandonner',
      }),
    );
    expect(onClose).toHaveBeenCalledTimes(2);
  });

  it('tells when saving failed', async () => {
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      ...customerReads(() => [camille], [camille]),
      'POST /appointments': () => new Response(null, { status: 500 }),
    });
    const dialog = renderDialog(vi.fn(), camille);

    await within(dialog).findByRole('option', { name: '9 h 00' });
    await userEvent.selectOptions(within(dialog).getByRole('combobox', { name: 'Début *' }), '09:00');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    expect(await within(dialog).findByRole('alert')).toHaveTextContent("L'enregistrement n'a pas abouti. Réessayez.");
  });

  it('tells when the slot is already taken', async () => {
    stubApi({
      'GET /working-hours': () => Response.json(defaultWorkingHours),
      ...customerReads(() => [camille], [camille]),
      'POST /appointments': () => new Response(null, { status: 409 }),
    });
    const dialog = renderDialog(vi.fn(), camille);

    await within(dialog).findByRole('option', { name: '9 h 00' });
    await userEvent.selectOptions(within(dialog).getByRole('combobox', { name: 'Début *' }), '09:00');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Enregistrer' }));

    expect(await within(dialog).findByRole('alert')).toHaveTextContent(
      'Ce créneau est déjà pris par un autre rendez-vous. Choisissez un autre horaire.',
    );
  });
});
