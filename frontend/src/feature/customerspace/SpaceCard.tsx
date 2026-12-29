import { useId, type ReactNode } from 'react';
import styles from './SpaceCard.module.css';

/** A part of the customer's record, in a white card: its title, then its {@link SpaceField}s. */
export function SpaceCard({ title, children }: { title: string; children: ReactNode }) {
  const titleId = useId();
  return (
    <section className={styles.card} aria-labelledby={titleId}>
      <h2 id={titleId} className={styles.title}>
        {title}
      </h2>
      <dl className={styles.fields}>{children}</dl>
    </section>
  );
}

/** A label and its value. */
export function SpaceField({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className={styles.field}>
      <dt>{label}</dt>
      <dd>{children}</dd>
    </div>
  );
}
