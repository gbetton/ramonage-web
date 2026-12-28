import { useState, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import buttons from '../../ui/Button.module.css';
import formCard from '../../ui/FormCard.module.css';
import pageHeader from '../../ui/PageHeader.module.css';
import textField from '../../ui/TextField.module.css';
import { ADMINS_PATH } from '../admin/adminPaths';
import fields from '../../ui/FormFields.module.css';
import styles from './SampleDataPage.module.css';
import {
  NoDepartureError,
  useGenerateSampleData,
  useSampleData,
  type SampleDataRequest,
  type SampleDataRun,
} from './useSampleData';

// The limits of the API: small enough that a generation stays within the free quotas.
const LIMITS = {
  customerCount: [0, 200],
  maxKilometers: [1, 100],
  days: [1, 180],
  callbackRequestsToHandle: [0, 50],
  callbackRequestsHandled: [0, 50],
} as const;

const RUN_DATE_FORMAT = new Intl.DateTimeFormat('fr-FR', {
  day: 'numeric',
  month: 'short',
  hour: '2-digit',
  minute: '2-digit',
});

type NumberField = keyof typeof LIMITS;

/** The value typed, if it is a whole number within its limits. */
function parsed(field: NumberField, text: string): number | null {
  const [min, max] = LIMITS[field];
  if (!/^\d+$/.test(text.trim())) return null;
  const value = Number(text);
  return value >= min && value <= max ? value : null;
}

/**
 * Fictitious customers, appointments and callback requests for the test instance, and what became of the latest
 * generations.
 */
export function SampleDataPage() {
  const { t } = useTranslation();
  const sampleData = useSampleData();

  return (
    <>
      <div>
        <h1 className={pageHeader.title}>{t('sampleData.title')}</h1>
        <p className={pageHeader.intro}>{t('sampleData.intro')}</p>
      </div>
      {sampleData.isError ? (
        <p role="alert" className={formCard.error}>
          {t('sampleData.loadError')}
        </p>
      ) : (
        <div className={styles.columns}>
          <GenerateForm departure={sampleData.data?.departure} loading={sampleData.isPending} />
          <RunList runs={sampleData.data?.runs ?? []} />
        </div>
      )}
    </>
  );
}

function GenerateForm({ departure, loading }: { departure: string | undefined; loading: boolean }) {
  const { t } = useTranslation();
  const generate = useGenerateSampleData();
  const [values, setValues] = useState<Record<NumberField, string>>({
    customerCount: '20',
    maxKilometers: '30',
    days: '60',
    callbackRequestsToHandle: '5',
    callbackRequestsHandled: '10',
  });
  const [withAppointments, setWithAppointments] = useState(true);
  const [started, setStarted] = useState(false);

  // Greyed out until the primary administrator has a departure on the map.
  const disabled = loading || departure === undefined;
  const request: SampleDataRequest | null = (() => {
    const customerCount = parsed('customerCount', values.customerCount);
    const maxKilometers = parsed('maxKilometers', values.maxKilometers);
    const days = withAppointments ? parsed('days', values.days) : (parsed('days', values.days) ?? LIMITS.days[0]);
    const callbackRequestsToHandle = parsed('callbackRequestsToHandle', values.callbackRequestsToHandle);
    const callbackRequestsHandled = parsed('callbackRequestsHandled', values.callbackRequestsHandled);
    if (customerCount === null || maxKilometers === null || days === null) return null;
    if (callbackRequestsToHandle === null || callbackRequestsHandled === null) return null;
    return {
      customerCount,
      maxKilometers,
      withAppointments,
      days,
      callbackRequestsToHandle,
      callbackRequestsHandled,
    };
  })();
  const nothingToDo = request?.customerCount === 0 && !request.withAppointments && callbackRequestsAsked(request) === 0;

  function change(field: NumberField, text: string) {
    setValues((current) => ({ ...current, [field]: text }));
    setStarted(false);
    generate.reset();
  }

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (request === null || nothingToDo) return;
    generate.mutate(request, {
      onSuccess: () => {
        setStarted(true);
      },
    });
  }

  function numberField(field: NumberField, label: string) {
    const [min, max] = LIMITS[field];
    const fieldDisabled = disabled || (field === 'days' && !withAppointments);
    return (
      <div className={fields.field}>
        <label htmlFor={`sample-${field}`} className={fields.label}>
          {label}
        </label>
        <input
          id={`sample-${field}`}
          className={textField.input}
          inputMode="numeric"
          value={values[field]}
          disabled={fieldDisabled}
          aria-invalid={!fieldDisabled && parsed(field, values[field]) === null}
          aria-describedby={`sample-${field}-hint`}
          onChange={(event) => {
            change(field, event.target.value);
          }}
        />
        <p id={`sample-${field}-hint`} className={fields.hint}>
          {t('sampleData.form.limits', { min, max })}
        </p>
      </div>
    );
  }

  return (
    <section className={`${formCard.card} ${styles.formCard}`} aria-labelledby="sample-generate-title">
      <h2 id="sample-generate-title" className={formCard.title}>
        {t('sampleData.form.title')}
      </h2>
      {departure === undefined ? (
        !loading && (
          <p role="alert" className={formCard.error}>
            {t('sampleData.form.noDeparture')} <Link to={ADMINS_PATH}>{t('sampleData.form.noDepartureLink')}</Link>
          </p>
        )
      ) : (
        <p className={formCard.help}>{t('sampleData.form.help', { departure })}</p>
      )}
      <form className={fields.form} onSubmit={submit}>
        {numberField('customerCount', t('sampleData.form.customerCount'))}
        {numberField('maxKilometers', t('sampleData.form.maxKilometers'))}
        <label className={styles.checkbox}>
          <input
            type="checkbox"
            checked={withAppointments}
            disabled={disabled}
            onChange={(event) => {
              setWithAppointments(event.target.checked);
              setStarted(false);
              generate.reset();
            }}
          />
          {t('sampleData.form.withAppointments')}
        </label>
        {numberField('days', t('sampleData.form.days'))}
        <div className={styles.pair}>
          {numberField('callbackRequestsToHandle', t('sampleData.form.callbackRequestsToHandle'))}
          {numberField('callbackRequestsHandled', t('sampleData.form.callbackRequestsHandled'))}
        </div>
        {nothingToDo && (
          <p role="alert" className={formCard.error}>
            {t('sampleData.form.nothingToDo')}
          </p>
        )}
        {generate.isError && (
          <p role="alert" className={formCard.error}>
            {generate.error instanceof NoDepartureError
              ? t('sampleData.form.noDeparture')
              : t('sampleData.form.failed')}
          </p>
        )}
        {started && (
          <p role="status" className={formCard.success}>
            {t('sampleData.form.started')}
          </p>
        )}
        <button
          type="submit"
          className={`${buttons.primary} ${fields.submit}`}
          disabled={disabled || request === null || nothingToDo || generate.isPending}
        >
          {t('sampleData.form.submit')}
        </button>
      </form>
    </section>
  );
}

