import { useTranslation } from 'react-i18next';
import brandScreen from './BrandScreen.module.css';
import buttons from './Button.module.css';
import styles from './RetryCard.module.css';

/** Says on a [BrandScreen] what could not be opened, with a button to try again. */
export function RetryCard({ title, text, onRetry }: { title: string; text: string; onRetry: () => void }) {
  const { t } = useTranslation();
  return (
    <div className={brandScreen.messageCard}>
      <div role="alert">
        <h1 className={styles.title}>{title}</h1>
        <p className={styles.text}>{text}</p>
      </div>
      <button type="button" className={buttons.light} onClick={onRetry}>
        {t('server.retry')}
      </button>
    </div>
  );
}
