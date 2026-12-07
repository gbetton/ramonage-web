import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router';
import { isValidEmail } from '../../common/email';
import dataTable from '../../ui/DataTable.module.css';
import pageHeader from '../../ui/PageHeader.module.css';
import styles from './HistoryPage.module.css';
import { shortDateTime } from './syncDates';
import { useContactSync, type ContactSyncOperation } from './useContactSync';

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

function OperationRow({ operation }: { operation: ContactSyncOperation }) {
  const { t } = useTranslation();
  return (
    <tr className={operation.failure ? styles.failedRow : undefined}>
      <td className={styles.date}>{shortDateTime(operation.doneAt)}</td>
      <td className={styles.customer}>{operation.customerName}</td>
      <td>{t(`history.operations.action.${operation.action}`)}</td>
      <td>
        {operation.failure ? (
          <span className={styles.failed}>{t('history.operations.failure')}</span>
        ) : (
          <span className={styles.succeeded}>{t('history.operations.success')}</span>
        )}
      </td>
      <td>{operation.doneBy}</td>
    </tr>
  );
}

/** The synchronization with Google Contacts: the latest operations, and why the connection failed, if it did. */
export function HistoryPage() {
  const { t } = useTranslation();
  const sync = useContactSync();

  return (
    <div className={styles.page}>
      <div>
        <h1 className={pageHeader.title}>{t('history.title')}</h1>
        <p className={pageHeader.intro}>{t('history.intro')}</p>
      </div>
      <ConnectionError expected={sync.data?.account} />
      {sync.isError && (
        <p role="alert" className={styles.alert}>
          {t('history.loadError')}
        </p>
      )}
      {sync.data !== undefined && (
        <>
          <section aria-labelledby="history-operations-title" className={dataTable.card}>
            <h2 id="history-operations-title" className={styles.sectionTitle}>
              {t('history.operations.title')}
            </h2>
            {sync.data.operations.length === 0 ? (
              <p className={styles.empty}>{t('history.operations.empty')}</p>
            ) : (
              <table className={dataTable.table}>
                <thead>
                  <tr>
                    <th scope="col">{t('history.operations.column.date')}</th>
                    <th scope="col">{t('history.operations.column.customer')}</th>
                    <th scope="col">{t('history.operations.column.action')}</th>
                    <th scope="col">{t('history.operations.column.result')}</th>
                    <th scope="col">{t('history.operations.column.by')}</th>
                  </tr>
                </thead>
                <tbody>
                  {sync.data.operations.map((operation) => (
                    <OperationRow key={operation.id} operation={operation} />
                  ))}
                </tbody>
              </table>
            )}
          </section>
        </>
      )}
    </div>
  );
}
