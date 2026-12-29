import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi } from '../../test/api';
import { defaultPlanningSettings } from '../planning/planningFixtures';
import { defaultWorkingHours } from '../workinghours/workingHoursFixtures';
import { DaySlots } from './DaySlots';
import { busyWith, freeDay, freeDaysOf, slotsBetween } from './freeDayFixtures';
import type { Appointment } from './useAppointments';
import type { FreeDay } from './useFreeDays';

const customer = { id: 'c1', lastName: 'Durand', phone: '06 12 34 56 78', address: '12 Rue des Lilas 74000 Annecy' };

/** An appointment of Thursday 10 December 2026, at the given time in Paris. */
function visit(hours: number, minutes: number, durationMinutes: number, id = 'a1'): Appointment {
  return {
    id,
    customer,
    startsAt: new Date(2026, 11, 10, hours, minutes).toISOString(),
    durationMinutes,
    services: ['chimney-sweeping'],
  };
}

/** The free slots of the Thursday, for its appointments. */
function freeThursday(periods: Partial<Pick<FreeDay, 'morning' | 'afternoon'>> = {}) {
  return freeDaysOf([freeDay('2026-12-10', periods)]);
}

function renderDay(start: string, onPick = vi.fn(), exceptId?: string, customerId?: string) {
  renderRoutes(
    [
      {
        path: '/',
        element: (
          <DaySlots
            day={new Date(2026, 11, 10)}
            workingHours={defaultWorkingHours}
            start={start}
            onPick={onPick}
            exceptId={exceptId}
            customerId={customerId}
            nearness={10}
          />
        ),
      },
    ],
    '/',
  );
  return onPick;
}

