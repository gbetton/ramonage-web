/** The longest address allowed (RFC 5321). */
export const MAX_EMAIL_LENGTH = 254;

/** The longest display name allowed. */
export const MAX_NAME_LENGTH = 120;

/** A single address such as `name@domain.tld`, in lower case: the same rule as the back end. */
const EMAIL_PATTERN = /^[a-z0-9._%+-]+@[a-z0-9.-]+\.[a-z]{2,}$/;

/** Google addresses are case-insensitive: they are compared and stored in lower case. */
export function normalizeEmail(email: string): string {
  return email.trim().toLowerCase();
}

/** Whether the address, once normalized, can be an administrator's. */
export function isValidAdminEmail(email: string): boolean {
  const normalized = normalizeEmail(email);
  return normalized.length <= MAX_EMAIL_LENGTH && EMAIL_PATTERN.test(normalized);
}
