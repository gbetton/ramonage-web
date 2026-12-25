import { useTranslation } from 'react-i18next';
import { telAddress } from '../../common/telAddress';
import { LoadingNotice } from '../../ui/LoadingNotice';
import { Tags } from '../../ui/Tags';
import { dateAndTime } from '../appointment/appointmentText';
import { sortName } from '../customer/customerText';
import dataTable from '../../ui/DataTable.module.css';
import pageHeader from '../../ui/PageHeader.module.css';
import textLink from '../../ui/TextLink.module.css';
import styles from './CallbackRequestsPage.module.css';
import { useCallbackRequests } from './useCallbackRequests';

/** The visitors who asked to be called back, those who have waited the longest first. */
export function CallbackRequestsPage() {
  const { t } = useTranslation();
  const requests = useCallbackRequests();

  return (
    <>
      <h1 className={pageHeader.title}>
        {t('callbackRequests.title')}
        {requests.isSuccess && requests.data.length > 0 && (
          <span className={pageHeader.count}>{requests.data.length}</span>
        )}
      </h1>
      <LoadingNotice loading={requests.isPending} />
      {!requests.isPending && (
        <div className={dataTable.card}>
          {requests.isError ? (
            <p role="alert" className={dataTable.loadError}>
              {t('callbackRequests.loadError')}
            </p>
          ) : requests.data.length === 0 ? (
            <p className={styles.empty}>{t('callbackRequests.empty')}</p>
          ) : (
            <table className={dataTable.table}>
              <thead>
                <tr>
                  <th scope="col">{t('callbackRequests.column.sentAt')}</th>
                  <th scope="col">{t('callbackRequests.column.name')}</th>
                  <th scope="col">{t('callbackRequests.column.phone')}</th>
                  <th scope="col">{t('callbackRequests.column.town')}</th>
                  <th scope="col">{t('callbackRequests.column.services')}</th>
                </tr>
              </thead>
              <tbody>
                {requests.data.map((request) => (
                  <tr key={request.id}>
                    <td className={styles.sentAt}>{dateAndTime(t, new Date(request.sentAt))}</td>
                    <td className={styles.name}>{sortName(request)}</td>
                    <td className={styles.phone}>
                      <a href={telAddress(request.phone)} className={textLink.link}>
                        {request.phone}
                      </a>
                    </td>
                    <td>{request.town}</td>
                    <td>
                      <Tags tone="ember" labels={request.services.map((kind) => t(`callback.service.${kind}.name`))} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}
    </>
  );
}
