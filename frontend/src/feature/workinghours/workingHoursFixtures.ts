import type { WorkingHours } from './useWorkingHours';

/** The working hours of a new instance, for the tests. */
export const defaultWorkingHours: WorkingHours = {
  morning: { start: '08:00', end: '12:00' },
  afternoon: { start: '13:00', end: '18:00' },
};
