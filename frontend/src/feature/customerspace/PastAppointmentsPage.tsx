import { useTranslation } from 'react-i18next';
import { Tags } from '../../ui/Tags';
import styles from './PastAppointmentsPage.module.css';
import { SpaceLoadError } from './SpaceLoadError';
import { SpaceScreen } from './SpaceScreen';
import { SpaceTitle } from './SpaceTitle';
import { usePastAppointments, type SpaceAppointment } from './usePastAppointments';
import { visitTextInYear, visitYear } from './visitText';

/** All the visits that the signed-in customer has had, under the year of each. */
export function PastAppointmentsPage() {
  const { t } = useTranslation();
  return (
    <SpaceScreen>
      {() => (
        <>
          <SpaceTitle>{t('customerSpace.past.title')}</SpaceTitle>
          <PastAppointments />
        </>
      )}
    </SpaceScreen>
  );
}

function PastAppointments() {
  const { t } = useTranslation();
  const { data: appointments, isError, refetch } = usePastAppointments();

  if (appointments === undefined) {
    return isError ? (
      <SpaceLoadError
        text={t('customerSpace.past.loadError')}
        onRetry={() => {
          void refetch();
        }}
      />
    ) : (
      <p role="status" className={styles.text}>
        {t('server.loading')}
      </p>
    );
  }
  if (appointments.length === 0) {
    return <p className={styles.text}>{t('customerSpace.past.none')}</p>;
  }
  return byYear(appointments).map(([year, visits]) => (
    <section key={year} className={styles.year} aria-labelledby={`year-${year}`}>
      <h2 id={`year-${year}`} className={styles.yearTitle}>
        {year}
      </h2>
      <ul className={styles.visits}>
        {visits.map(({ startsAt, services }) => (
          <li key={startsAt} className={styles.visit}>
            <span className={styles.date}>{visitTextInYear(t, new Date(startsAt))}</span>
            <Tags labels={services.map((kind) => t(`services.${kind}.name`))} tone="ember" />
          </li>
        ))}
      </ul>
    </section>
  ));
}

/** The years with the appointments of each, in the order they are given. */
function byYear(appointments: readonly SpaceAppointment[]): [string, SpaceAppointment[]][] {
  const years = new Map<string, SpaceAppointment[]>();
  for (const appointment of appointments) {
    const year = visitYear(new Date(appointment.startsAt));
    years.set(year, [...(years.get(year) ?? []), appointment]);
  }
  return [...years];
}
