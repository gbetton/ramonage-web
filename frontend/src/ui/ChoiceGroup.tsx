import { useId } from 'react';
import styles from './ChoiceGroup.module.css';

interface ChoiceGroupProps<T extends string> {
  legend: string;
  hint?: string;
  choices: readonly { value: T; label: string }[];
  selected: readonly T[];
  onToggle: (value: T) => void;
}

/** Toggle buttons, one per choice, highlighted when selected: what touching one does is up to [onToggle]. */
export function ChoiceGroup<T extends string>({ legend, hint, choices, selected, onToggle }: ChoiceGroupProps<T>) {
  const hintId = useId();
  return (
    <fieldset className={styles.group} aria-describedby={hint === undefined ? undefined : hintId}>
      <legend className={styles.legend}>{legend}</legend>
      {hint !== undefined && (
        <span id={hintId} className={styles.hint}>
          {hint}
        </span>
      )}
      <div className={styles.choices}>
        {choices.map((choice) => (
          <button
            key={choice.value}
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
    </fieldset>
  );
}
