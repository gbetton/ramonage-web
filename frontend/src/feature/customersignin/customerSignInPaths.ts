/** Where a customer signs in with their email address and their password. */
export const CUSTOMER_SIGN_IN_PATH = '/espace-client/connexion';

/**
 * Starts the sign-in with Google on the back end, which comes back to the customer space or, on failure, to the
 * sign-in, with the reason in the `erreur` parameter (CustomerGoogleSignIn).
 */
export const CUSTOMER_GOOGLE_SIGN_IN_URL = '/oauth2/authorization/google-customer';

/**
 * Where a customer asks for the link that lets them choose their first password, and where that link leads, with its
 * token after a #; the back end writes the same address (CustomerAccountEmails).
 */
export const CUSTOMER_PASSWORD_PATH = '/espace-client/mot-de-passe';

/** The same, to replace a forgotten password. */
export const CUSTOMER_FORGOTTEN_PASSWORD_PATH = '/espace-client/mot-de-passe-oublie';
