import { toIsoDate } from '../appointment/week';
import { toMinutes } from '../workinghours/workingHours';
import type { Absence } from './useAbsences';

/** The absences of the day, among those of its month. */
export function absencesOf(day: Date, absences: readonly Absence[]): Absence[] {
  const date = toIsoDate(day);
  return absences.filter((absence) => absence.date === date);
}

/**
 * The absence that covers the half hour starting at [minutes] of the day, if any: a whole day, or a slot that holds
 * it. The whole days come first, as the back end sorts them.
 */
export function absenceAt(dayAbsences: readonly Absence[], minutes: number): Absence | undefined {
  return dayAbsences.find(
    (absence) =>
      absence.start === undefined ||
      absence.end === undefined ||
      (toMinutes(absence.start) <= minutes && minutes < toMinutes(absence.end)),
  );
}
