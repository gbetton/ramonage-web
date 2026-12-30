import { useTranslation } from 'react-i18next';
import { timeText } from '../../common/dateText';
import { inFrance } from '../../common/franceTime';
import { suggestedDayText } from '../appointment/appointmentText';
import styles from './SlotChoice.module.css';
import type { RequestedSlot } from './useAppointmentRequests';

interface SlotChoiceProps {
  /** In order of preference. */
  slots: readonly RequestedSlot[];
  /** The place of the slot chosen, from 0, or -1 without any. */
  chosen: number;
  onChoose: (index: number) => void;
}

/** The slots of a request, one of which can be chosen among those still free. */
export function SlotChoice({ slots, chosen, onChoose }: SlotChoiceProps) {
  const { t } = useTranslation();
  return (
    <div role="group" aria-label={t('appointmentRequests.slots')} className={styles.slots}>
      {slots.map(({ startsAt, durationMinutes, state }, index) => {
        const start = inFrance(startsAt);
        const end = inFrance(new Date(new Date(startsAt).getTime() + durationMinutes * 60_000));
        return (
          <button
            key={startsAt}
            type="button"
            className={index === chosen ? styles.chosen : styles.slot}
            aria-pressed={index === chosen}
            disabled={state !== 'free'}
            onClick={() => {
              onChoose(index);
            }}
          >
            {t('appointmentRequests.slot', {
              day: suggestedDayText(start),
              time: t('appointments.timeRange', { start: timeText(t, start), end: timeText(t, end) }),
            })}{' '}
            <span className={styles.info}>
              {state === 'free'
                ? t('appointmentRequests.choice', { count: index + 1, ordinal: true })
                : t(`appointmentRequests.${state}`)}
            </span>
          </button>
        );
      })}
    </div>
  );
}
