import type { Appointment } from '../appointment/useAppointments';
import type { WaitingAppointmentRequest } from './useAppointmentRequests';

/** A request for both services, 3 hours, with a slot already taken, then two free ones in the week of 18 January. */
export const hugoRequest: WaitingAppointmentRequest = {
  id: '6f1c1f0e-0000-4000-8000-0000000000a1',
  customer: {
    id: '33333333-3333-4333-8333-333333333333',
    firstName: 'Hugo',
    lastName: 'Roux',
    phone: '06 39 98 00 04',
    address: '3 Rue du Lac 74940 Annecy-le-Vieux',
    hasEmail: true,
  },
  services: ['chimney-sweeping', 'roof-cleaning'],
  slots: [
    { startsAt: '2027-01-29T08:00:00Z', durationMinutes: 180, state: 'taken' },
    { startsAt: '2027-01-20T09:00:00Z', durationMinutes: 180, state: 'free' },
    { startsAt: '2027-01-21T13:00:00Z', durationMinutes: 180, state: 'free' },
  ],
  message: 'Sonnez au portail.',
  sentAt: '2026-12-21T10:00:00Z',
};

/** The appointment made by accepting the third choice. */
export const hugoAppointment: Appointment = {
  id: '6f1c1f0e-0000-4000-8000-0000000000b1',
  customer: hugoRequest.customer,
  services: hugoRequest.services,
  startsAt: '2027-01-21T13:00:00Z',
  durationMinutes: 180,
  notes: 'Sonnez au portail.',
};

/** A request sent after the other, with a single slot. */
export const louisRequest: WaitingAppointmentRequest = {
  id: '6f1c1f0e-0000-4000-8000-0000000000a2',
  customer: {
    id: '44444444-4444-4444-8444-444444444444',
    firstName: 'Louis',
    lastName: 'Bernard',
    phone: '06 39 98 00 05',
    address: '5 Rue de la Saulne 74230 Thônes',
    hasEmail: true,
  },
  services: ['chimney-sweeping'],
  slots: [{ startsAt: '2027-01-21T09:00:00Z', durationMinutes: 60, state: 'free' }],
  sentAt: '2026-12-22T10:00:00Z',
};
