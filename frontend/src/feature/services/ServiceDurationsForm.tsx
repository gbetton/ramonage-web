import { useId, useState, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import buttons from '../../ui/Button.module.css';
import formCard from '../../ui/FormCard.module.css';
import { durationText } from '../appointment/appointmentText';
import styles from './ServiceDurationsForm.module.css';
import { useChangeServiceDurations, useServiceDurations, type ServiceDurations } from './useServiceDurations';

/** How long each service takes, set by the administrators: the slots offered to the customers leave room for it. */
export function ServiceDurationsForm() {
  const { t } = useTranslation();
  const durations = useServiceDurations();

  return (
    <section className={formCard.card} aria-labelledby="service-durations-title">
      <h2 id="service-durations-title" className={formCard.title}>
        {t('serviceDurations.title')}
      </h2>
      <p className={formCard.help}>{t('serviceDurations.help')}</p>
      {durations.isError && (
        <p role="alert" className={formCard.error}>
          {t('serviceDurations.loadError')}
        </p>
      )}
      {durations.data !== undefined && <DurationFields saved={durations.data} />}
    </section>
  );
}

const SERVICES = [
  { name: 'chimneySweeping', kind: 'chimney-sweeping' },
  { name: 'roofCleaning', kind: 'roof-cleaning' },
] as const;

/** Every half hour from 30 minutes to 8 hours, as the back end accepts them. */
const STEP_MINUTES = 30;
const MIN_MINUTES = 30;
const MAX_MINUTES = 8 * 60;

function sameDurations(a: ServiceDurations, b: ServiceDurations): boolean {
  return SERVICES.every(({ name }) => a[name] === b[name]);
}

function DurationFields({ saved }: { saved: ServiceDurations }) {
  const { t } = useTranslation();
  const changeDurations = useChangeServiceDurations();
  const [values, setValues] = useState(saved);
  // The durations the fields started from: when they are loaded again, changed by another administrator, the fields
  // follow, unless they were changed here.
  const [shown, setShown] = useState(saved);
  if (saved !== shown) {
    setShown(saved);
    if (sameDurations(values, shown)) {
      setValues(saved);
    }
  }
  const [done, setDone] = useState(false);

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    changeDurations.mutate(values, {
      onSuccess: () => {
        setDone(true);
      },
    });
  }

  return (
    <form className={styles.form} noValidate onSubmit={submit}>
      {SERVICES.map(({ name, kind }) => (
        <DurationStepper
          key={name}
          name={t(`services.${kind}.name`)}
          minutes={values[name]}
          onChange={(minutes) => {
            setValues({ ...values, [name]: minutes });
            setDone(false);
            changeDurations.reset();
          }}
        />
      ))}
      {changeDurations.isError && (
        <p role="alert" className={formCard.error}>
          {t('serviceDurations.saveError')}
        </p>
      )}
      {done && (
        <p role="status" className={formCard.success}>
          {t('serviceDurations.saved')}
        </p>
      )}
      <button
        type="submit"
        className={`${buttons.primary} ${styles.submit}`}
        disabled={sameDurations(values, saved) || changeDurations.isPending}
      >
        {t('serviceDurations.submit')}
      </button>
    </form>
  );
}

interface DurationStepperProps {
  /** The service that takes this long. */
  name: string;
  minutes: number;
  onChange: (minutes: number) => void;
}

/** The duration of a service, between the buttons that take half an hour off and add one. */
function DurationStepper({ name, minutes, onChange }: DurationStepperProps) {
  const { t } = useTranslation();
  const id = useId();
  return (
    <div role="group" aria-labelledby={id} className={styles.service}>
      <span id={id} className={styles.name}>
        {name}
      </span>
      <div className={styles.stepper}>
        <button
          type="button"
          className={buttons.secondaryIcon}
          aria-label={t('serviceDurations.less')}
          disabled={minutes <= MIN_MINUTES}
          onClick={() => {
            onChange(minutes - STEP_MINUTES);
          }}
        >
          <span aria-hidden="true" className={styles.sign}>
            −
          </span>
        </button>
        <span aria-live="polite" className={styles.duration}>
          {durationText(t, minutes)}
        </span>
        <button
          type="button"
          className={buttons.secondaryIcon}
          aria-label={t('serviceDurations.more')}
          disabled={minutes >= MAX_MINUTES}
          onClick={() => {
            onChange(minutes + STEP_MINUTES);
          }}
        >
          <span aria-hidden="true" className={styles.sign}>
            +
          </span>
        </button>
      </div>
    </div>
  );
}
