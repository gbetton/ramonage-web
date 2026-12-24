import { useLayoutEffect, useRef, useState } from 'react';
import { caretAfterFormat, formatPhoneInput } from '../common/frenchPhone';
import textField from './TextField.module.css';

interface PhoneInputProps {
  id: string;
  value: string;
  onChange: (value: string) => void;
  maxLength: number;
  required?: boolean;
  /** Only filled by the browser for people who type their own number. */
  autoComplete?: 'off' | 'tel';
  invalid: boolean;
  /** The id of the hint or the error message under the field, when there is one. */
  describedBy: string | undefined;
}

/** A French phone number, which gets its spaces while it is typed, so that it is always in its usual form. */
export function PhoneInput({
  id,
  value,
  onChange,
  maxLength,
  required = false,
  autoComplete = 'off',
  invalid,
  describedBy,
}: PhoneInputProps) {
  const input = useRef<HTMLInputElement>(null);
  // A new object at each change, so that the caret is placed again even at the same position.
  const [caret, setCaret] = useState<{ position: number } | null>(null);

  // React puts the caret at the end of the field when the text typed is formatted: it goes back after the same digits
  // once the formatted value is shown.
  useLayoutEffect(() => {
    if (caret !== null) {
      input.current?.setSelectionRange(caret.position, caret.position);
    }
  }, [caret]);

  return (
    <input
      ref={input}
      id={id}
      type="tel"
      className={textField.input}
      autoComplete={autoComplete}
      value={value}
      maxLength={maxLength}
      required={required}
      aria-invalid={invalid}
      aria-describedby={describedBy}
      onChange={({ target }) => {
        const formatted = formatPhoneInput(target.value);
        setCaret({ position: caretAfterFormat(target.value, target.selectionStart ?? target.value.length, formatted) });
        onChange(formatted);
      }}
    />
  );
}
