/** Where a customer signs in with their email address and their password. */
export const CUSTOMER_SIGN_IN_PATH = '/espace-client/connexion';

/**
 * Where a customer asks for the link that lets them choose their first password, and where that link leads, with its
 * token after a #; the back end writes the same address (CustomerAccountEmails).
 */
export const CUSTOMER_PASSWORD_PATH = '/espace-client/mot-de-passe';

/** The same, to replace a forgotten password. */
export const CUSTOMER_FORGOTTEN_PASSWORD_PATH = '/espace-client/mot-de-passe-oublie';
