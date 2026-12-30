import { useEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { longDateText, timeText } from '../../common/dateText';
import { inFrance } from '../../common/franceTime';
import { savedAppointmentPath } from '../appointment/appointmentPaths';
import styles from './AnswerNotice.module.css';
import type { AnswerOutcome } from './useAnswerRequest';

/**
 * Says above the requests what came of the last answer: in green once done, else in red. The page goes up to it, as the
 * request answered may be far below, on a phone above all.
 */
export function AnswerNotice({ outcome }: { outcome: AnswerOutcome }) {
  const { t } = useTranslation();
  const { kind, name } = outcome;
  const notice = useRef<HTMLParagraphElement>(null);

  useEffect(() => {
    notice.current?.scrollIntoView({ block: 'nearest' });
  }, [outcome]);

  if (kind === 'refused') {
    return (
      <p ref={notice} role="status" className={styles.success}>
        {t('appointmentRequests.answer.refused', { name })}
      </p>
    );
  }
  if (kind !== 'accepted') {
    return (
      <p ref={notice} role="alert" className={styles.error}>
        {t(`appointmentRequests.answer.${kind}`, { name })}
      </p>
    );
  }
  const start = inFrance(outcome.appointment.startsAt);
  return (
    <p ref={notice} role="status" className={styles.success}>
      {t('appointmentRequests.answer.accepted', { name, date: longDateText(start), time: timeText(t, start) })}{' '}
      <Link to={savedAppointmentPath(outcome.appointment)} className={styles.link}>
        {t('appointmentRequests.answer.showAppointment')}
      </Link>
    </p>
  );
}
