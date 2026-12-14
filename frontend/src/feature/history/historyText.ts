import type { TFunction } from 'i18next';
import { timeText } from '../appointment/appointmentText';
import type { HistoryEntry } from './useHistory';

const day = new Intl.DateTimeFormat('fr-FR', { weekday: 'short', day: 'numeric', month: 'short' });

/** The text on one line: a move breaks only around its arrow. */
function unbroken(text: string): string {
  // No break at the spaces, nor after the dash of a range, which allows one: a word joiner follows it.
  return text.replaceAll(' ', '\u00a0').replaceAll('–', '–\u2060');
}

/** "jeu. 10 déc. 9 h": when an appointment starts. */
function startText(t: TFunction, startsAt: string): string {
  const date = new Date(startsAt);
  return unbroken(`${day.format(date)} ${timeText(t, date)}`);
}

/** "mar. 15 déc. 10 h – 11 h": when an appointment takes place. */
function slotText(t: TFunction, startsAt: string, durationMinutes: number): string {
  const start = new Date(startsAt);
  const end = new Date(start.getTime() + durationMinutes * 60_000);
  return unbroken(
    `${day.format(start)} ${t('appointments.timeRange', { start: timeText(t, start), end: timeText(t, end) })}`,
  );
}

/** Whether the entry moved an appointment to another start. */
function isMove(entry: HistoryEntry): boolean {
  return entry.subject === 'appointment' && entry.action === 'update' && entry.changedFields.includes('startsAt');
}

/** "Création", "Modification", "Déplacé", "Suppression". */
export function actionText(t: TFunction, entry: HistoryEntry): string {
  return isMove(entry) ? t('history.operations.action.move') : t(`history.operations.action.${entry.action}`);
}

/**
 * What the change did: the fields an update changed, such as "téléphone, adresse"; for an appointment, when it takes
 * place, or for a move, "jeu. 10 déc. 9 h → ven. 11 déc. 14 h". Null when there is nothing more to tell.
 */
export function detailText(t: TFunction, entry: HistoryEntry): string | null {
  const parts: string[] = [];
  if (isMove(entry) && entry.previousStartsAt !== undefined && entry.startsAt !== undefined) {
    parts.push(
      t('history.operations.move', {
        from: startText(t, entry.previousStartsAt),
        to: startText(t, entry.startsAt),
      }),
    );
  } else if (entry.action !== 'update' && entry.startsAt !== undefined && entry.durationMinutes !== undefined) {
    parts.push(slotText(t, entry.startsAt, entry.durationMinutes));
  }
  const fields = entry.changedFields
    .filter((field) => field !== 'startsAt')
    .map((field) => t(`history.operations.field.${field}`));
  if (fields.length > 0) {
    parts.push(fields.join(', '));
  }
  return parts.length === 0 ? null : parts.join(' · ');
}
