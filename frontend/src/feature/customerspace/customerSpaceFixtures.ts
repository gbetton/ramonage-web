import type { SpaceAppointment } from './usePastAppointments';
import type { SpaceCustomer } from './useSpaceCustomer';

/** What the API answers to a made-up customer, for the tests. */
export const spaceCustomer: SpaceCustomer = {
  firstName: 'Camille',
  lastName: 'Durand',
  phone: '06 39 98 45 67',
  email: 'camille.durand@exemple.fr',
  address: '12 Rue des Lilas 74000 Annecy',
  inserts: ['wood'],
  fluePipe: true,
  heatingSystems: ['wood-stove', 'open-fireplace'],
  nextAppointment: { startsAt: '2027-01-14T08:00:00Z', services: ['chimney-sweeping', 'roof-cleaning'] },
  lastAppointment: { startsAt: '2026-01-13T13:00:00Z', services: ['chimney-sweeping'] },
};

/** The past ones, the last one of the customer first; the second one starts in 2026 in France only. */
export const pastAppointments: SpaceAppointment[] = [
  { startsAt: '2026-01-13T13:00:00Z', services: ['chimney-sweeping'] },
  { startsAt: '2025-12-31T23:30:00Z', services: ['roof-cleaning'] },
  { startsAt: '2025-01-16T09:00:00Z', services: ['chimney-sweeping', 'roof-cleaning'] },
];

export const waitingRequest: NonNullable<SpaceCustomer['appointmentRequest']> = {
  state: 'waiting',
  services: ['chimney-sweeping', 'roof-cleaning'],
  slots: [{ startsAt: '2027-01-20T13:30:00Z', endsAt: '2027-01-20T16:30:00Z' }],
};
