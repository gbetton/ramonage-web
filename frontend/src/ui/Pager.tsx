import { useTranslation } from 'react-i18next';
import styles from './Pager.module.css';

interface PagerProps {
  /** What the pages are of, for screen readers. */
  label: string;
  /** The page shown, from 1. */
  page: number;
  /** How many pages there are. */
  pages: number;
  onChange: (page: number) => void;
}

/** The number of the page of a list, with an arrow to the previous one and another to the next one. */
export function Pager({ label, page, pages, onChange }: PagerProps) {
  const { t } = useTranslation();
  return (
    <nav className={styles.pages} aria-label={label}>
      <span className={styles.number}>{t('pager.page', { page, pages })}</span>
      <button
        type="button"
        className={styles.arrow}
        aria-label={t('pager.previous')}
        disabled={page <= 1}
        onClick={() => {
          onChange(page - 1);
        }}
      >
        <span aria-hidden="true">{t('pager.previousSymbol')}</span>
      </button>
      <button
        type="button"
        className={styles.arrow}
        aria-label={t('pager.next')}
        disabled={page >= pages}
        onClick={() => {
          onChange(page + 1);
        }}
      >
        <span aria-hidden="true">{t('pager.nextSymbol')}</span>
      </button>
    </nav>
  );
}
