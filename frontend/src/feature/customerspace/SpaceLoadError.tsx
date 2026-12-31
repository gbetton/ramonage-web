import { useTranslation } from 'react-i18next';
import buttons from '../../ui/Button.module.css';
import styles from './SpaceLoadError.module.css';

/** Says what could not be loaded in a page of the space, with a button to try again. */
export function SpaceLoadError({ text, onRetry }: { text: string; onRetry: () => void }) {
  const { t } = useTranslation();
  return (
    <div role="alert" className={styles.error}>
      <p className={styles.text}>{text}</p>
      <button type="button" className={buttons.secondary} onClick={onRetry}>
        {t('server.retry')}
      </button>
    </div>
  );
}
