import { useId, useState, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { isValidEmail, MAX_EMAIL_LENGTH } from '../../common/email';
import { isValidFrenchPhone, MAX_FRENCH_PHONE_LENGTH } from '../../common/frenchPhone';
import buttons from '../../ui/Button.module.css';
import formCard from '../../ui/FormCard.module.css';
import { formFields } from '../../ui/formFields';
import styles from '../../ui/FormFields.module.css';
import { PhoneInput } from '../../ui/PhoneInput';
import textField from '../../ui/TextField.module.css';
import { useChangeCompanySettings, useCompanySettings, type CompanySettings } from './useCompanySettings';

/** How to reach the company: the number of the home page, and the address of the customer space. */
export function CompanySettingsForm() {
  const { t } = useTranslation();
  const settings = useCompanySettings();

  return (
    <section className={formCard.card} aria-labelledby="company-settings-title">
      <h2 id="company-settings-title" className={formCard.title}>
        {t('company.settings.title')}
      </h2>
      {settings.isError && (
        <p role="alert" className={formCard.error}>
          {t('company.settings.loadError')}
        </p>
      )}
      {settings.data !== undefined && <SettingsForm saved={settings.data} />}
    </section>
  );
}

const FIELD_ORDER = ['phone', 'email'] as const;
type Field = (typeof FIELD_ORDER)[number];

function SettingsForm({ saved }: { saved: CompanySettings }) {
  const { t } = useTranslation();
  const formId = useId();
  const changeSettings = useChangeCompanySettings();
  const [values, setValues] = useState({ phone: saved.phone ?? '', email: saved.email ?? '' });
  const [submitted, setSubmitted] = useState(false);
  const [done, setDone] = useState(false);

  const found: Partial<Record<Field, 'phoneInvalid' | 'emailInvalid'>> = {
    ...(values.phone !== '' && !isValidFrenchPhone(values.phone) && { phone: 'phoneInvalid' }),
    ...(values.email.trim() !== '' && !isValidEmail(values.email) && { email: 'emailInvalid' }),
  };
  const { described, errorMessage, focusFirstInvalid } = formFields({
    formId,
    order: FIELD_ORDER,
    found,
    shown: submitted ? found : {},
    message: (error) => t(`company.settings.${error}`),
    errorClassName: styles.error,
  });
  const phone = withHint('phone');
  const email = withHint('email');

  /** The attributes of a field, described by its hint too. */
  function withHint(name: Field) {
    const field = described(name);
    const hintId = `${formId}-${name}-hint`;
    return { ...field, hintId, 'aria-describedby': [field['aria-describedby'], hintId].filter(Boolean).join(' ') };
  }

  function change(name: Field, value: string) {
    setValues({ ...values, [name]: value });
    setSubmitted(false);
    setDone(false);
    changeSettings.reset();
  }

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    setSubmitted(true);
    if (focusFirstInvalid()) {
      return;
    }
    changeSettings.mutate(
      { ...(values.phone !== '' && { phone: values.phone }), ...(values.email !== '' && { email: values.email }) },
      {
        onSuccess: (settings) => {
          // As it is stored: without spaces around, in lower case.
          setValues({ phone: settings.phone ?? '', email: settings.email ?? '' });
          setDone(true);
        },
      },
    );
  }

  return (
    <form className={styles.form} noValidate onSubmit={submit}>
      <div className={styles.field}>
        <label htmlFor={phone.id} className={styles.label}>
          {t('company.settings.phone')}
        </label>
        <PhoneInput
          id={phone.id}
          value={values.phone}
          maxLength={MAX_FRENCH_PHONE_LENGTH}
          invalid={phone['aria-invalid']}
          describedBy={phone['aria-describedby']}
          onChange={(value) => {
            change('phone', value);
          }}
        />
        {errorMessage('phone')}
        <p id={phone.hintId} className={styles.hint}>
          {t('company.settings.phoneHint')}
        </p>
      </div>
      <div className={styles.field}>
        <label htmlFor={email.id} className={styles.label}>
          {t('company.settings.email')}
        </label>
        <input
          type="email"
          id={email.id}
          className={textField.input}
          maxLength={MAX_EMAIL_LENGTH}
          value={values.email}
          aria-invalid={email['aria-invalid']}
          aria-describedby={email['aria-describedby']}
          onChange={(event) => {
            change('email', event.target.value);
          }}
        />
        {errorMessage('email')}
        <p id={email.hintId} className={styles.hint}>
          {t('company.settings.emailHint')}
        </p>
      </div>
      {changeSettings.isError && (
        <p role="alert" className={formCard.error}>
          {t('company.settings.failed')}
        </p>
      )}
      {done && (
        <p role="status" className={formCard.success}>
          {t('company.settings.saved')}
        </p>
      )}
      {/* Greyed out until something is changed. */}
      <button
        type="submit"
        className={`${buttons.primary} ${styles.submit}`}
        disabled={
          (values.phone === (saved.phone ?? '') && values.email === (saved.email ?? '')) || changeSettings.isPending
        }
      >
        {t('company.settings.submit')}
      </button>
    </form>
  );
}
