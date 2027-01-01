import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import styles from './Back.module.css';

function BackContent() {
  const { t } = useTranslation();
  return (
    <>
      <svg
        width="18"
        height="18"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        strokeWidth="2"
        strokeLinecap="round"
        strokeLinejoin="round"
        aria-hidden="true"
      >
        <path d="M15 5l-7 7 7 7" />
      </svg>
      {t('company.back')}
    </>
  );
}

/** Goes back to the page at [to], from the top of a panel (see CompanyPanelLayout). */
export function BackLink({ to }: { to: string }) {
  return (
    <Link className={styles.back} to={to}>
      <BackContent />
    </Link>
  );
}

/** The same, to an earlier step of the same page. */
export function BackButton({ onClick }: { onClick: () => void }) {
  return (
    <button type="button" className={styles.back} onClick={onClick}>
      <BackContent />
    </button>
  );
}
