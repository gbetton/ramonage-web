import type { Customer } from './useCustomers';

/** A made-up customer with every field filled in, for the tests: they change what matters to them with a spread. */
export const camille: Customer = {
  id: '11111111-1111-4111-8111-111111111111',
  firstName: 'Camille',
  lastName: 'Durand',
  phone: '06 12 34 56 78',
  email: 'camille.durand@example.com',
  address: '12 Rue des Lilas 74000 Annecy',
  notes: 'Accès par le portail arrière.',
  inserts: ['wood', 'gas'],
  fluePipe: true,
  heatingSystems: ['wood-stove', 'insert'],
  createdAt: '2026-12-01T09:00:00Z',
  updatedAt: '2026-12-01T09:00:00Z',
};
