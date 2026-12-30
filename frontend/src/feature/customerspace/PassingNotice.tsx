import { useEffect, useState, type ReactNode } from 'react';
import styles from './PassingNotice.module.css';

/** Long enough to be read. The page keeps showing what was done, such as a request that waits. */
export const NOTICE_MS = 5000;

/** Says that something is done, such as a request sent, then goes away by itself. */
export function PassingNotice({ children }: { children: ReactNode }) {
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
        {children}
      </p>
    )
  );
}
