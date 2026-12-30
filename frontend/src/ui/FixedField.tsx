import { useId, type ReactNode } from 'react';
import { CalendarIcon } from './CalendarIcon';
import styles from './FixedField.module.css';

interface FixedFieldProps {
  label: string;
  value: string;
  /** Why it cannot be changed, and what to do about it. */
  children: ReactNode;
}

/** A value of a form that an appointment keeps from being changed: a text instead of a field, with the reason. */
export function FixedField({ label, value, children }: FixedFieldProps) {
  const id = useId();
  return (
    <div role="group" className={styles.field} aria-labelledby={`${id}-label`} aria-describedby={`${id}-reason`}>
      <span id={`${id}-label`} className={styles.label}>
        {label}
      </span>
      <span className={styles.value}>{value}</span>
      {/* Read out when it takes the place of the field, once the back end has refused the change. */}
      <div role="status" className={styles.notice}>
        <span className={styles.icon}>
          <CalendarIcon />
        </span>
        <span id={`${id}-reason`}>{children}</span>
      </div>
    </div>
  );
}
