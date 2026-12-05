import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router';
import { isValidEmail } from '../../common/email';
import dataTable from '../../ui/DataTable.module.css';
import pageHeader from '../../ui/PageHeader.module.css';
import { CONNECT_URL } from './contactSyncPaths';
import styles from './HistoryPage.module.css';
import { relativeDay, shortDateTime } from './syncDates';
import { useContactSync, type ContactSync, type ContactSyncOperation } from './useContactSync';

/**
 * Why the connection of the Google account failed, as the back end tells it in the `connexion` parameter. The
 * account in `compte` is shown only if it looks like an address: anybody can write it in a link.
 */
function ConnectionError({ expected }: { expected: string | undefined }) {
  const { t } = useTranslation();
  const [searchParams] = useSearchParams();
  const result = searchParams.get('connexion');
  const account = searchParams.get('compte');
  if (result === null) {
    return null;
  }
  let text = t('history.connection.failed');
  if (result === 'autre-compte') {
    // Names the account to choose, once the page knows it.
    if (expected === undefined) {
      return null;
    }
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

function AccountCard({ sync }: { sync: ContactSync }) {
  const { t } = useTranslation();
  return (
    <div className={styles.accountCard}>
      <span className={styles.cardLabel}>{t('history.account.label')}</span>
      <strong className={styles.cardValue}>{sync.account}</strong>
      {sync.connected ? (
        <span className={styles.accountState}>
          <span className={styles.connected}>{t('history.account.connected')}</span>
          {/* Links, not fetches: the browser itself goes to Google and back. */}
          <a className={styles.reconnect} href={CONNECT_URL}>
            {t('history.account.reconnect')}
          </a>
        </span>
      ) : (
        <>
          <span className={styles.notConnected}>{t('history.account.notConnected')}</span>
          <a className={styles.connect} href={CONNECT_URL}>
            {t('history.account.connect')}
          </a>
        </>
      )}
    </div>
  );
}

function LastCard({ last }: { last: ContactSyncOperation | undefined }) {
  const { t } = useTranslation();
  const when = last === undefined ? undefined : relativeDay(last.doneAt, new Date());
  return (
    <div className={styles.card}>
      <span className={styles.cardLabel}>{t('history.last.label')}</span>
      <strong className={styles.cardValue}>
        {when === undefined ? t('history.last.none') : t(`history.last.${when.day}`, when)}
      </strong>
      {last !== undefined &&
        (last.failure ? (
          <span className={styles.failed}>{t('history.operations.failure')}</span>
        ) : (
          <span className={styles.succeeded}>{t('history.operations.success')}</span>
        ))}
    </div>
  );
}

function FailuresCard({ names }: { names: string[] }) {
  const { t } = useTranslation();
  const [first, ...others] = names;
  return (
    <div className={first === undefined ? styles.card : styles.failuresCard}>
      <span className={styles.cardLabel}>{t('history.failures.label')}</span>
      <strong className={styles.cardValue}>{t('history.failures.count', { count: names.length })}</strong>
      {first !== undefined && (
        <span className={styles.failed}>
          {others.length === 0
            ? t('history.failures.one', { name: first })
            : t('history.failures.many', { name: first, count: others.length })}
        </span>
      )}
    </div>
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
          <span className={styles.failed}>
            <strong className={styles.resultTitle}>{t('history.operations.failure')}</strong>
            <span className={styles.reason}>{t(`history.operations.reason.${operation.failure}`)}</span>
          </span>
        ) : (
          <span className={styles.succeeded}>{t('history.operations.success')}</span>
        )}
      </td>
      <td>{operation.doneBy}</td>
    </tr>
  );
}

/** The synchronization with Google Contacts: the account, the latest result, the failures and the operations. */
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
          <div className={styles.cards}>
            <AccountCard sync={sync.data} />
            <LastCard last={sync.data.operations[0]} />
            <FailuresCard names={sync.data.failingCustomers} />
          </div>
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
