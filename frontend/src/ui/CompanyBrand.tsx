import { useTranslation } from 'react-i18next';
import { AppLogo } from './AppLogo';
import styles from './CompanyBrand.module.css';

/** The logo and the name of the company, at the top of what the visitors and the customers see. */
export function CompanyBrand() {
  const { t } = useTranslation();
  return (
    <div className={styles.brand}>
      <AppLogo size={28} />
      <span className={styles.name}>{t('company.name')}</span>
    </div>
  );
}
