import { describe, expect, it } from 'vitest';
import { passwordError } from './password';

/** The same cases as CustomerPasswordsTest of the back end. */
describe('passwordError', () => {
  it.each(['Ramonage7', 'ramonage-7', 'RAMONAGE 7', 'Ramonage!', 'Été-doux', 'Ab1😀😀😀😀😀', `Aa1${'a'.repeat(69)}`])(
    'accepts %s',
    (password) => {
      expect(passwordError(password)).toBeUndefined();
    },
  );

  it.each([
    ['', 'passwordTooShort'],
    ['Abcde-7', 'passwordTooShort'],
    ['Ab1😀😀😀😀', 'passwordTooShort'],
    ['ramonage', 'passwordTooSimple'],
    ['ramonage7', 'passwordTooSimple'],
    ['RAMONAGE7', 'passwordTooSimple'],
    ['1234-5678', 'passwordTooSimple'],
    [`Aa1${'a'.repeat(70)}`, 'passwordTooLong'],
    [`Aa1${'é'.repeat(35)}`, 'passwordTooLong'],
  ])('refuses "%s": %s', (password, error) => {
    expect(passwordError(password)).toBe(error);
  });
});
