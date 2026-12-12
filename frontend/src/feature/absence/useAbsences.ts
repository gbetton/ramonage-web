import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import { addDays, toIsoDate } from '../appointment/week';

export type Absence = components['schemas']['Absence'];
export type AbsenceDetails = components['schemas']['AbsenceDetails'];

const ABSENCES_QUERY_KEY = ['absences'];

async function listAbsences(from: Date, to?: Date): Promise<Absence[]> {
  const query = to === undefined ? { from: toIsoDate(from) } : { from: toIsoDate(from), to: toIsoDate(to) };
  const { data, response } = await apiClient.GET('/absences', { params: { query } });
  if (!response.ok || data === undefined) {
    throw new Error(`Absences request failed with HTTP ${String(response.status)}`);
  }
  return data;
}

/** The absences from today on, sorted by day, the whole days first. */
export function useUpcomingAbsences() {
  const today = new Date();
  return useQuery({
    queryKey: [...ABSENCES_QUERY_KEY, 'from', toIsoDate(today)],
    queryFn: () => listAbsences(today),
  });
}

/** The absences of the month that starts on the given first day. */
export function useAbsencesOfMonth(firstDay: Date) {
  return useQuery({
    queryKey: [...ABSENCES_QUERY_KEY, 'month', toIsoDate(firstDay)],
    queryFn: () => listAbsences(firstDay, new Date(firstDay.getFullYear(), firstDay.getMonth() + 1, 1)),
  });
}

/** The absences of the week that starts on the given Monday, Sunday included. */
export function useAbsencesOfWeek(monday: Date) {
  return useQuery({
    queryKey: [...ABSENCES_QUERY_KEY, 'week', toIsoDate(monday)],
    queryFn: () => listAbsences(monday, addDays(monday, 7)),
  });
}

/** Adds an absence, or changes the one with the given id. */
export function useSaveAbsence() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, details }: { id: string | undefined; details: AbsenceDetails }) => {
      const { data, response } =
        id === undefined
          ? await apiClient.POST('/absences', { body: details })
          : await apiClient.PUT('/absences/{id}', { params: { path: { id } }, body: details });
      if (!response.ok || data === undefined) {
        throw new Error(`Saving the absence failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ABSENCES_QUERY_KEY }),
  });
}

export function useDeleteAbsence() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (id: string) => {
      const { response } = await apiClient.DELETE('/absences/{id}', { params: { path: { id } } });
      if (!response.ok) {
        throw new Error(`Deleting the absence failed with HTTP ${String(response.status)}`);
      }
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ABSENCES_QUERY_KEY }),
  });
}
