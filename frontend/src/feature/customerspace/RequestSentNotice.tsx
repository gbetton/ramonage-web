import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import styles from './RequestSentNotice.module.css';

/** Long enough to be read. The card of the request, under it, keeps telling that it waits. */
export const NOTICE_MS = 5000;

/** Says that the request is sent, then goes away by itself. */
export function RequestSentNotice() {
  const { t } = useTranslation();
  const [shown, setShown] = useState(true);

  useEffect(() => {
    const timer = setTimeout(() => {
      setShown(false);
    }, NOTICE_MS);
    return () => {
      clearTimeout(timer);
    };
  }, []);

  return (
    shown && (
      <p role="status" className={styles.notice}>
        {t('customerSpace.request.sent')}
      </p>
    )
  );
}
