import { describe, expect, it } from 'vitest';
import { fullName, matchesSearch, sortName } from './customerText';
import type { Customer } from './useCustomers';

const elise: Customer = {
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

describe('customerText', () => {
  it('writes the name as it is said and as it is sorted', () => {
    expect(fullName(elise)).toBe('Élise Martin');
    expect(sortName(elise)).toBe('Martin Élise');
    expect(fullName({ lastName: 'Martin' })).toBe('Martin');
    expect(sortName({ lastName: 'Martin', firstName: '' })).toBe('Martin');
  });

  it.each([
    '',
    '  ',
    'martin',
    'ELISE',
    'elise martin',
    'martin élise',
    '0698765432',
    '06 98',
    'rumilly',
    'eglise',
    'example.com',
  ])('finds the customer with "%s"', (search) => {
    expect(matchesSearch(elise, search)).toBe(true);
  });

  it.each(['durand', '0612', 'annecy'])('does not find the customer with "%s"', (search) => {
    expect(matchesSearch(elise, search)).toBe(false);
  });
});
