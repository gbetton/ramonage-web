import { describe, expect, it } from 'vitest';
import i18n from '../../i18n/i18n';
import { distanceText } from './distanceText';

describe('distanceText', () => {
  const t = i18n.t.bind(i18n);

  it('gives hundreds of meters under a kilometer, a decimal under 10 km, and whole kilometers beyond', () => {
    expect(distanceText(t, 40)).toBe('100 m');
    expect(distanceText(t, 840)).toBe('800 m');
    expect(distanceText(t, 950)).toBe('1 km');
    expect(distanceText(t, 9363)).toBe('9,4 km');
    expect(distanceText(t, 12_480)).toBe('12 km');
  });
});
