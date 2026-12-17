import { describe, expect, it } from 'vitest';
import { matchesSearch } from './testing';
import { elise } from './customerFixtures';

describe('the search of the fake back end', () => {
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
