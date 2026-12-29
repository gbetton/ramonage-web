import { useTranslation } from 'react-i18next';
import { hoursText } from '../../common/dateText';
import { parseIsoDate } from '../../common/week';
import { toMinutes } from '../workinghours/workingHours';
import { dayAndMonthText, suggestedDayText } from './appointmentText';
import styles from './NextSlots.module.css';
import type { SuggestedSlot } from './proximity';
import type { NextSlots as Suggestions } from './useNextSlots';

interface NextSlotsProps {
  id: string;
  suggestions: Suggestions;
  onPick: (slot: SuggestedSlot) => void;
}

/** The next slots proposed, side by side: a click fills in the day and the start. Without any, their place says why. */
export function NextSlots({ id, suggestions: { slots, searching, lastDay }, onPick }: NextSlotsProps) {
  const { t } = useTranslation();

  function slotText(slot: SuggestedSlot) {
    const minutes = toMinutes(slot.time);
    return t('appointments.nextSlots.slot', {
      day: suggestedDayText(parseIsoDate(slot.date) ?? new Date()),
      time: hoursText(t, Math.floor(minutes / 60), minutes % 60),
    });
  }

  return (
    <div role="group" aria-labelledby={`${id}-title`} className={styles.nextSlots}>
      <span id={`${id}-title`} className={styles.title}>
        {t('appointments.nextSlots.title')}
      </span>
      {/* Read out when a slot is found, once the roads are known. */}
      <div className={styles.choices} aria-live="polite">
        {slots.map((slot) => (
          <button
            key={`${slot.date} ${slot.time}`}
            type="button"
            className={styles.slot}
            onClick={() => {
              onPick(slot);
            }}
          >
            {slotText(slot)}
          </button>
        ))}
        {slots.length === 0 && (
          <p className={styles.unavailable}>
            {searching
              ? t('appointments.nextSlots.searching')
              : t('appointments.nextSlots.none', { date: dayAndMonthText(lastDay) })}
          </p>
        )}
      </div>
    </div>
  );
}
