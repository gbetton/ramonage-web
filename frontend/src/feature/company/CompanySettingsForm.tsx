import { useState, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { isValidFrenchPhone } from '../../common/frenchPhone';
import buttons from '../../ui/Button.module.css';
import formCard from '../../ui/FormCard.module.css';
import styles from '../../ui/FormFields.module.css';
import { PhoneInput } from '../../ui/PhoneInput';
import { useChangeCompanySettings, useCompanySettings } from './useCompanySettings';

/** The longest French number in its usual form: +33 6 12 34 56 78. */
const MAX_PHONE_LENGTH = 17;

/** What the home page says of the company to the visitors: its phone number. */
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
      {settings.data !== undefined && <PhoneForm saved={settings.data.phone ?? ''} />}
    </section>
  );
}

function PhoneForm({ saved }: { saved: string }) {
  const { t } = useTranslation();
  const changeSettings = useChangeCompanySettings();
  const [phone, setPhone] = useState(saved);
  const [refused, setRefused] = useState(false);
  const [done, setDone] = useState(false);

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (phone !== '' && !isValidFrenchPhone(phone)) {
      setRefused(true);
      return;
    }
    changeSettings.mutate(phone === '' ? {} : { phone }, {
      onSuccess: () => {
        setDone(true);
      },
    });
  }

  return (
    <form className={styles.form} noValidate onSubmit={submit}>
      <div className={styles.field}>
        <label htmlFor="company-phone" className={styles.label}>
          {t('company.settings.phone')}
        </label>
        <PhoneInput
          id="company-phone"
          value={phone}
          maxLength={MAX_PHONE_LENGTH}
          invalid={refused}
          describedBy={refused ? 'company-phone-error company-phone-hint' : 'company-phone-hint'}
          onChange={(value) => {
            setPhone(value);
            setRefused(false);
            setDone(false);
            changeSettings.reset();
          }}
        />
        <p id="company-phone-hint" className={styles.hint}>
          {t('company.settings.phoneHint')}
        </p>
      </div>
      {refused && (
        <p id="company-phone-error" role="alert" className={formCard.error}>
          {t('company.settings.phoneInvalid')}
        </p>
      )}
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
      {/* Greyed out until the number is changed. */}
      <button
        type="submit"
        className={`${buttons.primary} ${styles.submit}`}
        disabled={phone === saved || changeSettings.isPending}
      >
        {t('company.settings.submit')}
      </button>
    </form>
  );
}
