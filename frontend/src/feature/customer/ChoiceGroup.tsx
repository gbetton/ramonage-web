import type { ReactNode } from 'react';
import styles from './ChoiceGroup.module.css';

interface ChoiceGroupProps<T extends string> {
  /** The id of the first button, to put the focus on the group. */
  id: string;
  legend: string;
  hint?: string;
  choices: readonly { value: T; label: string }[];
  selected: readonly T[];
  onToggle: (value: T) => void;
  /** The message under the group when nothing valid is chosen, with its id. */
  error?: { id: string; message: ReactNode } | undefined;
}

/** Toggle buttons, one per choice, highlighted when selected: what touching one does is up to [onToggle]. */
export function ChoiceGroup<T extends string>({
  id,
  legend,
  hint,
  choices,
  selected,
  onToggle,
  error,
}: ChoiceGroupProps<T>) {
  const hintId = `${id}-hint`;
  const describedBy = [hint === undefined ? undefined : hintId, error?.id].filter(Boolean).join(' ');
  return (
    <fieldset className={styles.group} aria-describedby={describedBy === '' ? undefined : describedBy}>
      <legend className={styles.legend}>{legend}</legend>
      {hint !== undefined && (
        <span id={hintId} className={styles.hint}>
          {hint}
        </span>
      )}
      <div className={styles.choices}>
        {choices.map((choice, index) => (
          <button
            key={choice.value}
            id={index === 0 ? id : undefined}
            type="button"
            className={styles.choice}
            aria-pressed={selected.includes(choice.value)}
            onClick={() => {
              onToggle(choice.value);
            }}
          >
            {choice.label}
          </button>
        ))}
      </div>
      {error !== undefined && (
        <span id={error.id} className={styles.error}>
          {error.message}
        </span>
      )}
    </fieldset>
  );
}
