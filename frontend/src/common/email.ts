/** The longest address allowed (RFC 5321). */
export const MAX_EMAIL_LENGTH = 254;

/** A single address such as `name@domain.tld`, in lower case: the same rule as the back end. */
const EMAIL_PATTERN = /^[a-z0-9._%+-]+@[a-z0-9.-]+\.[a-z]{2,}$/;

/** Addresses are compared and stored in lower case, without spaces around. */
export function normalizeEmail(email: string): string {
  return email.trim().toLowerCase();
}

/** Whether the address, once normalized, is valid. */
export function isValidEmail(email: string): boolean {
  const normalized = normalizeEmail(email);
  return normalized.length <= MAX_EMAIL_LENGTH && EMAIL_PATTERN.test(normalized);
}

/** Whether the address is one of Gmail, so surely a Google account; other addresses can be one too, without a sign of it. */
export function isGmailAddress(email: string): boolean {
  return isValidEmail(email) && normalizeEmail(email).endsWith('@gmail.com');
}
