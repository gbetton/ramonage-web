import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../../api/client';
import type { components } from '../../api/schema';
import { useSpaceAnswer } from './useSpaceAnswer';

export type SpaceAppointment = components['schemas']['SpaceAppointment'];

/** The past appointments of the signed-in customer, the most recent first. */
export function usePastAppointments() {
  const answer = useSpaceAnswer();
  return useQuery({
    queryKey: ['space-past-appointments'],
    queryFn: () => answer('Past appointments', apiClient.GET('/customer-space/past-appointments')),
    // Never kept for the next customer who signs in on the same browser.
    gcTime: 0,
  });
}
