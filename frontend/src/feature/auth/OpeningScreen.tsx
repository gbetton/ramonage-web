import { useTranslation } from 'react-i18next';
import { useLongWait } from '../../common/useLongWait';
import spinner from '../../ui/Spinner.module.css';
import { AuthScreen } from './AuthScreen';
import styles from './SignInPage.module.css';

/**
 * Shown while the app opens, until the back end tells who is signed in: the wait, which is long when the server was
 * asleep, or, once it [failed], the error with a way to try again.
 */
export function OpeningScreen({ failed, onRetry }: { failed: boolean; onRetry: () => void }) {
  const { t } = useTranslation();
  const longWait = useLongWait(!failed);

  return (
    <AuthScreen>
      {failed ? (
        <div className={styles.unreachable}>
          <div role="alert">
            <h1 className={styles.unreachableTitle}>{t('server.unreachable.title')}</h1>
            <p className={styles.intro}>{t('server.unreachable.text')}</p>
          </div>
          <button type="button" className={styles.retry} onClick={onRetry}>
            {t('server.retry')}
          </button>
        </div>
      ) : (
        <div className={styles.opening}>
          <span className={spinner.onDark} aria-hidden="true" />
          <span role="status">{longWait ? t('server.waking') : t('server.loading')}</span>
        </div>
      )}
    </AuthScreen>
  );
}
