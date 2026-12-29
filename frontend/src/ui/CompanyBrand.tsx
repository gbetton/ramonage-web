import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { AppLogo } from './AppLogo';
import styles from './CompanyBrand.module.css';

/**
 * The logo and the name of the company, at the top of what the visitors and the customers see. They lead to the home
 * page, at [homePath], except on the home page itself, which gives none.
 */
export function CompanyBrand({ homePath }: { homePath?: string }) {
  const { t } = useTranslation();
  const brand = (
    <>
      <AppLogo size={28} />
      <span className={styles.name}>{t('company.name')}</span>
    </>
  );
  return homePath === undefined ? (
    <div className={styles.brand}>{brand}</div>
  ) : (
    <Link className={styles.link} to={homePath}>
      {brand}
    </Link>
  );
}
