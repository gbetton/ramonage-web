import { useId, useState, type KeyboardEvent } from 'react';
import { useTranslation } from 'react-i18next';
import textField from '../../ui/TextField.module.css';
import styles from './AddressInput.module.css';
import { useAddressSuggestions, type AddressSuggestion } from './useAddressSuggestions';

interface AddressInputProps {
  id: string;
  value: string;
  onChange: (value: string) => void;
  maxLength: number;
  invalid: boolean;
  /** The id of the error message under the field, when there is one. */
  describedBy: string | undefined;
}

/**
 * A postal address field that suggests French addresses while typing (an ARIA combobox): the arrows move in the
 * suggestions, Enter or a click picks one, Escape closes them. Any address can still be typed in full.
 */
export function AddressInput({ id, value, onChange, maxLength, invalid, describedBy }: AddressInputProps) {
  const { t } = useTranslation();
  const listId = useId();
  // Suggestions are only asked while the address is being typed, not for an address already picked or loaded.
  const [typing, setTyping] = useState(false);
  const [active, setActive] = useState(-1);
  const suggestions = useAddressSuggestions(value, typing);
  const options = typing ? (suggestions.data ?? []) : [];
  const open = options.length > 0;

  function pick(suggestion: AddressSuggestion) {
    onChange(suggestion.label);
    setTyping(false);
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
      const suggestion = options[active];
      if (suggestion !== undefined) {
        pick(suggestion);
      }
    } else if (event.key === 'Escape') {
      // Closes the suggestions only, not the dialog around.
      event.preventDefault();
      event.stopPropagation();
      setTyping(false);
      setActive(-1);
    }
  }

  return (
    <div className={styles.combobox}>
      <input
        id={id}
        type="text"
        role="combobox"
        className={`${textField.input} ${styles.input}`}
        value={value}
        maxLength={maxLength}
        autoComplete="off"
        aria-autocomplete="list"
        aria-expanded={open}
        aria-controls={listId}
        aria-activedescendant={open && active >= 0 ? `${listId}-${String(active)}` : undefined}
        aria-invalid={invalid}
        aria-describedby={describedBy}
        onChange={(event) => {
          onChange(event.target.value);
          setTyping(true);
          setActive(-1);
        }}
        onKeyDown={onKeyDown}
        onBlur={() => {
          setTyping(false);
          setActive(-1);
        }}
      />
      {open && (
        <div className={styles.popup}>
          <ul id={listId} role="listbox" aria-label={t('address.suggestions')} className={styles.list}>
            {options.map((suggestion, index) => (
              <li
                key={suggestion.label}
                id={`${listId}-${String(index)}`}
                role="option"
                aria-selected={index === active}
                className={index === active ? styles.activeOption : styles.option}
                // Keeps the focus in the field, which would otherwise close the list before the click.
                onMouseDown={(event) => {
                  event.preventDefault();
                }}
                onClick={() => {
                  pick(suggestion);
                }}
              >
                {suggestion.street !== undefined && suggestion.city !== undefined ? (
                  <>
                    <strong>{suggestion.street}</strong>{' '}
                    <span className={styles.place}>
                      {[suggestion.postcode, suggestion.city].filter((part) => part !== undefined).join(' ')}
                    </span>
                  </>
                ) : (
                  suggestion.label
                )}
              </li>
            ))}
          </ul>
          <span className={styles.source}>{t('address.source')}</span>
        </div>
      )}
    </div>
  );
}
