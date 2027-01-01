import type { FreeDay, FreePeriod, FreeSlot } from './useFreeDays';

/** The free half hours from [from] to [to], excluded, beside the appointments of the given customers. */
export function slotsBetween(
  from: string,
  to: string,
  { beside = [], ...rest }: { beside?: string[] } & Partial<Pick<FreeSlot, 'absence' | 'suggested'>> = {},
): FreeSlot[] {
  const times = Array.from({ length: 48 }, (_, index) =>
    [Math.floor(index / 2), (index % 2) * 30].map((part) => String(part).padStart(2, '0')).join(':'),
  );
  return times
    .filter((time) => time >= from && time < to)
    .map((time) => ({ time, besideCustomerIds: beside, suggested: true, ...rest }));
}

/** A half-day with appointments, and the given free slots. */
export function busyWith(...slots: FreeSlot[][]): FreePeriod {
  return { availability: 'busy', slots: slots.flat() };
}

export const fullPeriod: FreePeriod = { availability: 'full', slots: [] };

/** A day without any appointment, with the default working hours, but for what is given. */
export function freeDay(date: string, rest: Partial<Omit<FreeDay, 'date'>> = {}): FreeDay {
  return {
    date,
    worked: true,
    morning: { availability: 'free', slots: slotsBetween('08:00', '12:00') },
    afternoon: { availability: 'free', slots: slotsBetween('13:00', '18:00') },
    ...rest,
  };
}

/** A day whose free slots can be booked, but are not suggested: gone by, or a Sunday. */
export function notSuggested({ date, worked, morning, afternoon }: FreeDay): FreeDay {
  const period = ({ availability, slots }: FreePeriod): FreePeriod => ({
    availability,
    slots: slots.map((slot) => ({ ...slot, suggested: false })),
  });
  return { date, worked, morning: period(morning), afternoon: period(afternoon) };
}

/**
 * Answers GET /free-slots as the back end does: every day of the period asked, at most 31, or else 400; the days given,
 * and the others from [other], without any appointment by default.
 */
export function freeDaysOf(days: FreeDay[] = [], other: (date: string) => FreeDay = (date) => freeDay(date)) {
  return (request: Request) => {
    const query = new URL(request.url).searchParams;
    const from = Date.parse(query.get('from') ?? '');
    const count = (Date.parse(query.get('to') ?? '') - from) / 86_400_000;
    if (!(count > 0 && count <= 31)) {
      return new Response(null, { status: 400 });
    }
    return Response.json(
      Array.from({ length: count }, (_, index) => {
        const date = new Date(from + index * 86_400_000);
        const iso = date.toISOString().slice(0, 10);
        const day = days.find((given) => given.date === iso) ?? other(iso);
        return date.getUTCDay() === 0 ? { ...notSuggested(day), worked: false } : day;
      }),
    );
  };
}
