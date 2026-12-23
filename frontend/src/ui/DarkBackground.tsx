import styles from './DarkBackground.module.css';

/** Shown while the public site loads: its background alone, as the wait is too short for a text. */
export function DarkBackground() {
  return <div className={styles.background} />;
}
