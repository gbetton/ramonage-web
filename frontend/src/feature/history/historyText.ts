import type { TFunction } from 'i18next';
import { inFrance } from '../../common/franceTime';
import { timeText } from '../../common/dateText';
import type { HistoryEntry } from './useHistory';

const day = new Intl.DateTimeFormat('fr-FR', { weekday: 'short', day: 'numeric', month: 'short' });

/** The text on one line: a move breaks only around its arrow. */
function unbroken(text: string): string {
  // No break at the spaces, nor after the dash of a range, which allows one: a word joiner follows it.
  return text.replaceAll(' ', '\u00a0').replaceAll('–', '–\u2060');
}

/** "jeu. 10 déc. 9 h": when an appointment starts. */
function startText(t: TFunction, startsAt: string): string {
  const date = inFrance(startsAt);
  return unbroken(`${day.format(date)} ${timeText(t, date)}`);
}

/** "mar. 15 déc. 10 h – 11 h": when an appointment takes place. */
function slotText(t: TFunction, startsAt: string, durationMinutes: number): string {
  const start = inFrance(startsAt);
  const end = new Date(start.getTime() + durationMinutes * 60_000);
  return unbroken(
    `${day.format(start)} ${t('appointments.timeRange', { start: timeText(t, start), end: timeText(t, end) })}`,
  );
}

/**
 * How the API names who is no administrator, where it gives the address of one: the customer who changed their own
 * record, and the app by itself, such as when it deletes an inactive customer.
 */
const NAMED_AUTHORS = {
  customer: 'history.operations.byCustomer',
  automatic: 'history.operations.byApp',
} as const;

function isNamedAuthor(author: string): author is keyof typeof NAMED_AUTHORS {
  return Object.hasOwn(NAMED_AUTHORS, author);
}

/** Who made a change: the address of an administrator, "Client" or "Automatique". */
export function authorText(t: TFunction, author: string): string {
  return isNamedAuthor(author) ? t(NAMED_AUTHORS[author]) : author;
}

/**
 * The author to ask the API for, from the text of the filter: {@link authorText} the other way round. As the API does
 * for an address, a part of "Client" or "Automatique" is enough, unless the address of one of the known authors holds
 * it too.
 */
export function authorQuery(t: TFunction, text: string, authors: readonly string[]): string {
  const addresses = authors.filter((author) => !isNamedAuthor(author));
  const named = Object.keys(NAMED_AUTHORS).find((author) => meansLabel(text, authorText(t, author), addresses));
  return named ?? text;
}

/** Whether the text of the filter asks for the deleted customers: a part of "Client supprimé" that no known name holds. */
export function asksDeletedCustomers(t: TFunction, text: string, names: readonly string[]): boolean {
  return meansLabel(text, t('history.operations.deletedCustomer'), names);
}

/** Whether the text typed is a part of the label, and of none of the values known, ignoring the case. */
function meansLabel(text: string, label: string, values: readonly string[]): boolean {
  const typed = text.trim().toLowerCase();
  const holdsIt = (value: string) => value.toLowerCase().includes(typed);
  return typed !== '' && holdsIt(label) && !values.some(holdsIt);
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
