import { useTranslation } from 'react-i18next';
import styles from './WelcomePage.module.css';

/** The first page after signing in, until the first screen of the app (the customers) takes its place. */
export function WelcomePage() {
  const { t } = useTranslation();
  return (
    <div>
      <h1 className={styles.title}>{t('welcome.title')}</h1>
      <p className={styles.text}>{t('welcome.text')}</p>
    </div>
  );
}
