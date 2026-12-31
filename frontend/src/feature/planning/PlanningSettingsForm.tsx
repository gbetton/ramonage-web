import { useId, useState, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import buttons from '../../ui/Button.module.css';
import formCard from '../../ui/FormCard.module.css';
import { NearnessSlider } from '../../ui/NearnessSlider';
import styles from './PlanningSettingsForm.module.css';
import { useChangeCustomerNearness, useCustomerNearness, type CustomerNearness } from './useCustomerNearness';
import {
  useChangePlanningSettings,
  usePlanningSettings,
  type PlanningSettings,
  type Travel,
} from './usePlanningSettings';

const TRAVELS: Travel[] = ['distance', 'time'];

/**
 * How the appointments are planned, set by the administrators: the road shown as a distance or a driving time, for
 * oneself, and how near another appointment a slot is offered to the customers, for the whole instance.
 */
export function PlanningSettingsForm() {
  const { t } = useTranslation();
  const settings = usePlanningSettings();
  const nearness = useCustomerNearness();

  return (
    <section className={formCard.card} aria-labelledby="planning-title">
      <h2 id="planning-title" className={formCard.title}>
        {t('planning.title')}
      </h2>
      <p className={formCard.help}>{t('planning.help')}</p>
      {(settings.isError || nearness.isError) && (
        <p role="alert" className={formCard.error}>
          {t('planning.loadError')}
        </p>
      )}
      {settings.data !== undefined && nearness.data !== undefined && (
        <SettingsFields saved={{ travel: settings.data.travel, nearness: nearness.data }} />
      )}
    </section>
  );
}

interface Values {
  travel: PlanningSettings['travel'];
  nearness: CustomerNearness;
}

function sameNearness(a: CustomerNearness, b: CustomerNearness): boolean {
  return a.travel === b.travel && a.maximum === b.maximum;
}

function sameValues(a: Values, b: Values): boolean {
  return a.travel === b.travel && sameNearness(a.nearness, b.nearness);
}

function SettingsFields({ saved }: { saved: Values }) {
  const { t } = useTranslation();
  const id = useId();
  const changePlanningSettings = useChangePlanningSettings();
  const changeNearness = useChangeCustomerNearness();
  const [values, setValues] = useState(saved);
  // The settings the fields started from: when they are loaded again, changed by another administrator, each field
  // follows, unless it was changed here.
  const [shown, setShown] = useState(saved);
  if (!sameValues(saved, shown)) {
    setShown(saved);
    setValues({
      travel: values.travel === shown.travel ? saved.travel : values.travel,
      nearness: sameNearness(values.nearness, shown.nearness) ? saved.nearness : values.nearness,
    });
  }
  const [done, setDone] = useState(false);
  const isPending = changePlanningSettings.isPending || changeNearness.isPending;

  function change(changed: Partial<Values>) {
    setValues({ ...values, ...changed });
    setDone(false);
    changePlanningSettings.reset();
    changeNearness.reset();
  }

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    // Only what was changed is sent: the nearness, shared, may have been changed meanwhile by another administrator.
    const changes: Promise<unknown>[] = [];
    if (values.travel !== saved.travel) {
      changes.push(changePlanningSettings.mutateAsync({ travel: values.travel }));
    }
    if (!sameNearness(values.nearness, saved.nearness)) {
      changes.push(changeNearness.mutateAsync(values.nearness));
    }
    Promise.all(changes).then(
      () => {
        setDone(true);
      },
      // The error shows from the state of the mutation.
      () => undefined,
    );
  }

  return (
    <form className={styles.form} onSubmit={submit}>
      <TravelChoice
        name={`${id}-travel`}
        legend={t('planning.travel.legend')}
        value={values.travel}
        onChange={(travel) => {
          change({ travel });
        }}
      />
      <section className={styles.nearness} aria-labelledby={`${id}-nearness-title`}>
        <h3 id={`${id}-nearness-title`} className={styles.subtitle}>
          {t('planning.nearness.title')}
        </h3>
        <p className={formCard.help}>{t('planning.nearness.help')}</p>
        <TravelChoice
          name={`${id}-nearness-travel`}
          legend={t('planning.nearness.travel')}
          value={values.nearness.travel}
          onChange={(travel) => {
            change({ nearness: { ...values.nearness, travel } });
          }}
        />
        <NearnessSlider
          id={`${id}-nearness`}
          travel={values.nearness.travel}
          value={values.nearness.maximum}
          onChange={(maximum) => {
            change({ nearness: { ...values.nearness, maximum } });
          }}
        />
      </section>
      {(changePlanningSettings.isError || changeNearness.isError) && (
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
        disabled={sameValues(values, saved) || isPending}
      >
        {t('planning.submit')}
      </button>
    </form>
  );
}

interface TravelChoiceProps {
  /** Shared by the two choices, and by nothing else on the page. */
  name: string;
  legend: string;
  value: Travel;
  onChange: (travel: Travel) => void;
}

/** Whether a road counts by its distance or by its driving time. */
function TravelChoice({ name, legend, value, onChange }: TravelChoiceProps) {
  const { t } = useTranslation();
  return (
    <fieldset className={styles.choices}>
      <legend className={styles.legend}>{legend}</legend>
      {TRAVELS.map((travel) => (
        <label key={travel} className={styles.choice}>
          <input
            type="radio"
            name={name}
            value={travel}
            checked={value === travel}
            onChange={() => {
              onChange(travel);
            }}
          />
          {t(`planning.travel.${travel}`)}
        </label>
      ))}
    </fieldset>
  );
}
