import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import type { components } from '../../api/schema';
import { INSERT_TYPES } from '../../common/insertTypes';
import { telAddress } from '../../common/telAddress';
import { Tags } from '../../ui/Tags';
import { dateAndTime } from '../appointment/appointmentText';
import { sortName } from '../customer/customerText';
import dataTable from '../../ui/DataTable.module.css';
import textLink from '../../ui/TextLink.module.css';
import hidden from '../../ui/VisuallyHidden.module.css';
import styles from './CallbackRequestTable.module.css';

export type ReceivedCallbackRequest = components['schemas']['ReceivedCallbackRequest'];

interface CallbackRequestTableProps {
  requests: ReceivedCallbackRequest[];
  /** Whether these are the handled requests: greyed out, with the time they were handled. */
  handled?: boolean;
  /** The button at the end of the row of a request. */
  action: (request: ReceivedCallbackRequest) => ReactNode;
}

/** Callback requests in the order given, a row each. */
export function CallbackRequestTable({ requests, handled = false, action }: CallbackRequestTableProps) {
  const { t } = useTranslation();
  return (
    <table className={dataTable.table}>
      <thead>
        <tr>
          <th scope="col" className={styles.date}>
            {t(handled ? 'callbackRequests.column.handledAt' : 'callbackRequests.column.sentAt')}
          </th>
          <th scope="col" className={styles.name}>
            {t('callbackRequests.column.name')}
          </th>
          <th scope="col" className={styles.phone}>
            {t('callbackRequests.column.phone')}
          </th>
          <th scope="col" className={styles.town}>
            {t('callbackRequests.column.town')}
          </th>
          <th scope="col">{t('callbackRequests.column.services')}</th>
          <th scope="col">
            <span className={hidden.visuallyHidden}>{t('callbackRequests.column.actions')}</span>
          </th>
        </tr>
      </thead>
      <tbody className={handled ? styles.handled : undefined}>
        {requests.map((request) => (
          <tr key={request.id}>
            <td className={styles.number}>{dateAndTime(t, new Date(request.handledAt ?? request.sentAt))}</td>
            <td className={styles.visitor}>{sortName(request)}</td>
            <td className={styles.number}>
              <a href={telAddress(request.phone)} className={textLink.link}>
                {request.phone}
              </a>
            </td>
            <td>{request.town}</td>
            <td>
              <Tags
                tone={handled ? 'stone' : 'ember'}
                labels={request.services.map((kind) => t(`callback.service.${kind}.name`))}
              />
              {request.inserts.length > 0 && (
                <div className={styles.inserts}>
                  {t('callbackRequests.inserts', {
                    types: INSERT_TYPES.filter((type) => request.inserts.includes(type))
                      .map((type) => t(`customers.appliance.insert.${type}`).toLowerCase())
                      .join(', '),
                  })}
                </div>
              )}
            </td>
            <td className={styles.action}>{action(request)}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}
