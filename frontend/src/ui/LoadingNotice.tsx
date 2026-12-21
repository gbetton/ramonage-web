import { useTranslation } from 'react-i18next';
import { useLongWait } from '../common/useLongWait';
import styles from './LoadingNotice.module.css';
import spinner from './Spinner.module.css';
import hidden from './VisuallyHidden.module.css';

/**
 * Says that a page is [loading]: to screen readers at once, as the gray outlines of the content say it to the eye, and
 * in a band once the wait is long, since the server is then waking up. Always in the page, so that it is announced.
 */
export function LoadingNotice({ loading }: { loading: boolean }) {
  const { t } = useTranslation();
  const longWait = useLongWait(loading);

  return (
    <div role="status" className={longWait ? styles.notice : hidden.visuallyHidden}>
      {longWait && <span className={spinner.spinner} aria-hidden="true" />}
      {longWait ? t('server.waking') : loading && t('server.loading')}
    </div>
  );
}
