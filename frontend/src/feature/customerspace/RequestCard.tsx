import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { Tags } from '../../ui/Tags';
import { APPOINTMENT_REQUEST_PATH } from './customerSpacePaths';
import styles from './RequestCard.module.css';
import { SlotList } from './SlotList';
import { SpaceField, SpaceFields } from './SpaceCard';
import type { SpaceCustomer } from './useSpaceCustomer';

/** The last request of the customer: waiting for an answer, or refused, with a link to choose another slot. */
export function RequestCard({ request }: { request: NonNullable<SpaceCustomer['appointmentRequest']> }) {
  const { t } = useTranslation();
  const isRefused = request.state === 'refused';
  return (
    <section className={styles.card} aria-labelledby="appointment-request-title">
      <Tags labels={[t(`customerSpace.request.state.${request.state}`)]} tone={isRefused ? 'stone' : 'ember'} />
      <h2 id="appointment-request-title" className={styles.title}>
        {t('customerSpace.request.title')}
      </h2>
      <SpaceFields>
        <SpaceField label={t('customerSpace.request.services', { count: request.services.length })}>
          {request.services.map((kind) => t(`services.${kind}.name`)).join(', ')}
        </SpaceField>
        <SpaceField label={t('customerSpace.request.slot', { count: request.slots.length })}>
          <SlotList slots={request.slots} />
        </SpaceField>
        {request.message !== undefined && (
          <SpaceField label={t('customerSpace.request.yourMessage')}>
            <span className={styles.message}>{request.message}</span>
          </SpaceField>
        )}
      </SpaceFields>
      <p className={styles.text}>{t(`customerSpace.request.text.${request.state}`, { count: request.slots.length })}</p>
      {isRefused && (
        <Link to={APPOINTMENT_REQUEST_PATH} className={styles.link}>
          {t('customerSpace.request.askAgain')}
        </Link>
      )}
    </section>
  );
}
