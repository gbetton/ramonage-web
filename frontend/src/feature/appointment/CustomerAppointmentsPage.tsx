import { useTranslation } from 'react-i18next';
import { Link, useParams } from 'react-router';
import { inFrance } from '../../common/franceTime';
import dataTable from '../../ui/DataTable.module.css';
import pageHeader from '../../ui/PageHeader.module.css';
import { customerPath } from '../customer/customerPaths';
import { fullName } from '../customer/customerText';
import { useCustomer } from '../customer/useCustomers';
import { savedAppointmentPath } from './appointmentPaths';
import { timeText } from '../../common/dateText';
import { shortDateText } from './appointmentText';
import backLink from '../../ui/BackLink.module.css';
import styles from './CustomerAppointmentsPage.module.css';
import { UnknownCustomerError, useCustomerAppointments } from './useAppointments';
import { addMinutes } from '../../common/week';

/**
 * The appointments of a customer, past and upcoming, the most recent first: each with its day, its times and its
 * notes, and a link to the agenda on it.
 */
export function CustomerAppointmentsPage() {
  const { t } = useTranslation();
  const customerId = useParams().customerId ?? '';
  // Null once the back end says it does not exist.
  const customer = useCustomer(customerId).data ?? undefined;
  const appointments = useCustomerAppointments(customerId);

  return (
    <>
      <div>
        <Link to={customerPath(customerId)} className={backLink.back}>
          {t('appointments.customerHistory.back')}
        </Link>
        <h1 className={pageHeader.title}>
          {customer === undefined
            ? t('appointments.customerHistory.titleWithoutName')
            : t('appointments.customerHistory.title', { name: fullName(customer) })}
          {appointments.isSuccess && <span className={pageHeader.count}>{appointments.data.length}</span>}
        </h1>
      </div>
      <div className={dataTable.card}>
        {appointments.isError ? (
          <p role="alert" className={dataTable.loadError}>
            {appointments.error instanceof UnknownCustomerError
              ? t('appointments.customerHistory.unknownCustomer')
              : t('appointments.customerHistory.loadError')}
          </p>
        ) : !appointments.isSuccess ? null : appointments.data.length === 0 ? (
          <p className={styles.empty}>{t('appointments.customerHistory.empty')}</p>
        ) : (
          <table className={dataTable.table}>
            <thead>
              <tr>
                <th scope="col">{t('appointments.customerHistory.column.date')}</th>
                <th scope="col">{t('appointments.customerHistory.column.time')}</th>
                <th scope="col">{t('appointments.customerHistory.column.notes')}</th>
              </tr>
            </thead>
            <tbody>
              {appointments.data.map((appointment) => {
                const startsAt = inFrance(appointment.startsAt);
                return (
                  <tr key={appointment.id}>
                    <td className={styles.date}>
                      <Link to={savedAppointmentPath(appointment)} className={styles.link}>
                        {shortDateText(startsAt)}
                      </Link>
                    </td>
                    <td className={styles.time}>
                      {t('appointments.timeRange', {
                        start: timeText(t, startsAt),
                        end: timeText(t, addMinutes(startsAt, appointment.durationMinutes)),
                      })}
                    </td>
                    <td className={styles.notes}>{appointment.notes}</td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        )}
      </div>
    </>
  );
}
