import type { components } from '../api/schema';

/** What the company does at a customer's. */
export type ServiceKind = components['schemas']['ServiceKind'];

/** The services of the company, in the order they are offered. */
export const SERVICE_KINDS: readonly ServiceKind[] = ['chimney-sweeping', 'roof-cleaning'];
