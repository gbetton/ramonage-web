import { useTranslation } from 'react-i18next';
import styles from './AppointmentsPage.module.css';

interface WeekArrowProps {
  to: 'previous' | 'next';
  onClick: () => void;
}

/** The button that shows the week before or after. */
export function WeekArrow({ to, onClick }: WeekArrowProps) {
  const { t } = useTranslation();
  return (
    <button type="button" className={styles.arrow} aria-label={t(`appointments.${to}Week`)} onClick={onClick}>
      <span aria-hidden="true">{t(`appointments.${to}Symbol`)}</span>
    </button>
  );
}
