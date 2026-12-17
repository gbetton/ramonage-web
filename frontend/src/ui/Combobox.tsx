import { useId, useState, type KeyboardEvent, type ReactNode } from 'react';
import textField from './TextField.module.css';
import styles from './Combobox.module.css';

interface ComboboxProps<T> {
  id: string;
  value: string;
  /** The suggestions shown under the field; none closes the list. */
  options: readonly T[];
  optionKey: (option: T) => string;
  renderOption: (option: T) => ReactNode;
  /** The accessible name of the list of suggestions. */
  listLabel: string;
  /** Called with the text typed. */
  onInput: (text: string) => void;
  onPick: (option: T) => void;
  /** Called when the suggestions should close: Escape, or the focus leaves the field. */
  onDismiss: () => void;
  invalid: boolean;
  /** The id of the error message under the field, when there is one. */
  describedBy: string | undefined;
  maxLength?: number;
  placeholder?: string;
  /** Shown under the suggestions, such as where they come from. */
  footer?: ReactNode;
  /** Shown at the right end of the field, such as how many values match. */
  badge?: ReactNode;
}

/**
 * A text field that suggests values while typing (an ARIA combobox): the arrows move in the suggestions, Enter or a
 * click picks one, Escape closes them. The feature decides which suggestions to show.
 */
export function Combobox<T>({
  id,
  value,
  options,
  optionKey,
  renderOption,
  listLabel,
  onInput,
  onPick,
  onDismiss,
  invalid,
  describedBy,
  maxLength,
  placeholder,
  footer,
  badge,
}: ComboboxProps<T>) {
  const listId = useId();
  const [active, setActive] = useState(-1);
  const open = options.length > 0;

  function pick(option: T) {
    onPick(option);
    setActive(-1);
  }

  function dismiss() {
    onDismiss();
    setActive(-1);
  }

  function onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (!open) {
      return;
    }
    if (event.key === 'ArrowDown') {
      event.preventDefault();
      setActive((active + 1) % options.length);
    } else if (event.key === 'ArrowUp') {
      event.preventDefault();
      setActive(active <= 0 ? options.length - 1 : active - 1);
    } else if (event.key === 'Enter' && active >= 0) {
      // Picks the suggestion instead of sending the form.
      event.preventDefault();
      const option = options[active];
      if (option !== undefined) {
        pick(option);
      }
    } else if (event.key === 'Escape') {
      // Closes the suggestions only, not the dialog around.
      event.preventDefault();
      event.stopPropagation();
      dismiss();
    }
  }

  return (
    <div className={styles.combobox}>
      <input
        id={id}
        type="text"
        role="combobox"
        className={`${textField.input} ${styles.input} ${badge === undefined ? '' : styles.withBadge}`}
        value={value}
        maxLength={maxLength}
        placeholder={placeholder}
        autoComplete="off"
        aria-autocomplete="list"
        aria-expanded={open}
        aria-controls={listId}
        aria-activedescendant={open && active >= 0 ? `${listId}-${String(active)}` : undefined}
        aria-invalid={invalid}
        aria-describedby={describedBy}
        onChange={(event) => {
          onInput(event.target.value);
          setActive(-1);
        }}
        onKeyDown={onKeyDown}
        onBlur={dismiss}
      />
      {/* Always there, so that screen readers announce the badge when it comes. */}
      <span className={styles.badge} aria-live="polite">
        {badge}
      </span>
      {open && (
        <div className={styles.popup}>
          <ul id={listId} role="listbox" aria-label={listLabel} className={styles.list}>
            {options.map((option, index) => (
              <li
                key={optionKey(option)}
                id={`${listId}-${String(index)}`}
                role="option"
                aria-selected={index === active}
                className={index === active ? styles.activeOption : styles.option}
                // Keeps the focus in the field, which would otherwise close the list before the click.
                onMouseDown={(event) => {
                  event.preventDefault();
                }}
                onClick={() => {
                  pick(option);
                }}
              >
                {renderOption(option)}
              </li>
            ))}
          </ul>
          {footer}
        </div>
      )}
    </div>
  );
}
