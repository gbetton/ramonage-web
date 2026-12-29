import { describe, expect, it } from 'vitest';
import { HEATING_SYSTEMS } from './heatingSystems';
import { INSERT_TYPES } from './insertTypes';
import { toggled } from './toggled';

describe('toggled', () => {
  it('selects a choice, or no longer, keeping the order of the choices', () => {
    expect(toggled(INSERT_TYPES, ['oil'], 'wood')).toEqual(['wood', 'oil']);
    expect(toggled(INSERT_TYPES, ['wood', 'oil'], 'wood')).toEqual(['oil']);
    expect(toggled(HEATING_SYSTEMS, [], 'cesa')).toEqual(['cesa']);
  });
});
