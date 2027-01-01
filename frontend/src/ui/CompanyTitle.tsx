import { useTranslation } from 'react-i18next';
import styles from './CompanyTitle.module.css';
import { PinIcon } from './PinIcon';

/** What the company does and the area it serves, the title of what the visitors see and of the customers' sign-in. */
export function CompanyTitle() {
  const { t } = useTranslation();
  return (
    <div className={styles.heading}>
      <h1 className={styles.title}>{t('company.title')}</h1>
      <p className={styles.areaServed}>
        <PinIcon />
        {t('company.areaServed')}
      </p>
    </div>
  );
}
