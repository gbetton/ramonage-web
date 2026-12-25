import type { components } from '../api/schema';

export type InsertType = components['schemas']['InsertType'];

/** The insert types, in the order they are offered and shown. */
export const INSERT_TYPES: readonly InsertType[] = ['wood', 'gas', 'oil'];
