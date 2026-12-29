import { screen, within } from '@testing-library/react';
import { useState } from 'react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi } from '../../test/api';
import { defaultPlanningSettings } from '../planning/planningFixtures';
import { defaultWorkingHours } from '../workinghours/workingHoursFixtures';
import { AvailabilityCalendar } from './AvailabilityCalendar';
import type { Appointment } from './useAppointments';

const customer = { id: 'c1', lastName: 'Durand', phone: '06 12 34 56 78', address: '12 Rue des Lilas 74000 Annecy' };

/** An appointment in December 2026, at the given day and time in Paris. */
function visit(
  day: number,
  hours: number,
  durationMinutes: number,
  id = `${String(day)}-${String(hours)}`,
): Appointment {
  return {
    id,
    customer,
    startsAt: new Date(2026, 11, day, hours).toISOString(),
    durationMinutes,
    services: ['chimney-sweeping'],
  };
}

function renderCalendar(value: string, onChange = vi.fn(), exceptId?: string, customerId?: string) {
  renderRoutes(
    [
      {
        path: '/',
        element: (
          <>
            <span id="label">Date *</span>
            <AvailabilityCalendar
              id="date"
              labelledBy="label"
              describedBy={undefined}
              invalid={false}
              value={value}
              onChange={onChange}
              workingHours={defaultWorkingHours}
              exceptId={exceptId}
              customerId={customerId}
              nearness={10}
            />
          </>
        ),
      },
    ],
    '/',
  );
  return screen.getByRole('group', { name: 'Date *' });
}

/** A calendar whose day can also be chosen outside it, as a suggested slot does. */
function ChosenElsewhere() {
  const [value, setValue] = useState('2026-12-08');
  return (
    <>
      <span id="label">Date *</span>
      <button
        type="button"
        onClick={() => {
          setValue('2027-01-12');
        }}
      >
        Suggestion
      </button>
      <AvailabilityCalendar
        id="date"
        labelledBy="label"
        describedBy={undefined}
        invalid={false}
        value={value}
        onChange={setValue}
        workingHours={defaultWorkingHours}
        exceptId={undefined}
        customerId={undefined}
        nearness={10}
      />
    </>
  );
}

