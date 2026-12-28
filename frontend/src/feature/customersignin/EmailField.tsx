import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { MAX_EMAIL_LENGTH } from '../../common/email';
import fieldStyles from '../../ui/FormFields.module.css';
import textField from '../../ui/TextField.module.css';

interface EmailFieldProps {
  /** The id and error attributes of the field, from formFields. */
  described: { id: string; 'aria-invalid': boolean; 'aria-describedby': string | undefined };
  /** "username" beside a password, to tell the password managers what goes with it. */
  autoComplete: 'email' | 'username';
  value: string;
  /** The error text of the field, if it has one. */
  error: ReactNode;
  onChange: (value: string) => void;
}

/** The email address of the customer's record. */
export function EmailField({ described, autoComplete, value, error, onChange }: EmailFieldProps) {
  const { t } = useTranslation();
  return (
    <div className={fieldStyles.field}>
      <label htmlFor={described.id} className={fieldStyles.label}>
        {t('customerSignIn.link.email')}
      </label>
      <input
        type="email"
        className={textField.input}
        autoComplete={autoComplete}
        required
        maxLength={MAX_EMAIL_LENGTH}
        value={value}
        onChange={(event) => {
          onChange(event.target.value);
        }}
        {...described}
      />
      {error}
    </div>
  );
}
