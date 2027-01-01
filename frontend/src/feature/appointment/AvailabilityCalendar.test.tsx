import { screen, within } from '@testing-library/react';
import { useState } from 'react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { renderRoutes, stubApi } from '../../test/api';
import { defaultPlanningSettings } from '../planning/planningFixtures';
import { AvailabilityCalendar } from './AvailabilityCalendar';
import { busyWith, freeDay, freeDaysOf, fullPeriod, slotsBetween } from './freeDayFixtures';

/** A morning with an appointment from 9 h to 10 h, and an afternoon with one from 14 h to 15 h, of the given customer. */
const morningOf = (customerId: string) =>
  busyWith(
    slotsBetween('08:00', '09:00', { beside: [customerId] }),
    slotsBetween('10:00', '12:00', { beside: [customerId] }),
  );
const afternoonOf = (customerId: string) =>
  busyWith(
    slotsBetween('13:00', '14:00', { beside: [customerId] }),
    slotsBetween('15:00', '18:00', { beside: [customerId] }),
  );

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
      'GET /free-slots': freeDaysOf([
        freeDay('2026-12-08', { morning: morningOf('c1') }),
        freeDay('2026-12-09', { afternoon: afternoonOf('c1') }),
        freeDay('2026-12-10', { morning: fullPeriod, afternoon: fullPeriod }),
      ]),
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
    expect(url.searchParams.get('from')).toBe('2026-12-01');
    expect(url.searchParams.get('to')).toBe('2027-01-01');
  });

  it('shows a bar per period: green when free, orange with appointments, gray when full', async () => {
    stubApi({
      'GET /free-slots': freeDaysOf([freeDay('2026-12-08', { morning: morningOf('c1'), afternoon: fullPeriod })]),
    });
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
    const fetchMock = stubApi({
      'GET /free-slots': freeDaysOf([
        freeDay('2026-12-08', { morning: morningOf('c2'), afternoon: afternoonOf('c1') }),
        freeDay('2026-12-09', { morning: morningOf('c1'), afternoon: afternoonOf('c1') }),
        freeDay('2026-12-10', { afternoon: fullPeriod }),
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
    const fetchMock = stubApi({
      'GET /free-slots': freeDaysOf([
        freeDay('2026-12-08', { morning: morningOf('c2'), afternoon: afternoonOf('c1') }),
      ]),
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
    const fetchMock = stubApi({
      'GET /free-slots': freeDaysOf([
        freeDay('2026-12-08', { morning: morningOf('c3') }),
        freeDay('2026-12-10', { morning: morningOf('c5'), afternoon: fullPeriod }),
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
    // Not the customer of a day gone by.
    const request = fetchMock.mock.calls.find(([candidate]) => candidate.url.includes('/distances'))?.[0];
    expect(new URL(request?.url ?? '').searchParams.getAll('to')).toEqual(['c5']);
  });

  it('shows in gray, without bars, a day that is not worked, which can still be chosen', async () => {
    stubApi({
      'GET /free-slots': freeDaysOf([
        freeDay('2026-12-24', { morning: fullPeriod, afternoon: fullPeriod, worked: false }),
        freeDay('2026-12-25', { worked: false }),
        freeDay('2026-12-28', {
          morning: { availability: 'free', slots: slotsBetween('08:00', '12:00', { absence: {}, suggested: false }) },
        }),
      ]),
    });
    const onChange = vi.fn();
    const calendar = renderCalendar('2026-12-08', onChange);

    const christmas = await within(calendar).findByRole('button', {
      name: 'vendredi 25 décembre 2026 : non travaillé',
    });
    expect(christmas.className).toMatch(/notWorked/);
    expect(christmas.querySelector('[aria-hidden="true"]')).toBeNull();
    // Even full of appointments.
    const full = within(calendar).getByRole('button', { name: 'jeudi 24 décembre 2026 : non travaillé' });
    expect(full.className).toMatch(/notWorked/);
    expect(full.className).not.toMatch(/full/);
    // An absence of a few hours changes nothing.
    const partly = within(calendar).getByRole('button', {
      name: 'lundi 28 décembre 2026 : matin libre, après-midi libre',
    });
    expect(partly.className).not.toMatch(/notWorked/);

    await userEvent.click(christmas);
    expect(onChange).toHaveBeenCalledWith('2026-12-25');
  });

  it('once a customer is chosen, keeps in gray a day that is not worked, without asking its roads', async () => {
    const fetchMock = stubApi({
      'GET /free-slots': freeDaysOf([
        freeDay('2026-12-10', { morning: morningOf('c1') }),
        freeDay('2026-12-24', { morning: morningOf('c3'), worked: false }),
        freeDay('2026-12-25', { worked: false }),
      ]),
      'GET /customers/c2/distances': () => Response.json([{ customerId: 'c1', meters: 5000, seconds: 400 }]),
      'GET /planning-settings': () => Response.json(defaultPlanningSettings),
    });
    const calendar = renderCalendar('2026-12-08', vi.fn(), undefined, 'c2');

    await within(calendar).findByRole('button', {
      name: 'jeudi 10 décembre 2026 : matin avec un créneau proche, après-midi avec un créneau proche',
    });
    for (const name of ['jeudi 24 décembre 2026 : non travaillé', 'vendredi 25 décembre 2026 : non travaillé']) {
      const day = within(calendar).getByRole('button', { name });
      expect(day.className).toMatch(/notWorked/);
      expect(day.className).not.toMatch(/near/);
      expect(day.querySelector('[aria-hidden="true"]')).toBeNull();
    }
    const request = fetchMock.mock.calls.find(([candidate]) => candidate.url.includes('/distances'))?.[0];
    expect(new URL(request?.url ?? '').searchParams.getAll('to')).toEqual(['c1']);
  });

  it('chooses a day, but never a Sunday', async () => {
    stubApi({ 'GET /free-slots': freeDaysOf() });
    const onChange = vi.fn();
    const calendar = renderCalendar('2026-12-08', onChange);

    await userEvent.click(within(calendar).getByRole('button', { name: /^jeudi 10 décembre 2026/ }));
    expect(onChange).toHaveBeenCalledWith('2026-12-10');
    const sunday = within(calendar).getByRole('button', { name: 'dimanche 13 décembre 2026 : fermé' });
    expect(sunday).toBeDisabled();
  });

  it('keeps the Sunday of an appointment being changed, and never gives the focus to a Sunday that cannot be chosen', async () => {
    stubApi({ 'GET /free-slots': freeDaysOf() });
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
    const fetchMock = stubApi({ 'GET /free-slots': freeDaysOf() });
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
        '2026-11-01',
      );
    });
  });

  it('does not count the appointment being changed', async () => {
    const fetchMock = stubApi({
      'GET /free-slots': freeDaysOf([freeDay('2026-12-10', { afternoon: fullPeriod })]),
    });
    const calendar = renderCalendar('2026-12-10', vi.fn(), 'changed');

    expect(
      await within(calendar).findByRole('button', { name: 'jeudi 10 décembre 2026 : matin libre, après-midi complet' }),
    ).toBeInTheDocument();
    const url = new URL(fetchMock.mock.calls[0]?.[0].url ?? '');
    expect(url.searchParams.get('except')).toBe('changed');
  });

  it('shows the days without their availability while it is not known', () => {
    stubApi({ 'GET /free-slots': () => new Response(null, { status: 500 }) });
    const calendar = renderCalendar('2026-12-08');

    expect(within(calendar).getByRole('button', { name: 'jeudi 10 décembre 2026' })).toBeEnabled();
  });
  it('shows the month of a day chosen outside it', async () => {
    stubApi({ 'GET /free-slots': freeDaysOf() });
    renderRoutes([{ path: '/', element: <ChosenElsewhere /> }], '/');
    const calendar = screen.getByRole('group', { name: 'Date *' });
    expect(within(calendar).getByText('Décembre 2026')).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Suggestion' }));

    expect(within(calendar).getByText('Janvier 2027')).toBeInTheDocument();
    expect(within(calendar).getByRole('button', { name: /^mardi 12 janvier 2027/, pressed: true })).toBeInTheDocument();
  });
});
