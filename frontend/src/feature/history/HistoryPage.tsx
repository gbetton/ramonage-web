import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router';
import { isValidEmail } from '../../common/email';
import { useDebouncedValue } from '../../common/useDebouncedValue';
import { FilterIcon } from '../../ui/FilterIcon';
import dataTable from '../../ui/DataTable.module.css';
import pageHeader from '../../ui/PageHeader.module.css';
import styles from './HistoryPage.module.css';
import { shortDateTime } from '../contacts/syncDates';
import { useContactSync } from '../contacts/useContactSync';
import { actionText, asksDeletedCustomers, authorQuery, authorText, detailText } from './historyText';
import { ACTIONS, historyQuery, NO_FILTERS, SUBJECTS, SYNCS, type HistoryFilters } from './historyFilters';
import { useHistory, useHistorySuggestions, useRetryCalendarSync, type HistoryEntry } from './useHistory';

/**
 * Why the connection of the Google account failed, as the back end tells it in the `connexion` parameter. The
 * account in `compte` is shown only if it looks like an address: anybody can write it in a link.
 */
function ConnectionError({ expected }: { expected: string | undefined }) {
  const { t } = useTranslation();
  const [searchParams] = useSearchParams();
  const result = searchParams.get('connexion');
  const account = searchParams.get('compte');
  // Names the account to sign in with, once the page knows it.
  if (result === null || expected === undefined) {
    return null;
  }
  let text = t('history.connection.failed', { expected });
  if (result === 'autre-compte') {
    text =
      account !== null && isValidEmail(account)
        ? t('history.connection.otherAccount', { expected, account })
        : t('history.connection.otherAccountUnnamed', { expected });
  }
  return (
    <p role="alert" className={styles.alert}>
      {text}
    </p>
  );
}

/** Sends an appointment that failed again; not while it already waits to go. */
function RetryButton({ appointmentId, retrying }: { appointmentId: string; retrying: boolean }) {
  const { t } = useTranslation();
  const retry = useRetryCalendarSync();
  return (
    <>
      <button
        type="button"
        className={styles.retry}
        disabled={retrying || retry.isPending}
        onClick={() => {
          retry.mutate(appointmentId);
        }}
      >
        {t('history.operations.retry')}
      </button>
      {retry.isError && (
        <span role="alert" className={styles.retryError}>
          {t('history.operations.retryError')}
        </span>
      )}
    </>
  );
}

/** The customer of a change, or that they are deleted since; a dash for an older change whose customer is not known. */
function CustomerCell({ entry }: { entry: HistoryEntry }) {
  const { t } = useTranslation();
  if (entry.customerName !== '') {
    return <td className={styles.customer}>{entry.customerName}</td>;
  }
  return (
    <td className={styles.forgotten}>
      {t(entry.customerDeleted === true ? 'history.operations.deletedCustomer' : 'history.operations.none')}
    </td>
  );
}

function EntryRow({ entry }: { entry: HistoryEntry }) {
  const { t } = useTranslation();
  const none = t('history.operations.none');
  return (
    <tr className={entry.sync === 'failed' ? styles.failedRow : undefined}>
      <td className={styles.date}>{shortDateTime(entry.doneAt)}</td>
      <td className={entry.subject === 'appointment' ? styles.appointment : styles.subject}>
        {t(`history.operations.subject.${entry.subject}`)}
      </td>
      <CustomerCell entry={entry} />
      <td>{actionText(t, entry)}</td>
      <td className={styles.detail}>{detailText(t, entry) ?? none}</td>
      <td>
        {entry.sync === 'failed' && (
          <div className={styles.failure}>
            <span className={styles.failed}>{t('history.operations.failure')}</span>
            {entry.appointmentId !== undefined && (
              <RetryButton appointmentId={entry.appointmentId} retrying={entry.retrying === true} />
            )}
          </div>
        )}
        {entry.sync === 'succeeded' && <span className={styles.succeeded}>{t('history.operations.success')}</span>}
        {entry.sync === undefined && <span className={styles.none}>{none}</span>}
      </td>
      <td>{authorText(t, entry.doneBy)}</td>
    </tr>
  );
}

/** A column header, with its filter below its name when the filters are shown. */
function ColumnHeader({ label, filter }: { label: string; filter?: ReactNode }) {
  return (
    <th scope="col" className={styles.header}>
      <span>{label}</span>
      {filter}
    </th>
  );
}

/** A dropdown of the values of an enum, with "all" first. */
function SelectFilter<T extends string>({
  label,
  all,
  value,
  values,
  text,
  onChange,
}: {
  label: string;
  all: string;
  value: '' | T;
  values: readonly T[];
  text: (value: T) => string;
  onChange: (value: '' | T) => void;
}) {
  return (
    <select
      aria-label={label}
      className={styles.filter}
      value={value}
      onChange={(event) => {
        onChange(values.find((item) => item === event.target.value) ?? '');
      }}
    >
      <option value="">{all}</option>
      {values.map((item) => (
        <option key={item} value={item}>
          {text(item)}
        </option>
      ))}
    </select>
  );
}

/** A free text, with the values of the history as suggestions. */
function TextFilter({
  id,
  label,
  value,
  suggestions,
  onChange,
}: {
  id: string;
  label: string;
  value: string;
  suggestions: string[] | undefined;
  onChange: (value: string) => void;
}) {
  const { t } = useTranslation();
  return (
    <>
      <input
        type="search"
        // As narrow as its column allows, rather than the width of 20 characters.
        size={1}
        aria-label={label}
        placeholder={t('history.filters.search')}
        className={styles.filter}
        list={id}
        value={value}
        onChange={(event) => {
          onChange(event.target.value);
        }}
      />
      <datalist id={id}>
        {suggestions?.map((suggestion) => (
          <option key={suggestion} value={suggestion} />
        ))}
      </datalist>
    </>
  );
}

