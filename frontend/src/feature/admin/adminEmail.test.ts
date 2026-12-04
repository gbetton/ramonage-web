import { describe, expect, it } from 'vitest';
import { isValidAdminEmail, normalizeEmail } from './adminEmail';

describe('adminEmail', () => {
  it('compares addresses in lower case, without spaces around', () => {
    expect(normalizeEmail('  Secretariat@Example.COM ')).toBe('secretariat@example.com');
  });

  it.each(['secretariat@example.com', 'Prenom.Nom+test@gmail.com', ' alex@example.fr '])('accepts %s', (email) => {
    expect(isValidAdminEmail(email)).toBe(true);
  });

  it.each(['', 'secretariat', 'secretariat@example', 'secré@example.com', 'a b@example.com', 'a@b@example.com'])(
    'refuses "%s"',
    (email) => {
      expect(isValidAdminEmail(email)).toBe(false);
    },
  );

  it('refuses an address longer than 254 characters', () => {
    expect(isValidAdminEmail(`${'a'.repeat(242)}@example.com`)).toBe(true);
    expect(isValidAdminEmail(`${'a'.repeat(243)}@example.com`)).toBe(false);
  });
});