describe('AvailabilityCalendar', () => {
  beforeEach(() => {
    // Before the days of the appointments, which would else be gone by.
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 11, 1, 12));
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('shows the month of the day chosen, Monday first, with the availability of each day', async () => {
    const fetchMock = stubApi({
      'GET /appointments': () =>
        Response.json([visit(8, 9, 60), visit(9, 14, 60), visit(10, 8, 240), visit(10, 13, 300)]),
    });
    const calendar = renderCalendar('2026-12-08');

    expect(within(calendar).getByText('Décembre 2026')).toBeInTheDocument();
    expect(within(calendar).getByRole('button', { name: /^mardi 8 décembre 2026/, pressed: true })).toHaveAttribute(
      'id',
      'date',
    );
    expect(
      await within(calendar).findByRole('button', {
        name: 'mardi 8 décembre 2026 : matin avec des rendez-vous, après-midi libre',
      }),
    ).toBeInTheDocument();
    expect(
      within(calendar).getByRole('button', {
        name: 'mercredi 9 décembre 2026 : matin libre, après-midi avec des rendez-vous',
      }),
    ).toBeInTheDocument();
    expect(within(calendar).getByRole('button', { name: 'jeudi 10 décembre 2026 : complet' })).toBeInTheDocument();
    expect(
      within(calendar).getByRole('button', { name: 'vendredi 11 décembre 2026 : matin libre, après-midi libre' }),
    ).toBeInTheDocument();
    // Tuesday 1 December is in the second column.
    expect(within(calendar).getAllByRole('button', { name: /décembre 2026/ })[0]).toHaveAccessibleName(
      'mardi 1 décembre 2026 : matin libre, après-midi libre',
    );
    const url = new URL(fetchMock.mock.calls[0]?.[0].url ?? '');
    expect(url.searchParams.get('from')).toBe('2026-12-01T00:00:00+01:00');
    expect(url.searchParams.get('to')).toBe('2027-01-01T00:00:00+01:00');
  });

  it('shows a bar per period: green when free, orange with appointments, gray when full', async () => {
    stubApi({ 'GET /appointments': () => Response.json([visit(8, 9, 60), visit(8, 13, 300)]) });
    const calendar = renderCalendar('2026-12-08');

    const day = await within(calendar).findByRole('button', {
      name: 'mardi 8 décembre 2026 : matin avec des rendez-vous, après-midi complet',
    });
    const bars = day.querySelectorAll('[aria-hidden="true"] > span');
    expect([...bars].map((bar) => bar.className)).toEqual([
      expect.stringMatching(/busyBar/),
      expect.stringMatching(/fullBar/),
    ]);
    const free = within(calendar).getByRole('button', { name: /^mercredi 9 décembre 2026/ });
    expect([...free.querySelectorAll('[aria-hidden="true"] > span')].map((bar) => bar.className)).toEqual([
      expect.stringMatching(/freeBar/),
      expect.stringMatching(/freeBar/),
    ]);
  });

  it('once a customer is chosen, shows in green the half-days with a free slot near another appointment', async () => {
    const paul = { id: 'c2', lastName: 'Lefèvre', phone: '04 50 11 22 33', address: '3 Chemin du Lac 74600 Seynod' };
    const fetchMock = stubApi({
      'GET /appointments': () =>
        Response.json([
          { ...visit(8, 9, 60), customer: paul },
          visit(8, 14, 60),
          visit(9, 9, 60),
          visit(9, 14, 60),
          visit(10, 13, 300),
        ]),
      'GET /customers/c2/distances': () => Response.json([{ customerId: 'c1', meters: 35_000, seconds: 2000 }]),
      'GET /planning-settings': () => Response.json(defaultPlanningSettings),
    });
    const calendar = renderCalendar('2026-12-08', vi.fn(), undefined, 'c2');

    const near = await within(calendar).findByRole('button', {
      name: 'mardi 8 décembre 2026 : matin avec un créneau proche, après-midi sans créneau proche',
    });
    expect(near.className).toMatch(/near/);
    expect([...near.querySelectorAll('[aria-hidden="true"] > span')].map((bar) => bar.className)).toEqual([
      expect.stringMatching(/nearBar/),
      expect.stringMatching(/farBar/),
    ]);
    // Durand is 35 km away, beyond 10 km.
    const far = within(calendar).getByRole('button', {
      name: 'mercredi 9 décembre 2026 : matin sans créneau proche, après-midi sans créneau proche',
    });
    expect(far.className).not.toMatch(/near/);
    expect(
      within(calendar).getByRole('button', {
        name: 'jeudi 10 décembre 2026 : matin avec un créneau proche, après-midi complet',
      }),
    ).toBeInTheDocument();
    // A half-day without any appointment, and so a day, is free for the visit: green.
    const empty = within(calendar).getByRole('button', {
      name: 'vendredi 11 décembre 2026 : matin avec un créneau proche, après-midi avec un créneau proche',
    });
    expect(empty.className).toMatch(/near/);
    const request = fetchMock.mock.calls.find(([candidate]) => candidate.url.includes('/distances'))?.[0];
    expect(new URL(request?.url ?? '').searchParams.getAll('to')).toEqual(['c1']);
    // Those beyond 10 km as the crow flies are answered at once as far, without measuring their road.
    expect(new URL(request?.url ?? '').searchParams.get('withinMeters')).toBe('10000');
  });

  it('in minutes, shows as far another appointment answered far as the crow flies', async () => {
    const paul = { id: 'c2', lastName: 'Lefèvre', phone: '04 50 11 22 33', address: '3 Chemin du Lac 74600 Seynod' };
    const fetchMock = stubApi({
      'GET /appointments': () => Response.json([{ ...visit(8, 9, 60), customer: paul }, visit(8, 14, 60)]),
      'GET /customers/c2/distances': () => Response.json([{ customerId: 'c1', far: true }]),
      'GET /planning-settings': () => Response.json({ ...defaultPlanningSettings, travel: 'time' }),
    });
    const calendar = renderCalendar('2026-12-08', vi.fn(), undefined, 'c2');

    expect(
      await within(calendar).findByRole('button', {
        name: 'mardi 8 décembre 2026 : matin avec un créneau proche, après-midi sans créneau proche',
      }),
    ).toBeInTheDocument();
    const request = fetchMock.mock.calls.find(([candidate]) => candidate.url.includes('/distances'))?.[0];
    expect(new URL(request?.url ?? '').searchParams.get('withinSeconds')).toBe('600');
  });

  it('shows no availability for the days gone by, and asks only the roads that can change the colors', async () => {
    vi.setSystemTime(new Date(2026, 11, 9, 12));
    const [paul, ines, marc] = [
      { id: 'c3', lastName: 'Lefèvre', phone: '04 50 11 22 33', address: '3 Chemin du Lac 74600 Seynod' },
      { id: 'c4', lastName: 'Roux', phone: '04 50 44 55 66', address: '8 Place Avet 74230 Thônes' },
      { id: 'c5', lastName: 'Girard', phone: '04 50 77 88 99', address: '2 Rue Royale 74000 Annecy' },
    ];
    const fetchMock = stubApi({
      'GET /appointments': () =>
        Response.json([
          { ...visit(8, 9, 60), customer: paul },
          { ...visit(10, 13, 300), customer: ines },
          { ...visit(10, 9, 60), customer: marc },
        ]),
      'GET /customers/c2/distances': () => Response.json([{ customerId: 'c5', meters: 5000, seconds: 400 }]),
      'GET /planning-settings': () => Response.json(defaultPlanningSettings),
    });
    const calendar = renderCalendar('2026-12-10', vi.fn(), undefined, 'c2');

    expect(
      await within(calendar).findByRole('button', {
        name: 'jeudi 10 décembre 2026 : matin avec un créneau proche, après-midi complet',
      }),
    ).toBeInTheDocument();
    const past = within(calendar).getByRole('button', { name: 'mardi 8 décembre 2026' });
    expect(past.className).not.toMatch(/near/);
    expect(past.querySelector('[aria-hidden="true"] > span')).toBeNull();
    // Neither Lefèvre, on a day gone by, nor Roux, in a full afternoon.
    const request = fetchMock.mock.calls.find(([candidate]) => candidate.url.includes('/distances'))?.[0];
    expect(new URL(request?.url ?? '').searchParams.getAll('to')).toEqual(['c5']);
  });

  it('chooses a day, but never a Sunday', async () => {
    stubApi({ 'GET /appointments': () => Response.json([]) });
    const onChange = vi.fn();
    const calendar = renderCalendar('2026-12-08', onChange);

    await userEvent.click(within(calendar).getByRole('button', { name: /^jeudi 10 décembre 2026/ }));
    expect(onChange).toHaveBeenCalledWith('2026-12-10');
    const sunday = within(calendar).getByRole('button', { name: 'dimanche 13 décembre 2026 : fermé' });
    expect(sunday).toBeDisabled();
  });

  it('keeps the Sunday of an appointment being changed, and never gives the focus to a Sunday that cannot be chosen', async () => {
    stubApi({ 'GET /appointments': () => Response.json([]) });
    const onChange = vi.fn();
    const calendar = renderCalendar('2026-12-13', onChange);

    const sunday = within(calendar).getByRole('button', { name: 'dimanche 13 décembre 2026 : fermé', pressed: true });
    expect(sunday).toBeEnabled();
    expect(sunday).toHaveAttribute('id', 'date');
    expect(within(calendar).getByRole('button', { name: 'dimanche 6 décembre 2026 : fermé' })).toBeDisabled();

    // November 2026 starts on a Sunday: the focus goes to Monday 2.
    await userEvent.click(within(calendar).getByRole('button', { name: 'Mois précédent' }));
    expect(within(calendar).getByRole('button', { name: 'dimanche 1 novembre 2026 : fermé' })).not.toHaveAttribute(
      'id',
    );
    expect(within(calendar).getByRole('button', { name: /^lundi 2 novembre 2026/ })).toHaveAttribute('id', 'date');
  });

  it('changes month', async () => {
    const fetchMock = stubApi({ 'GET /appointments': () => Response.json([]) });
    const calendar = renderCalendar('2026-12-08');

    await userEvent.click(within(calendar).getByRole('button', { name: 'Mois suivant' }));
    expect(within(calendar).getByText('Janvier 2027')).toBeInTheDocument();
    // No day chosen in this month: the first one takes the focus when the date is missing.
    expect(within(calendar).getByRole('button', { name: /^vendredi 1 janvier 2027/ })).toHaveAttribute('id', 'date');
    await userEvent.click(within(calendar).getByRole('button', { name: 'Mois précédent' }));
    await userEvent.click(within(calendar).getByRole('button', { name: 'Mois précédent' }));
    expect(within(calendar).getByText('Novembre 2026')).toBeInTheDocument();
    await vi.waitFor(() => {
      expect(fetchMock.mock.calls.map(([request]) => new URL(request.url).searchParams.get('from'))).toContain(
        '2026-11-01T00:00:00+01:00',
      );
    });
  });

  it('does not count the appointment being changed', async () => {
    stubApi({ 'GET /appointments': () => Response.json([visit(10, 8, 240, 'changed'), visit(10, 13, 300)]) });
    const calendar = renderCalendar('2026-12-10', vi.fn(), 'changed');

    expect(
      await within(calendar).findByRole('button', { name: 'jeudi 10 décembre 2026 : matin libre, après-midi complet' }),
    ).toBeInTheDocument();
  });

  it('shows the days without their availability while it is not known', () => {
    stubApi({ 'GET /appointments': () => new Response(null, { status: 500 }) });
    const calendar = renderCalendar('2026-12-08');

    expect(within(calendar).getByRole('button', { name: 'jeudi 10 décembre 2026' })).toBeEnabled();
  });
  it('shows the month of a day chosen outside it', async () => {
    stubApi({ 'GET /appointments': () => Response.json([]) });
    renderRoutes([{ path: '/', element: <ChosenElsewhere /> }], '/');
    const calendar = screen.getByRole('group', { name: 'Date *' });
    expect(within(calendar).getByText('Décembre 2026')).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Suggestion' }));

    expect(within(calendar).getByText('Janvier 2027')).toBeInTheDocument();
    expect(within(calendar).getByRole('button', { name: /^mardi 12 janvier 2027/, pressed: true })).toBeInTheDocument();
  });
});
