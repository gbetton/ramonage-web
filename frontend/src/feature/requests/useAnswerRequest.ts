import { useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import { refreshAppointments, type Appointment } from '../appointment/useAppointments';
import { fullName } from '../customer/customerText';
import { APPOINTMENT_REQUESTS_QUERY_KEY, type WaitingAppointmentRequest } from './useAppointmentRequests';
import { WAITING_COUNTS_QUERY_KEY } from './useWaitingCounts';

/** What came of an answer to the request of the customer [name]. */
export type AnswerOutcome = { name: string } & (
  | { kind: 'accepted'; appointment: Pick<Appointment, 'id' | 'startsAt'> }
  // Another appointment took the slot, or the request was answered or cancelled, meanwhile: nothing was changed.
  | { kind: 'slotTaken' | 'notWaiting' | 'failed' }
);

interface Answer {
  request: WaitingAppointmentRequest;
  /** The start of the slot accepted. */
  startsAt: string;
}

async function sendAnswer({ request: { id, customer }, startsAt }: Answer): Promise<AnswerOutcome> {
  const name = fullName(customer);
  const { data, error, response } = await apiClient.POST('/appointment-requests/{id}/acceptance', {
    params: { path: { id } },
    body: { startsAt },
  });
  if (data !== undefined) {
    return { kind: 'accepted', name, appointment: { id: data.id, startsAt: data.startsAt } };
  }
  if (response.status === 409) {
    return { kind: error?.code === 'slot_taken' ? 'slotTaken' : 'notWaiting', name };
  }
  // The request is deleted with its customer.
  return { kind: response.status === 404 ? 'notWaiting' : 'failed', name };
}

/** Answers a waiting request, then tells [onOutcome] what came of it, a failure included. */
export function useAnswerRequest(onOutcome: (outcome: AnswerOutcome) => void) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: sendAnswer,
    onSuccess: onOutcome,
    onError: (_, { request }) => {
      onOutcome({ kind: 'failed', name: fullName(request.customer) });
    },
    // After a failure too: the requests or the agenda changed meanwhile.
    onSettled: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: APPOINTMENT_REQUESTS_QUERY_KEY }),
        queryClient.invalidateQueries({ queryKey: WAITING_COUNTS_QUERY_KEY }),
        refreshAppointments(queryClient),
      ]),
  });
}
