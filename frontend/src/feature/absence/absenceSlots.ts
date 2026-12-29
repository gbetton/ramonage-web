import { toIsoDate } from '../appointment/week';
import type { Absence } from './useAbsences';

/** The absences of the day, among those of its month. */
export function absencesOf(day: Date, absences: readonly Absence[]): Absence[] {
  const date = toIsoDate(day);
  return absences.filter((absence) => absence.date === date);
}