function RunList({ runs }: { runs: SampleDataRun[] }) {
  const { t } = useTranslation();
  return (
    <section className={`${formCard.card} ${styles.runsCard}`} aria-labelledby="sample-runs-title">
      <h2 id="sample-runs-title" className={formCard.title}>
        {t('sampleData.runs.title')}
      </h2>
      {runs.length === 0 ? (
        <p className={formCard.help}>{t('sampleData.runs.none')}</p>
      ) : (
        <ul className={styles.runs}>
          {runs.map((run) => (
            <li key={run.id} className={styles.run}>
              <span className={styles.runDate}>{RUN_DATE_FORMAT.format(new Date(run.requestedAt))}</span>
              <span className={styles.runText}>
                <span>{runRequest(run, t)}</span>
                <span className={styles.runAdded}>
                  {t('sampleData.runs.added', { list: runAdded(run, t) })}
                  {run.failure !== undefined && ` · ${t(`sampleData.runs.failure.${run.failure}`)}`}
                </span>
              </span>
              <span className={`${styles.badge} ${styles[run.state]}`}>{t(`sampleData.runs.state.${run.state}`)}</span>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

type Translate = ReturnType<typeof useTranslation>['t'];

const callbackRequestsAsked = (request: SampleDataRequest) =>
  request.callbackRequestsToHandle + request.callbackRequestsHandled;

/** What a generation was asked for, without the callback requests when there were none to add. */
function runRequest(run: SampleDataRun, t: Translate) {
  const callbackRequests = callbackRequestsAsked(run);
  return [
    ...(run.customerCount > 0 || run.withAppointments ? [customersAndAppointments(run, t)] : []),
    ...(callbackRequests > 0 ? [t('sampleData.runs.callbackRequests', { count: callbackRequests })] : []),
  ].join(', ');
}

/** What a generation added so far, without the callback requests when there were none to add. */
function runAdded(run: SampleDataRun, t: Translate) {
  return [
    t('sampleData.runs.addedCustomers', { count: run.customersAdded }),
    t('sampleData.runs.addedAppointments', { count: run.appointmentsAdded }),
    ...(callbackRequestsAsked(run) > 0
      ? [t('sampleData.runs.addedCallbackRequests', { count: run.callbackRequestsAdded })]
      : []),
  ].join(', ');
}

function customersAndAppointments(run: SampleDataRun, t: Translate) {
  if (run.customerCount === 0) {
    return t('sampleData.runs.existing', { days: run.days });
  }
  return run.withAppointments
    ? t('sampleData.runs.customersWithAppointments', {
        count: run.customerCount,
        km: run.maxKilometers,
        days: run.days,
      })
    : t('sampleData.runs.customers', { count: run.customerCount, km: run.maxKilometers });
}
