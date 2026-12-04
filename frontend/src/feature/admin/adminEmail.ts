import { isValidEmail } from '../../common/email';

export { MAX_EMAIL_LENGTH, normalizeEmail } from '../../common/email';

/** The longest display name allowed. */
export const MAX_NAME_LENGTH = 120;

/** Whether the address, once normalized, can be an administrator's. */
export function isValidAdminEmail(email: string): boolean {
  return isValidEmail(email);
}
