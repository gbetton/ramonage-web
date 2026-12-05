import { useState, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { isValidAdminEmail, MAX_EMAIL_LENGTH, MAX_NAME_LENGTH, normalizeEmail } from './adminEmail';
import buttons from '../../ui/Button.module.css';
import formCard from '../../ui/FormCard.module.css';
import textField from '../../ui/TextField.module.css';
import styles from './AdminsPage.module.css';
import { AddAdminFailure, useAddAdmin, type AddAdminError } from './useAdmins';

/** The form that authorizes one more Google account. */
export function AddAdminForm() {
  const { t } = useTranslation();
  const addAdmin = useAddAdmin();
  const [email, setEmail] = useState('');
  const [name, setName] = useState('');
  const [error, setError] = useState<AddAdminError | null>(null);
  const [added, setAdded] = useState<string | null>(null);

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    setAdded(null);
    if (!isValidAdminEmail(email)) {
      setError('invalid');
      return;
    }
    setError(null);
    const trimmedName = name.trim();
    addAdmin.mutate(
      { email: normalizeEmail(email), ...(trimmedName === '' ? {} : { name: trimmedName }) },
      {
        onSuccess: (admin) => {
          setAdded(admin.email);
          setEmail('');
          setName('');
        },
        onError: (failure) => {
          setError(failure instanceof AddAdminFailure ? failure.reason : 'failed');
        },
      },
    );
  }

  return (
    <form className={`${formCard.card} ${styles.form}`} aria-labelledby="add-admin-title" noValidate onSubmit={submit}>
      <h2 id="add-admin-title" className={formCard.title}>
        {t('admins.add.title')}
      </h2>
      <label className={styles.field}>
        {t('admins.add.email')}
        <input
          type="email"
          className={textField.input}
          value={email}
          maxLength={MAX_EMAIL_LENGTH}
          placeholder={t('admins.add.emailPlaceholder')}
          autoComplete="off"
          required
          aria-invalid={error === 'invalid'}
          onChange={(event) => {
            setEmail(event.target.value);
          }}
        />
      </label>
      <label className={styles.field}>
        {t('admins.add.name')}
        <input
          type="text"
          className={textField.input}
          value={name}
          maxLength={MAX_NAME_LENGTH}
          placeholder={t('admins.add.namePlaceholder')}
          autoComplete="off"
          onChange={(event) => {
            setName(event.target.value);
          }}
        />
      </label>
      {/* Greyed out until the address is valid: an invalid address is never sent. */}
      <button type="submit" className={buttons.primary} disabled={!isValidAdminEmail(email) || addAdmin.isPending}>
        {t('admins.add.submit')}
      </button>
      {error !== null && (
        <p role="alert" className={formCard.error}>
          {t(`admins.add.error.${error}`)}
        </p>
      )}
      {added !== null && (
        <p role="status" className={formCard.success}>
          {t('admins.add.success', { email: added })}
        </p>
      )}
      <p className={formCard.help}>{t('admins.add.help')}</p>
    </form>
  );
}
