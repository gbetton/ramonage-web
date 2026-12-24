import styles from './Switch.module.css';

interface SwitchProps {
  checked: boolean;
  /** The id of the text that names it. */
  labelledBy: string;
  /** The id of the text that says what its state means. */
  describedBy: string;
  onClick: () => void;
}

/** Turns something on or off at once, without a form to save. */
export function Switch({ checked, labelledBy, describedBy, onClick }: SwitchProps) {
  return (
    <button
      type="button"
      role="switch"
      className={styles.switch}
      aria-checked={checked}
      aria-labelledby={labelledBy}
      aria-describedby={describedBy}
      onClick={onClick}
    >
      <span className={styles.track}>
        <span className={styles.knob} />
      </span>
    </button>
  );
}
