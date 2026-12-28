import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import styles from './PasswordInput.module.css';

interface PasswordInputProps {
  id: string;
  value: string;
  onChange: (value: string) => void;
  /** Tells the password managers whether to offer a new password or the one they keep. */
  autoComplete: 'new-password' | 'current-password';
  invalid: boolean;
  /** The ids of the hint and the error message under the field, when there are some. */
  describedBy: string | undefined;
}

/** A password, hidden while it is typed, with an eye button that shows it. */
export function PasswordInput({ id, value, onChange, autoComplete, invalid, describedBy }: PasswordInputProps) {
  const { t } = useTranslation();
  const [shown, setShown] = useState(false);
  return (
    <div className={styles.field}>
      <input
        id={id}
        type={shown ? 'text' : 'password'}
        className={styles.input}
        autoComplete={autoComplete}
        // Shown, it is still a password: the phones must neither correct it nor learn it.
        autoCapitalize="none"
        autoCorrect="off"
        spellCheck={false}
        required
        value={value}
        aria-invalid={invalid}
        aria-describedby={describedBy}
        onChange={(event) => {
          onChange(event.target.value);
        }}
      />
      <button
        type="button"
        className={styles.eye}
        aria-label={t(shown ? 'password.hide' : 'password.show')}
        aria-controls={id}
        onClick={() => {
          setShown(!shown);
        }}
      >
        <svg
          width="22"
          height="22"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth="1.8"
          strokeLinecap="round"
          strokeLinejoin="round"
          aria-hidden="true"
        >
          <path d="M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12z" />
          <circle cx="12" cy="12" r="3" />
          {shown && <path d="M4 4l16 16" />}
        </svg>
      </button>
    </div>
  );
}