/** Waits for the end of the typing before asking for the filtered history. */
const FILTER_DELAY_MS = 300;

/**
 * The latest changes to the customers and the appointments, with what became of those sent to Google Contacts and
 * Google Calendar, and why the connection to Google failed, if it did. The filters under the column headers, hidden at
 * first, narrow the whole history; hiding them clears them.
 */
export function HistoryPage() {
  const { t } = useTranslation();
  const sync = useContactSync();
  const [showFilters, setShowFilters] = useState(false);
  const [filters, setFilters] = useState(NO_FILTERS);
  const settled = useDebouncedValue(filters, FILTER_DELAY_MS);
  const suggestions = useHistorySuggestions(showFilters);
  const query = historyQuery(
    { ...settled, by: authorQuery(t, settled.by, suggestions.data?.admins ?? []) },
    asksDeletedCustomers(t, settled.customer, suggestions.data?.customers ?? []),
  );
  const history = useHistory(query);
  const filtered = Object.keys(query).length > 0;

  function change<K extends keyof HistoryFilters>(key: K) {
    return (value: HistoryFilters[K]) => {
      setFilters((current) => ({ ...current, [key]: value }));
    };
  }

  function filter(node: ReactNode) {
    return showFilters ? node : undefined;
  }

  return (
    <div className={styles.page}>
      <div>
        <h1 className={pageHeader.title}>{t('history.title')}</h1>
        <p className={pageHeader.intro}>{t('history.intro')}</p>
      </div>
      <ConnectionError expected={sync.data?.account} />
      {history.isError && (
        <p role="alert" className={styles.alert}>
          {t('history.loadError')}
        </p>
      )}
      {history.data !== undefined && (
        <section aria-labelledby="history-operations-title" className={dataTable.card}>
          <div className={styles.sectionHeader}>
            <h2 id="history-operations-title" className={styles.sectionTitle}>
              {t('history.operations.title')}
            </h2>
            <button
              type="button"
              className={styles.filtersToggle}
              aria-pressed={showFilters}
              onClick={() => {
                setShowFilters(!showFilters);
                setFilters(NO_FILTERS);
              }}
            >
              <FilterIcon />
              {t('history.filters.toggle')}
            </button>
          </div>
          {history.data.length === 0 && !showFilters ? (
            <p className={styles.empty}>{t('history.operations.empty')}</p>
          ) : (
            <>
              <table className={showFilters ? `${dataTable.table} ${styles.filtering}` : dataTable.table}>
                <thead>
                  <tr>
                    <ColumnHeader
                      label={t('history.operations.column.date')}
                      filter={filter(
                        <div className={styles.dates}>
                          <input
                            type="date"
                            aria-label={t('history.filters.from')}
                            className={styles.filter}
                            value={filters.from}
                            onChange={(event) => {
                              change('from')(event.target.value);
                            }}
                          />
                          <input
                            type="date"
                            aria-label={t('history.filters.to')}
                            className={styles.filter}
                            value={filters.to}
                            onChange={(event) => {
                              change('to')(event.target.value);
                            }}
                          />
                        </div>,
                      )}
                    />
                    <ColumnHeader
                      label={t('history.operations.column.subject')}
                      filter={filter(
                        <SelectFilter
                          label={t('history.filters.subject')}
                          all={t('history.filters.allSubjects')}
                          value={filters.subject}
                          values={SUBJECTS}
                          text={(value) => t(`history.operations.subject.${value}`)}
                          onChange={change('subject')}
                        />,
                      )}
                    />
                    <ColumnHeader
                      label={t('history.operations.column.customer')}
                      filter={filter(
                        <TextFilter
                          id="history-customers"
                          label={t('history.filters.customer')}
                          value={filters.customer}
                          suggestions={
                            suggestions.data && [
                              ...suggestions.data.customers,
                              ...(suggestions.data.customersDeleted ? [t('history.operations.deletedCustomer')] : []),
                            ]
                          }
                          onChange={change('customer')}
                        />,
                      )}
                    />
                    <ColumnHeader
                      label={t('history.operations.column.action')}
                      filter={filter(
                        <SelectFilter
                          label={t('history.filters.action')}
                          all={t('history.filters.allActions')}
                          value={filters.action}
                          values={ACTIONS}
                          text={(value) => t(`history.operations.action.${value}`)}
                          onChange={change('action')}
                        />,
                      )}
                    />
                    <ColumnHeader label={t('history.operations.column.detail')} />
                    <ColumnHeader
                      label={t('history.operations.column.result')}
                      filter={filter(
                        <SelectFilter
                          label={t('history.filters.sync')}
                          all={t('history.filters.allSyncs')}
                          value={filters.sync}
                          values={SYNCS}
                          text={(value) => t(`history.filters.syncValue.${value}`)}
                          onChange={change('sync')}
                        />,
                      )}
                    />
                    <ColumnHeader
                      label={t('history.operations.column.by')}
                      filter={filter(
                        <TextFilter
                          id="history-admins"
                          label={t('history.filters.by')}
                          value={filters.by}
                          suggestions={suggestions.data?.admins.map((author) => authorText(t, author))}
                          onChange={change('by')}
                        />,
                      )}
                    />
                  </tr>
                </thead>
                <tbody>
                  {history.data.map((entry) => (
                    <EntryRow key={entry.id} entry={entry} />
                  ))}
                </tbody>
              </table>
              {history.data.length === 0 && (
                <p className={styles.noMatch}>
                  {filtered ? t('history.filters.noMatch') : t('history.operations.empty')}
                </p>
              )}
            </>
          )}
        </section>
      )}
    </div>
  );
}
