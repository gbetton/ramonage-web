import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { longDateText, timeText } from '../../common/dateText';
import { inFrance } from '../../common/franceTime';
import { savedAppointmentPath } from '../appointment/appointmentPaths';
import styles from './AnswerNotice.module.css';
import type { AnswerOutcome } from './useAnswerRequest';

/** Says above the requests what came of the last answer: in green once done, else in red. */
export function AnswerNotice({ outcome }: { outcome: AnswerOutcome }) {
  const { t } = useTranslation();
  const { kind, name } = outcome;
  if (kind === 'refused') {
    return (
      <p role="status" className={styles.success}>
        {t('appointmentRequests.answer.refused', { name })}
      </p>
    );
  }
  if (kind !== 'accepted') {
    return (
      <p role="alert" className={styles.error}>
        {t(`appointmentRequests.answer.${kind}`, { name })}
      </p>
    );
  }
  const start = inFrance(outcome.appointment.startsAt);
  return (
    <p role="status" className={styles.success}>
      {t('appointmentRequests.answer.accepted', { name, date: longDateText(start), time: timeText(t, start) })}{' '}
      <Link to={savedAppointmentPath(outcome.appointment)} className={styles.link}>
        {t('appointmentRequests.answer.showAppointment')}
      </Link>
    </p>
  );
}
