import type { PersonalData } from './personalDataFile';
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

/** What is kept about the made-up customer, for the file they download. */
export const personalData: PersonalData = {
  firstName: 'Camille',
  lastName: 'Durand',
  phone: '06 39 98 45 67',
  email: 'camille.durand@exemple.fr',
  address: '12 Rue des Lilas 74000 Annecy',
  inserts: ['wood', 'gas'],
  fluePipe: true,
  heatingSystems: ['wood-stove'],
  notes: 'Accès par le portail arrière.',
  appointments: [
    {
      startsAt: '2027-01-14T08:00:00Z',
      endsAt: '2027-01-14T09:30:00Z',
      services: ['chimney-sweeping', 'roof-cleaning'],
      notes: 'Prévoir la grande échelle.',
    },
    { startsAt: '2026-01-13T13:00:00Z', endsAt: '2026-01-13T14:00:00Z', services: ['chimney-sweeping'] },
  ],
  appointmentRequests: [
    {
      sentAt: '2026-12-20T17:00:00Z',
      state: 'accepted',
      services: ['chimney-sweeping'],
      slots: ['2027-01-14T08:00:00Z', '2027-01-20T13:30:00Z'],
      message: 'Le portail est au fond.',
    },
  ],
  callbackRequests: [
    {
      sentAt: '2026-11-20T17:30:00Z',
      services: ['chimney-sweeping'],
      inserts: [],
      lastName: 'Durand',
      firstName: 'Camille',
      phone: '06 39 98 45 67',
      town: 'Annecy',
    },
  ],
  lastSignInAt: '2027-01-01T19:10:00Z',
};
