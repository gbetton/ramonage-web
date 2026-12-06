import { useState, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import buttons from '../../ui/Button.module.css';
import formCard from '../../ui/FormCard.module.css';
import { AddressInput } from '../address/AddressInput';
import styles from './RouteSettingsForm.module.css';
import { AddressServiceUnavailableError, useChangeRouteSettings, useRouteSettings } from './useRouteSettings';

const MAX_ADDRESS_LENGTH = 500;

/** Where the day routes of the administrator signed in start and end, set by each administrator. */
export function RouteSettingsForm() {
  const { t } = useTranslation();
  const settings = useRouteSettings();

  return (
    <section className={formCard.card} aria-labelledby="route-settings-title">
      <h2 id="route-settings-title" className={formCard.title}>
        {t('route.settings.title')}
      </h2>
      {settings.isError && (
        <p role="alert" className={formCard.error}>
          {t('route.settings.loadError')}
        </p>
      )}
      {settings.data !== undefined && <DepartureField saved={settings.data.departureAddress ?? ''} />}
    </section>
  );
}

function DepartureField({ saved }: { saved: string }) {
  const { t } = useTranslation();
  const changeRouteSettings = useChangeRouteSettings();
  const [address, setAddress] = useState(saved);
  const [done, setDone] = useState(false);

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    changeRouteSettings.mutate(address.trim() === '' ? {} : { departureAddress: address.trim() }, {
      onSuccess: (settings) => {
        setAddress(settings.departureAddress ?? '');
        setDone(true);
      },
    });
  }

  return (
    <form className={styles.form} onSubmit={submit}>
      <div className={styles.field}>
        <label htmlFor="route-departure" className={styles.label}>
          {t('route.settings.address')}
        </label>
        <AddressInput
          id="route-departure"
          value={address}
          maxLength={MAX_ADDRESS_LENGTH}
          invalid={false}
          describedBy="route-departure-hint"
          onChange={(value) => {
            setAddress(value);
            setDone(false);
            changeRouteSettings.reset();
          }}
        />
        <p id="route-departure-hint" className={styles.hint}>
          {t('route.settings.addressHint')}
        </p>
      </div>
      {changeRouteSettings.isError && (
        <p role="alert" className={formCard.error}>
          {changeRouteSettings.error instanceof AddressServiceUnavailableError
            ? t('route.settings.unavailable')
            : t('route.settings.failed')}
        </p>
      )}
      {done && (
        <p role="status" className={formCard.success}>
          {t('route.settings.saved')}
        </p>
      )}
      {/* Greyed out until the address is changed. */}
      <button
        type="submit"
        className={`${buttons.primary} ${styles.submit}`}
        disabled={address.trim() === saved || changeRouteSettings.isPending}
      >
        {t('route.settings.submit')}
      </button>
    </form>
  );
}
