import { useTranslation } from 'react-i18next';
import { useLongWait } from '../../common/useLongWait';
import { BrandScreen } from '../../ui/BrandScreen';
import { LoadingScreen } from '../../ui/LoadingScreen';
import { RetryCard } from '../../ui/RetryCard';

/**
 * Shown while the app opens, until the back end tells who is signed in: the wait, which is long when the server was
 * asleep, or, once it [failed], the error with a way to try again.
 */
export function OpeningScreen({ failed, onRetry }: { failed: boolean; onRetry: () => void }) {
  const { t } = useTranslation();
  const longWait = useLongWait(!failed);

  if (failed) {
    return (
      <BrandScreen brand="app.title">
        <RetryCard title={t('server.unreachable.title')} text={t('server.unreachable.text')} onRetry={onRetry} />
      </BrandScreen>
    );
  }
  return <LoadingScreen brand="app.title" text={longWait ? t('server.waking') : t('server.loading')} />;
}
