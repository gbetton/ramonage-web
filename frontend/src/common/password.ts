/** Lower case, upper case, digits, and everything else. */
const KINDS = [/\p{Ll}/u, /\p{Lu}/u, /\p{Nd}/u, /[^\p{Ll}\p{Lu}\p{Nd}]/u];

export type PasswordError = 'passwordTooShort' | 'passwordTooSimple' | 'passwordTooLong';

/** Why a customer cannot choose this password, if so: the same rule as the back end (CustomerPasswords). */
export function passwordError(password: string): PasswordError | undefined {
  // As the back end reads it: an accent is written in one character, whatever the keyboard.
  const normalized = password.normalize('NFC');
  if (Array.from(normalized).length < 8) {
    return 'passwordTooShort';
  }
  if (KINDS.filter((kind) => kind.test(normalized)).length < 3) {
    return 'passwordTooSimple';
  }
  // What the hash reads, in bytes: an accented letter takes two.
  return new TextEncoder().encode(normalized).length > 72 ? 'passwordTooLong' : undefined;
}
