import { useTranslation } from 'react-i18next';
import { useRouteError } from 'react-router';
import { AreaUnavailableError } from '../common/area';
import { BrandScreen, type Brand } from './BrandScreen';
import { RetryCard } from './RetryCard';

/**
 * Shown in place of an area that could not be downloaded. Trying again reloads the page: after a new version is
 * deployed, only the new entry page knows the files to download. Any other error is left to the router.
 */
export function AreaErrorScreen({ brand }: { brand: Brand }) {
  const { t } = useTranslation();
  const error = useRouteError();

  if (!(error instanceof AreaUnavailableError)) {
    throw error;
  }
  return (
    <BrandScreen brand={brand}>
      <RetryCard
        title={t('areaUnavailable.title')}
        text={t('areaUnavailable.text')}
        onRetry={() => {
          window.location.reload();
        }}
      />
    </BrandScreen>
  );
}
