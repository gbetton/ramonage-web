import { useTranslation } from 'react-i18next';
import { usePlanningSettings } from '../planning/usePlanningSettings';
import { toMinutes } from '../workinghours/workingHours';
import { hoursText } from '../../common/dateText';
import { dayAndMonthText, suggestedDayText } from './appointmentText';
import styles from './NextSlots.module.css';
import type { SuggestedSlot } from './proximity';
import type { NextSlots as Suggestions, Suggestion } from './useNextSlots';
import { parseIsoDate } from '../../common/week';

interface NextSlotsProps {
  id: string;
  suggestions: Suggestions;
  /** Up to how many kilometers or minutes another appointment is near. */
  nearness: number;
  onPick: (slot: SuggestedSlot) => void;
}

/**
 * The earliest free slot, in orange like a free slot, and the earliest near another appointment, in green like a near
 * slot, side by side: a click fills in the day and the start. When a suggestion cannot be given, its place says why.
 */
export function NextSlots({ id, suggestions, nearness, onPick }: NextSlotsProps) {
  const { t } = useTranslation();
  // The distance until the settings are known, as on a new account.
  const travel = usePlanningSettings().data?.travel ?? 'distance';
  const lastDay = dayAndMonthText(suggestions.lastDay);

  function slotText(slot: SuggestedSlot) {
    const minutes = toMinutes(slot.time);
    return t('appointments.nextSlots.slot', {
      day: suggestedDayText(parseIsoDate(slot.date) ?? new Date()),
      time: hoursText(t, Math.floor(minutes / 60), minutes % 60),
    });
  }

  function statusText(suggestion: Exclude<Suggestion, { kind: 'slot' }>, none: string) {
    switch (suggestion.kind) {
      case 'none':
        return none;
      case 'searching':
        return t('appointments.nextSlots.searching');
      case 'noCustomer':
        return t('appointments.nextSlots.noCustomer');
    }
  }

  function choice(suggestion: Suggestion, label: string, none: string, className: string) {
    if (suggestion.kind === 'slot') {
      return (
        <button
          type="button"
          className={className}
          onClick={() => {
            onPick(suggestion.slot);
          }}
        >
          <span className={styles.label}>{label}</span> <span className={styles.slot}>{slotText(suggestion.slot)}</span>
        </button>
      );
    }
    return (
      <p className={styles.unavailable}>
        <span className={styles.label}>{label}</span>{' '}
        <span className={styles.status}>{statusText(suggestion, none)}</span>
      </p>
    );
  }

  return (
    <div role="group" aria-labelledby={`${id}-title`} className={styles.nextSlots}>
      <span id={`${id}-title`} className={styles.title}>
        {t('appointments.nextSlots.title')}
      </span>
      {/* Read out when a suggestion is found, once the roads are known. */}
      <div className={styles.choices} aria-live="polite">
        {choice(
          suggestions.earliest,
          t('appointments.nextSlots.earliest'),
          t('appointments.nextSlots.none', { date: lastDay }),
          styles.earliest,
        )}
        {choice(
          suggestions.near,
          t('appointments.nextSlots.near', { nearness: t(`appointments.nearness.${travel}`, { count: nearness }) }),
          t('appointments.nextSlots.noneNear', { date: lastDay }),
          styles.near,
        )}
      </div>
    </div>
  );
}
