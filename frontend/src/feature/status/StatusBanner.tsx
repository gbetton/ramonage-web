import { useTranslation } from 'react-i18next';
import { useStatus } from './useStatus';

/** Shows whether the back end answers; a placeholder until the first screens are designed. */
export function StatusBanner() {
  const { t } = useTranslation();
  const { data, isPending, isError } = useStatus();

  if (isPending) {
    return <p role="status">{t('status.loading')}</p>;
  }
  if (isError) {
    return <p role="alert">{t('status.error')}</p>;
  }
  return <p role="status">{t('status.up', { version: data.version })}</p>;
}
