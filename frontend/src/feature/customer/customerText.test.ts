import { describe, expect, it } from 'vitest';
import { fullName, sortName } from './customerText';
import { elise } from './customerFixtures';

describe('customerText', () => {
  it('writes the name as it is said and as it is sorted', () => {
    expect(fullName(elise)).toBe('Élise Martin');
    expect(sortName(elise)).toBe('Martin Élise');
    expect(fullName({ lastName: 'Martin' })).toBe('Martin');
    expect(sortName({ lastName: 'Martin', firstName: '' })).toBe('Martin');
  });
});