describe('DaySlots', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the day with its free slots, its appointments and its break', async () => {
    const fetchMock = stubApi({
      'GET /free-slots': freeThursday({
        morning: busyWith(slotsBetween('08:00', '09:00'), slotsBetween('10:30', '12:00')),
        afternoon: busyWith(slotsBetween('13:00', '14:00'), slotsBetween('14:30', '18:00')),
      }),
      'GET /appointments': () => Response.json([visit(9, 0, 90), visit(14, 0, 30, 'a2')]),
    });
    renderDay('08:30');

    expect(screen.getByRole('heading', { name: 'Jeudi 10 décembre' })).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: 'Commencer à 8 h' })).toHaveAttribute('aria-pressed', 'false');
    expect(screen.getByRole('button', { name: 'Commencer à 8 h 30' })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.queryByRole('button', { name: 'Commencer à 9 h' })).not.toBeInTheDocument();
    // Room for the town on a line of its own, and for the times.
    const busy = screen.getAllByRole('listitem')[2];
    expect(busy).toContainElement(screen.getByText('Durand'));
    expect(busy).toContainElement(screen.getByText('Annecy'));
    expect(busy).toContainElement(screen.getByText('9 h – 10 h 30'));
    // Half an hour: the customer and the town on one line.
    expect(screen.getByText('Durand – Annecy')).toBeInTheDocument();
    expect(screen.getByText('pause')).toBeInTheDocument();
    // A single slot shows no times.
    expect(screen.queryByText('14 h – 14 h 30')).not.toBeInTheDocument();
    const asked = fetchMock.mock.calls.map(([request]) => new URL(request.url).searchParams.get('from'));
    expect(asked).toEqual(expect.arrayContaining(['2026-12-01T00:00:00+01:00', '2026-12-01']));
  });

  it('grays the slots of an absence, with its text, and keeps them bookable', async () => {
    const absence = { text: 'Formation' };
    const morning: FreeDay['morning'] = {
      availability: 'free',
      slots: [
        ...slotsBetween('08:00', '10:30'),
        ...slotsBetween('10:30', '11:30', { absence, suggested: false }),
        ...slotsBetween('11:30', '12:00'),
      ],
    };
    stubApi({
      'GET /free-slots': freeThursday({ morning }),
      'GET /appointments': () => Response.json([]),
    });
    const onPick = renderDay('10:30');

    const absent = await screen.findByRole('button', { name: 'Commencer à 10 h 30, absent · Formation' });
    expect(absent).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByRole('button', { name: 'Commencer à 11 h, absent · Formation' })).toBeInTheDocument();
    expect(screen.getAllByText('absent · Formation')).toHaveLength(2);
    expect(screen.getByRole('button', { name: 'Commencer à 10 h' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Commencer à 11 h 30' })).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Commencer à 11 h, absent · Formation' }));
    expect(onPick).toHaveBeenCalledWith('11:00');
  });

  it('grays every slot of a day of absence without a text', async () => {
    const absent = { absence: {}, suggested: false };
    stubApi({
      'GET /free-slots': freeThursday({
        morning: { availability: 'free', slots: slotsBetween('08:00', '12:00', absent) },
        afternoon: { availability: 'free', slots: slotsBetween('13:00', '18:00', absent) },
      }),
      'GET /appointments': () => Response.json([]),
    });
    renderDay('');

    expect(await screen.findByRole('button', { name: 'Commencer à 8 h, absent' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Commencer à 17 h 30, absent' })).toBeInTheDocument();
    expect(screen.queryByText('libre')).not.toBeInTheDocument();
    expect(screen.getByText('pause')).toBeInTheDocument();
  });

  it('chooses the start of a free slot', async () => {
    stubApi({
      'GET /free-slots': freeThursday(),
      'GET /appointments': () => Response.json([]),
    });
    const onPick = renderDay('');

    await userEvent.click(await screen.findByRole('button', { name: 'Commencer à 14 h 30' }));

    expect(onPick).toHaveBeenCalledWith('14:30');
  });

  it('frees the slot of the appointment being changed, and shows the times outside the working hours', async () => {
    stubApi({
      'GET /free-slots': freeThursday(),
      'GET /appointments': () => Response.json([visit(8, 0, 60, 'changed'), visit(19, 0, 60, 'late')]),
    });
    renderDay('08:00', vi.fn(), 'changed');

    expect(await screen.findByRole('button', { name: 'Commencer à 8 h' })).toBeInTheDocument();
    expect(screen.getByText('hors horaires')).toBeInTheDocument();
  });

  it('shows the road to the next appointment of the day, but after the last one', async () => {
    const paul = { id: 'c2', lastName: 'Lefèvre', phone: '04 50 11 22 33', address: '3 Chemin du Lac 74600 Seynod' };
    const fetchMock = stubApi({
      'GET /free-slots': freeThursday({
        morning: busyWith(slotsBetween('08:00', '09:00'), slotsBetween('09:30', '12:00')),
        afternoon: busyWith(slotsBetween('13:00', '14:00'), slotsBetween('15:00', '18:00')),
      }),
      'GET /appointments': () => Response.json([visit(9, 0, 30), { ...visit(14, 0, 60, 'a2'), customer: paul }]),
      'GET /appointments/travels': () => Response.json([{ appointmentId: 'a1', meters: 12_400, seconds: 1080 }]),
      'GET /planning-settings': () => Response.json(defaultPlanningSettings),
    });
    renderDay('');

    expect(await screen.findByText('· 12 km ↓')).toBeInTheDocument();
    expect(screen.getByText("12 km jusqu'au rendez-vous suivant", { exact: false })).toBeInTheDocument();
    expect(screen.getAllByText(/↓$/)).toHaveLength(1);
    const request = fetchMock.mock.calls.find(([candidate]) => candidate.url.includes('/travels'))?.[0];
    expect(new URL(request?.url ?? '').searchParams.get('from')).toBe('2026-12-07T00:00:00+01:00');
  });

  it('shows no road to the appointment being changed, which leaves its slot free', async () => {
    stubApi({
      'GET /free-slots': freeThursday({
        morning: busyWith(
          slotsBetween('08:00', '09:00'),
          slotsBetween('09:30', '11:00'),
          slotsBetween('11:30', '12:00'),
        ),
        afternoon: busyWith(slotsBetween('13:00', '14:00'), slotsBetween('14:30', '18:00')),
      }),
      'GET /appointments': () =>
        Response.json([visit(9, 0, 30), visit(10, 0, 30, 'changed'), visit(11, 0, 30, 'a3'), visit(14, 0, 30, 'a4')]),
      'GET /appointments/travels': () =>
        Response.json([
          { appointmentId: 'a1', meters: 12_400, seconds: 1080 },
          { appointmentId: 'changed', meters: 5_000, seconds: 600 },
          { appointmentId: 'a3', meters: 7_000, seconds: 700 },
        ]),
      'GET /planning-settings': () => Response.json(defaultPlanningSettings),
    });
    renderDay('10:00', vi.fn(), 'changed');

    // The road from 11 h to 14 h shows; the one from 9 h led to the appointment being changed, its slot now free.
    expect(await screen.findByText('· 7 km ↓')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Commencer à 10 h', pressed: true })).toBeInTheDocument();
    expect(screen.getAllByText(/↓$/)).toHaveLength(1);
  });

  it('shows the road to the customer chosen only for the appointments next to a free slot', async () => {
    const paul = { id: 'c2', lastName: 'Lefèvre', phone: '04 50 11 22 33', address: '3 Chemin du Lac 74600 Seynod' };
    const ines = { id: 'c3', lastName: 'Roux', phone: '04 50 44 55 66', address: '8 Place Avet 74230 Thônes' };
    const fetchMock = stubApi({
      'GET /free-slots': freeThursday({ morning: busyWith(slotsBetween('08:00', '11:00', { beside: ['c2'] })) }),
      'GET /appointments': () =>
        Response.json([
          { ...visit(11, 0, 30, 'a2'), customer: paul },
          // Between an appointment and the break: no free slot next to it.
          { ...visit(11, 30, 30, 'a3'), customer: ines },
        ]),
      'GET /customers/c1/distances': () =>
        Response.json([
          { customerId: 'c2', meters: 9363, seconds: 1724 },
          { customerId: 'c3', meters: 20_000, seconds: 1500 },
        ]),
    });
    renderDay('', vi.fn(), undefined, 'c1');

    expect(await screen.findByText('9,4 km →')).toBeInTheDocument();
    expect(screen.getByText('9,4 km du client choisi', { exact: false })).toBeInTheDocument();
    expect(screen.queryByText('20 km →')).not.toBeInTheDocument();
    // The road to the customer between an appointment and the break is not even asked.
    const request = fetchMock.mock.calls.find(([candidate]) => candidate.url.includes('/distances'))?.[0];
    expect(new URL(request?.url ?? '').searchParams.getAll('to')).toEqual(['c2']);
  });

  it('shows the road from the customer chosen to the customer of each other appointment', async () => {
    const paul = { id: 'c2', lastName: 'Lefèvre', phone: '04 50 11 22 33', address: '3 Chemin du Lac 74600 Seynod' };
    const ines = { id: 'c3', lastName: 'Roux', phone: '04 50 44 55 66', address: '8 Place Avet 74230 Thônes' };
    const fetchMock = stubApi({
      'GET /free-slots': freeThursday({
        morning: busyWith(
          slotsBetween('08:30', '09:00', { beside: ['c1', 'c2'] }),
          slotsBetween('10:00', '12:00', { beside: ['c2'] }),
        ),
        afternoon: busyWith(
          slotsBetween('13:00', '14:00', { beside: ['c3'] }),
          slotsBetween('15:00', '18:00', { beside: ['c3'] }),
        ),
      }),
      'GET /appointments': () =>
        Response.json([
          visit(8, 0, 30, 'own'),
          { ...visit(9, 0, 60, 'a2'), customer: paul },
          { ...visit(14, 0, 60, 'a3'), customer: ines },
        ]),
      'GET /customers/c1/distances': () =>
        Response.json([{ customerId: 'c2', meters: 9363, seconds: 1724 }, { customerId: 'c3' }]),
    });
    renderDay('', vi.fn(), undefined, 'c1');

    expect(await screen.findByText('9,4 km →')).toBeInTheDocument();
    // The customer chosen's own appointment, and one whose road is not known, show none.
    expect(screen.getAllByText(/→$/)).toHaveLength(1);
    const requests = fetchMock.mock.calls.filter(([candidate]) => candidate.url.includes('/distances'));
    expect(new URL(requests[0]?.[0].url ?? '').searchParams.getAll('to')).toEqual(['c2', 'c3']);
    // The exact roads, shown and used for the colors, in one request: none left out as far as the crow flies.
    expect(requests).toHaveLength(1);
    expect(new URL(requests[0]?.[0].url ?? '').searchParams.has('withinMeters')).toBe(false);
  });

  it('asks no road without a customer chosen', async () => {
    const fetchMock = stubApi({
      'GET /free-slots': freeThursday({ morning: busyWith(slotsBetween('08:00', '09:00', { beside: ['c1'] })) }),
      'GET /appointments': () => Response.json([visit(9, 0, 60)]),
    });
    renderDay('');

    await screen.findByText('Durand');
    expect(fetchMock.mock.calls.some(([request]) => request.url.includes('/distances'))).toBe(false);
  });

  it('shows the free slots near an appointment in green, and the others in pale orange', async () => {
    const paul = { id: 'c2', lastName: 'Lefèvre', phone: '04 50 11 22 33', address: '3 Chemin du Lac 74600 Seynod' };
    const marie = { id: 'c3', lastName: 'Morel', phone: '04 50 44 55 66', address: '8 Route de Lyon 73000 Chambéry' };
    stubApi({
      'GET /free-slots': freeThursday({
        morning: busyWith(
          slotsBetween('08:00', '09:00', { beside: ['c2'] }),
          slotsBetween('10:00', '12:00', { beside: ['c2'] }),
        ),
        afternoon: busyWith(
          slotsBetween('13:00', '14:00', { beside: ['c3'] }),
          slotsBetween('15:00', '18:00', { beside: ['c3'] }),
        ),
      }),
      'GET /appointments': () =>
        Response.json([
          { ...visit(9, 0, 60, 'a2'), customer: paul },
          { ...visit(14, 0, 60, 'a3'), customer: marie },
        ]),
      'GET /customers/c1/distances': () =>
        Response.json([
          { customerId: 'c2', meters: 9_500, seconds: 500 },
          { customerId: 'c3', meters: 45_000, seconds: 2400 },
        ]),
      'GET /planning-settings': () => Response.json(defaultPlanningSettings),
    });
    renderDay('10:00', vi.fn(), undefined, 'c1');

    const near = await screen.findByRole('button', { name: "Commencer à 8 h, près d'un rendez-vous" });
    expect(near.className).toMatch(/free/);
    const chosen = screen.getByRole('button', { name: "Commencer à 10 h, près d'un rendez-vous", pressed: true });
    expect(chosen.className).toMatch(/chosen/);
    const far = screen.getByRole('button', { name: 'Commencer à 15 h' });
    expect(far.className).toMatch(/far/);
  });

  it('measures the proximity in driving time when the planning settings ask for it', async () => {
    const paul = { id: 'c2', lastName: 'Lefèvre', phone: '04 50 11 22 33', address: '3 Chemin du Lac 74600 Seynod' };
    stubApi({
      'GET /free-slots': freeThursday({
        morning: busyWith(
          slotsBetween('08:00', '09:00', { beside: ['c2'] }),
          slotsBetween('10:00', '12:00', { beside: ['c2'] }),
        ),
      }),
      'GET /appointments': () => Response.json([{ ...visit(9, 0, 60, 'a2'), customer: paul }]),
      'GET /customers/c1/distances': () => Response.json([{ customerId: 'c2', meters: 9000, seconds: 1500 }]),
      'GET /planning-settings': () => Response.json({ ...defaultPlanningSettings, travel: 'time' }),
    });
    renderDay('', vi.fn(), undefined, 'c1');

    // 25 minutes away, beyond 10 minutes, though only 9 km away.
    await vi.waitFor(() => {
      expect(screen.getByRole('button', { name: 'Commencer à 8 h' }).className).toMatch(/far/);
    });
  });

  it('shows the driving time instead when the planning settings ask for it', async () => {
    const paul = { id: 'c2', lastName: 'Lefèvre', phone: '04 50 11 22 33', address: '3 Chemin du Lac 74600 Seynod' };
    stubApi({
      'GET /free-slots': freeThursday({
        morning: busyWith(
          slotsBetween('08:00', '09:00', { beside: ['c2'] }),
          slotsBetween('10:00', '12:00', { beside: ['c2'] }),
        ),
      }),
      'GET /appointments': () => Response.json([{ ...visit(9, 0, 60, 'a2'), customer: paul }]),
      'GET /customers/c1/distances': () => Response.json([{ customerId: 'c2', meters: 9363, seconds: 1724 }]),
      'GET /planning-settings': () => Response.json({ ...defaultPlanningSettings, travel: 'time' }),
    });
    renderDay('', vi.fn(), undefined, 'c1');

    expect(await screen.findByText('29 min →')).toBeInTheDocument();
    expect(screen.queryByText(/ km →$/)).not.toBeInTheDocument();
  });
});
