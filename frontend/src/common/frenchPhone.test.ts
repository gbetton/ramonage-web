import { describe, expect, it } from 'vitest';
import { caretAfterFormat, formatPhoneInput, isValidFrenchPhone } from './frenchPhone';

describe('isValidFrenchPhone', () => {
  it.each(['06 12 34 56 78', '04 50 11 22 33', '+33 6 12 34 56 78', '+33 1 23 45 67 89'])('accepts %s', (phone) => {
    expect(isValidFrenchPhone(phone)).toBe(true);
  });

  it.each([
    '',
    '0612345678',
    '06.12.34.56.78',
    '06-12-34-56-78',
    '06  12 34 56 78',
    '+33612345678',
    '0033 6 12 34 56 78',
    '+33 06 12 34 56 78',
    '06 12 34 56',
    '00 12 34 56 78',
    '06 12 34 56 7a',
  ])('refuses "%s"', (phone) => {
    expect(isValidFrenchPhone(phone)).toBe(false);
  });
});

describe('formatPhoneInput', () => {
  it.each([
    ['', ''],
    ['0', '0'],
    ['01', '01'],
    ['012', '01 2'],
    ['0123456789', '01 23 45 67 89'],
    ['01234567890123', '01 23 45 67 89'],
    ['06.12-34 56 78', '06 12 34 56 78'],
    ['06 12 3a', '06 12 3'],
    ['01 ', '01'],
    ['+', '+'],
    ['+3', '+3'],
    ['+33', '+33'],
    ['+331', '+33 1'],
    ['+3312', '+33 1 2'],
    ['+33123456789', '+33 1 23 45 67 89'],
    ['+33 6 12 34 56 78 9', '+33 6 12 34 56 78'],
  ])('shows "%s" as "%s"', (typed, shown) => {
    expect(formatPhoneInput(typed)).toBe(shown);
  });

  it('always gives a valid number once all the digits are typed', () => {
    expect(isValidFrenchPhone(formatPhoneInput('0612345678'))).toBe(true);
    expect(isValidFrenchPhone(formatPhoneInput('+33612345678'))).toBe(true);
  });
});

describe('caretAfterFormat', () => {
  it.each([
    // The text typed, the caret in it, the expected caret in the formatted text.
    ['06 12 4 56 78', 6, 5], // the 3 of 34 removed: after "06 12"
    ['06 129 45 67 8', 6, 7], // a 9 inserted there: after "06 12 9"
    ['06 12 34 56 78', 14, 14], // at the end
    ['0612', 2, 2], // after "06", before the space added
    ['+33612', 3, 3], // after "+33"
    ['06 12', 0, 0], // at the start
  ])('places the caret of %s at %i at %i', (typed, caret, expected) => {
    expect(caretAfterFormat(typed, caret, formatPhoneInput(typed))).toBe(expected);
  });

  it('keeps the caret at the end when digits beyond the number are cut', () => {
    expect(caretAfterFormat('06123456789', 11, '06 12 34 56 78')).toBe(14);
  });
});
