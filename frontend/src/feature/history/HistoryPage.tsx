import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router';
import { isValidEmail } from '../../common/email';
import dataTable from '../../ui/DataTable.module.css';
import pageHeader from '../../ui/PageHeader.module.css';
import styles from './HistoryPage.module.css';
import { shortDateTime } from '../contacts/syncDates';
import { useContactSync } from '../contacts/useContactSync';
import { actionText, detailText } from './historyText';
import { useHistory, type HistoryEntry } from './useHistory';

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

function EntryRow({ entry }: { entry: HistoryEntry }) {
  const { t } = useTranslation();
  const none = t('history.operations.none');
  return (
    <tr className={entry.sync === 'failed' ? styles.failedRow : undefined}>
      <td className={styles.date}>{shortDateTime(entry.doneAt)}</td>
      <td className={entry.subject === 'appointment' ? styles.appointment : styles.subject}>
        {t(`history.operations.subject.${entry.subject}`)}
      </td>
      <td className={styles.customer}>{entry.customerName}</td>
      <td>{actionText(t, entry)}</td>
      <td className={styles.detail}>{detailText(t, entry) ?? none}</td>
      <td>
        {entry.sync === 'failed' && <span className={styles.failed}>{t('history.operations.failure')}</span>}
        {entry.sync === 'succeeded' && <span className={styles.succeeded}>{t('history.operations.success')}</span>}
        {entry.sync === undefined && <span className={styles.none}>{none}</span>}
      </td>
      <td>{entry.doneBy}</td>
    </tr>
  );
}

/**
 * The latest changes to the customers and the appointments, with what became of those sent to Google Contacts, and
 * why the connection to Google Contacts failed, if it did.
 */
export function HistoryPage() {
  const { t } = useTranslation();
  const sync = useContactSync();
  const history = useHistory();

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
          <h2 id="history-operations-title" className={styles.sectionTitle}>
            {t('history.operations.title')}
          </h2>
          {history.data.length === 0 ? (
            <p className={styles.empty}>{t('history.operations.empty')}</p>
          ) : (
            <table className={dataTable.table}>
              <thead>
                <tr>
                  <th scope="col">{t('history.operations.column.date')}</th>
                  <th scope="col">{t('history.operations.column.subject')}</th>
                  <th scope="col">{t('history.operations.column.customer')}</th>
                  <th scope="col">{t('history.operations.column.action')}</th>
                  <th scope="col">{t('history.operations.column.detail')}</th>
                  <th scope="col">{t('history.operations.column.result')}</th>
                  <th scope="col">{t('history.operations.column.by')}</th>
                </tr>
              </thead>
              <tbody>
                {history.data.map((entry) => (
                  <EntryRow key={entry.id} entry={entry} />
                ))}
              </tbody>
            </table>
          )}
        </section>
      )}
    </div>
  );
}
