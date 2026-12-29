import { useQueries, useQuery } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import { APPOINTMENTS_QUERY_KEY } from './useAppointments';
import { monthsBetween, toIsoDate } from '../../common/week';

/** The free half hours of a day, as the back end works them out. */
export type FreeDay = components['schemas']['FreeDay'];
export type FreePeriod = components['schemas']['FreePeriod'];
export type FreeSlot = components['schemas']['FreeSlot'];

/**
 * The query of the free slots of the month that starts on the given first day, for an appointment of 30 minutes;
 * [exceptId], the appointment being changed, does not take its own slot. Asked again after every change of an
 * appointment.
 */
function monthQuery(firstDay: Date, exceptId: string | undefined) {
  return {
    queryKey: [...APPOINTMENTS_QUERY_KEY, 'free', toIsoDate(firstDay), exceptId ?? 'all'],
    queryFn: async (): Promise<FreeDay[]> => {
      const { data, response } = await apiClient.GET('/free-slots', {
        params: {
          query: {
            from: toIsoDate(firstDay),
            to: toIsoDate(new Date(firstDay.getFullYear(), firstDay.getMonth() + 1, 1)),
            ...(exceptId === undefined ? {} : { except: exceptId }),
          },
        },
      });
      if (!response.ok || data === undefined) {
        throw new Error(`Free slots request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
  };
}

/** The free slots of each day of the month that starts on the given first day. */
export function useFreeDaysOfMonth(firstDay: Date, exceptId: string | undefined) {
  return useQuery(monthQuery(firstDay, exceptId));
}

/**
 * The free slots of the days from [from] to [to], excluded: asked a month at a time, as the back end answers at most
 * 31 days, and shared with the calendar of those months.
 */
export function useFreeDays(from: Date, to: Date, exceptId: string | undefined): FreeDay[] | undefined {
  const [first, last] = [toIsoDate(from), toIsoDate(to)];
  return useQueries({
    queries: monthsBetween(from, to).map((month) => monthQuery(month, exceptId)),
    combine: (results) =>
      results.every((result) => result.isSuccess)
        ? results.flatMap((result) => result.data).filter(({ date }) => date >= first && date < last)
        : undefined,
  });
}
