import { useTranslation } from 'react-i18next';
import styles from './CallLink.module.css';

/** Starts a call to the company, on a device that can. */
export function CallLink({ phone }: { phone: string }) {
  const { t } = useTranslation();
  return (
    <a className={styles.call} href={`tel:${phone.replaceAll(' ', '')}`}>
      <svg
        width="20"
        height="20"
        viewBox="0 0 24 24"
        fill="none"
        stroke="var(--color-ember-bright)"
        strokeWidth="2"
        strokeLinecap="round"
        strokeLinejoin="round"
        aria-hidden="true"
      >
        <path d="M5 4h4l2 5-2.5 1.5a11 11 0 0 0 5 5L15 13l5 2v4a1 1 0 0 1-1 1A15 15 0 0 1 4 5a1 1 0 0 1 1-1z" />
      </svg>
      {t('home.call', { phone })}
    </a>
  );
}
