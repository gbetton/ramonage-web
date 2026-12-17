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

/** Another made-up customer, with an accented name and the address of another town. */
export const elise: Customer = {
  id: '1',
  firstName: 'Élise',
  lastName: 'Martin',
  phone: '06 98 76 54 32',
  email: 'elise.martin@example.com',
  address: "8 Place de l'Église 74150 Rumilly",
  inserts: ['gas'],
  fluePipe: false,
  heatingSystems: ['oil-boiler'],
  createdAt: '2026-12-01T09:00:00Z',
  updatedAt: '2026-12-01T09:00:00Z',
};
