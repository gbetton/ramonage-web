import { useState, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import buttons from '../../ui/Button.module.css';
import formCard from '../../ui/FormCard.module.css';
import styles from './PlanningSettingsForm.module.css';
import {
  useChangePlanningSettings,
  usePlanningSettings,
  type PlanningSettings,
  type Travel,
} from './usePlanningSettings';

const TRAVELS: Travel[] = ['distance', 'time'];

/** How the appointments are planned, set by the administrators: the road shown as a distance or a driving time. */
export function PlanningSettingsForm() {
  const { t } = useTranslation();
  const settings = usePlanningSettings();

  return (
    <section className={formCard.card} aria-labelledby="planning-title">
      <h2 id="planning-title" className={formCard.title}>
        {t('planning.title')}
      </h2>
      <p className={formCard.help}>{t('planning.help')}</p>
      {settings.isError && (
        <p role="alert" className={formCard.error}>
          {t('planning.loadError')}
        </p>
      )}
      {settings.data !== undefined && <SettingsFields saved={settings.data} />}
    </section>
  );
}

function SettingsFields({ saved }: { saved: PlanningSettings }) {
  const { t } = useTranslation();
  const changePlanningSettings = useChangePlanningSettings();
  const [values, setValues] = useState(saved);
  // The settings the fields started from: when they are loaded again, changed by another administrator, the fields
  // follow, unless they were changed here.
  const [shown, setShown] = useState(saved);
  if (saved !== shown) {
    setShown(saved);
    if (values.travel === shown.travel) {
      setValues(saved);
    }
  }
  const [done, setDone] = useState(false);

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    changePlanningSettings.mutate(values, {
      onSuccess: () => {
        setDone(true);
      },
    });
  }

  return (
    <form className={styles.form} onSubmit={submit}>
      <fieldset className={styles.choices}>
        <legend className={styles.legend}>{t('planning.travel.legend')}</legend>
        {TRAVELS.map((travel) => (
          <label key={travel} className={styles.choice}>
            <input
              type="radio"
              name="travel"
              value={travel}
              checked={values.travel === travel}
              onChange={() => {
                setValues({ ...values, travel });
                setDone(false);
                changePlanningSettings.reset();
              }}
            />
            {t(`planning.travel.${travel}`)}
          </label>
        ))}
      </fieldset>
      {changePlanningSettings.isError && (
        <p role="alert" className={formCard.error}>
          {t('planning.failed')}
        </p>
      )}
      {done && (
        <p role="status" className={formCard.success}>
          {t('planning.saved')}
        </p>
      )}
      {/* Greyed out until the settings are changed. */}
      <button
        type="submit"
        className={`${buttons.primary} ${styles.submit}`}
        disabled={values.travel === saved.travel || changePlanningSettings.isPending}
      >
        {t('planning.submit')}
      </button>
    </form>
  );
}
