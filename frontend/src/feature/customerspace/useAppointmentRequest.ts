import { useMutation, useQueries, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import type { ServiceKind } from '../../common/services';
import { SESSION_QUERY_KEY } from '../auth/useSession';
import { useSpaceAnswer } from './useSpaceAnswer';
import { SPACE_CUSTOMER_QUERY_KEY, type SpaceCustomer } from './useSpaceCustomer';

type NewRequest = components['schemas']['SpaceNewAppointmentRequest'];

const FREE_SLOTS_QUERY_KEY = ['space-free-slots'];

/**
 * The days of a month ("2027-01") that the customer can ask for, each with its free slots for all the services. Without
 * a month, the first one with a free slot, or the very first when there is none.
 */
function freeSlotsQuery(answer: ReturnType<typeof useSpaceAnswer>, services: readonly ServiceKind[], month?: string) {
  return {
    queryKey: [...FREE_SLOTS_QUERY_KEY, services, month ?? 'first'],
    queryFn: () =>
      answer(
        'Free slots',
        apiClient.GET('/customer-space/free-slots', {
          params: { query: { services: [...services], ...(month === undefined ? {} : { month }) } },
        }),
      ),
  };
}

/** The month of a day, "2027-01" for "2027-01-14". */
export const monthOf = (date: string) => date.slice(0, 7);

/** The first month with a free slot for all the services; nothing is asked without a service. */
export function useFirstFreeSlots(services: readonly ServiceKind[]) {
  const answer = useSpaceAnswer();
  return useQuery({ ...freeSlotsQuery(answer, services), enabled: services.length > 0 });
}

/** The free slots of the months given, each asked on its own, so that none waits for the others. */
export function useFreeSlotsOf(services: readonly ServiceKind[], months: readonly string[]) {
  const answer = useSpaceAnswer();
  return useQueries({
    queries: months.map((month) => freeSlotsQuery(answer, services, month)),
    combine: (results) => ({
      days: results.flatMap(({ data }) => data?.days ?? []),
      isLoaded: results.every(({ data }) => data !== undefined),
      isError: results.some(({ isError }) => isError),
      retry: () => {
        for (const result of results.filter(({ isError }) => isError)) {
          void result.refetch();
        }
      },
    }),
  });
}

/** The slot was taken since the free slots were shown. */
export class SlotTakenError extends Error {
  constructor() {
    super('The slot is not free any more');
    this.name = 'SlotTakenError';
  }
}

/** The request was answered before the customer cancelled it. */
export class RequestAnsweredError extends Error {
  constructor() {
    super('The request is answered');
    this.name = 'RequestAnsweredError';
  }
}

/** Cancels the waiting request: the space then shows none, or the answer that came meanwhile. */
export function useCancelAppointmentRequest() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async () => {
      const { data, response } = await apiClient.DELETE('/customer-space/appointment-request');
      if (response.status === 409) {
        throw new RequestAnsweredError();
      }
      if (!response.ok || data === undefined) {
        throw new Error(`Cancelling the request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    onSuccess: (customer) => {
      queryClient.setQueryData<SpaceCustomer>(SPACE_CUSTOMER_QUERY_KEY, customer);
    },
    // The error shows once the space is up to date, with the answer. The session may also have ended.
    onError: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: SESSION_QUERY_KEY }),
        queryClient.invalidateQueries({ queryKey: SPACE_CUSTOMER_QUERY_KEY }),
      ]),
  });
}

/** Sends a request: the space then shows it waiting. */
export function useSendAppointmentRequest() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (body: NewRequest) => {
      const { data, error, response } = await apiClient.POST('/customer-space/appointment-request', { body });
      if (response.status === 409 && error?.code === 'slot_taken') {
        throw new SlotTakenError();
      }
      if (!response.ok || data === undefined) {
        throw new Error(`Appointment request failed with HTTP ${String(response.status)}`);
      }
      return data;
    },
    onSuccess: (customer) => {
      queryClient.setQueryData<SpaceCustomer>(SPACE_CUSTOMER_QUERY_KEY, customer);
    },
    onError: (error) =>
      error instanceof SlotTakenError
        ? // The error shows once the slots are up to date.
          queryClient.invalidateQueries({ queryKey: FREE_SLOTS_QUERY_KEY })
        : // The session may have ended, or another request been sent from elsewhere: the page then leaves.
          Promise.all([
            queryClient.invalidateQueries({ queryKey: SESSION_QUERY_KEY }),
            queryClient.invalidateQueries({ queryKey: SPACE_CUSTOMER_QUERY_KEY }),
          ]),
  });
}
