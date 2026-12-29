import type { components } from '../api/schema';

export type HeatingSystemType = components['schemas']['HeatingSystemType'];

/** The heating systems, in the order they are offered and shown. */
export const HEATING_SYSTEMS: readonly HeatingSystemType[] = [
  'wood-stove',
  'insert',
  'open-fireplace',
  'oil-stove',
  'oil-boiler',
  'range-cooker',
  'cesa',
];
