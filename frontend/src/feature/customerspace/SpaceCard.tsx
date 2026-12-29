import { useId, type ReactNode } from 'react';
import styles from './SpaceCard.module.css';

/** A part of the customer's record, in a white card: its title, with the [action] beside it if any, then its content. */
export function SpaceCard({ title, action, children }: { title: string; action?: ReactNode; children: ReactNode }) {
  const titleId = useId();
  return (
    <section className={styles.card} aria-labelledby={titleId}>
      <div className={styles.header}>
        <h2 id={titleId} className={styles.title}>
          {title}
        </h2>
        {action}
      </div>
      {children}
    </section>
  );
}

/** The {@link SpaceField}s of a card. */
export function SpaceFields({ children }: { children: ReactNode }) {
  return <dl className={styles.fields}>{children}</dl>;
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
