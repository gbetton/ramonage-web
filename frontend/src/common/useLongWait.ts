import { useEffect, useState } from 'react';

/** The wait after which the server is told to be waking up, as in the Android app. */
export const LONG_WAIT_MS = 3000;

/** Whether [waiting] has been true for more than 3 seconds in a row. */
export function useLongWait(waiting: boolean): boolean {
  const [long, setLong] = useState(false);
  useEffect(() => {
    if (!waiting) {
      return undefined;
    }
    const timer = setTimeout(() => {
      setLong(true);
    }, LONG_WAIT_MS);
    return () => {
      clearTimeout(timer);
      setLong(false);
    };
  }, [waiting]);
  return waiting && long;
}
