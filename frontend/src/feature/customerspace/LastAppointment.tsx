import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { CalendarIcon } from '../../ui/CalendarIcon';
import { Tags } from '../../ui/Tags';
import textLink from '../../ui/TextLink.module.css';
import { PAST_APPOINTMENTS_PATH } from './customerSpacePaths';
import styles from './LastAppointment.module.css';
import type { SpaceCustomer } from './useSpaceCustomer';
import { visitText } from './visitText';

/** When the last visit took place and what for, on a line, with a link to all the past ones, or that there was none. */
export function LastAppointment({ appointment }: { appointment: SpaceCustomer['lastAppointment'] }) {
  const { t } = useTranslation();
  return (
    <div className={styles.past}>
      <div className={styles.appointment}>
        <CalendarIcon />
        <span>{t('customerSpace.lastAppointment')}</span>{' '}
        <strong>
          {appointment === undefined
            ? t('appointments.customerDates.none')
            : visitText(t, new Date(appointment.startsAt))}
        </strong>{' '}
        {appointment !== undefined && (
          <Tags labels={appointment.services.map((kind) => t(`services.${kind}.name`))} tone="ember" />
        )}
      </div>
      {appointment !== undefined && (
        <Link to={PAST_APPOINTMENTS_PATH} className={textLink.alone}>
          {t('customerSpace.past.open')}
        </Link>
      )}
    </div>
  );
}
