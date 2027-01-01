import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import styles from './AdminAccess.module.css';

/** The discreet way to the sign-in of the administrators, at [path], at the bottom of what everybody sees. */
export function AdminAccess({ path, dark = false }: { path: string; dark?: boolean }) {
  const { t } = useTranslation();
  return (
    <div className={dark ? styles.dark : styles.light}>
      <Link className={styles.link} to={path}>
        {t('company.adminSignIn')}
      </Link>
    </div>
  );
}
