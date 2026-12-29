import { useId } from 'react';
import styles from './ChoiceGroup.module.css';

interface ChoiceGroupProps<T extends string> {
  /** Given to the first choice, to put the focus on the group. */
  id?: string;
  legend: string;
  hint?: string;
  choices: readonly { value: T; label: string }[];
  selected: readonly T[];
  onToggle: (value: T) => void;
  /** The id of the error of the group, when it shows. */
  describedBy?: string | undefined;
}

/** Toggle buttons, one per choice, highlighted when selected: what touching one does is up to [onToggle]. */
export function ChoiceGroup<T extends string>({
  id,
  legend,
  hint,
  choices,
  selected,
  onToggle,
  describedBy,
}: ChoiceGroupProps<T>) {
  const hintId = useId();
  const descriptions = [hint === undefined ? undefined : hintId, describedBy].filter((part) => part !== undefined);
  return (
    <fieldset
      className={styles.group}
      aria-describedby={descriptions.length === 0 ? undefined : descriptions.join(' ')}
    >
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
    </fieldset>
  );
}
