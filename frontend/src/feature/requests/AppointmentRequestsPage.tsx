import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useLocation, useNavigate } from 'react-router';
import { inFrance } from '../../common/franceTime';
import { CalendarIcon } from '../../ui/CalendarIcon';
import { LoadingNotice } from '../../ui/LoadingNotice';
import { shortDayAndMonthText } from '../appointment/appointmentText';
import { fullName } from '../customer/customerText';
import dataTable from '../../ui/DataTable.module.css';
import pageHeader from '../../ui/PageHeader.module.css';
import { AnswerButtons } from './AnswerButtons';
import { AnswerNotice } from './AnswerNotice';
import styles from './AppointmentRequestsPage.module.css';
import { APPOINTMENT_REQUESTS_PATH, requestCalendarPath, type RequestsState } from './appointmentRequestPaths';
import { SlotChoice } from './SlotChoice';
import { useAnswerRequest, type AnswerOutcome } from './useAnswerRequest';
import { useWaitingCounts } from './useWaitingCounts';
import { firstFreeSlot, useAppointmentRequests, type WaitingAppointmentRequest } from './useAppointmentRequests';

/** The appointments that customers ask for, those who have waited the longest first. */
export function AppointmentRequestsPage() {
  const { t } = useTranslation();
  const requests = useAppointmentRequests();
  const navigate = useNavigate();
  const answered = (useLocation().state as RequestsState | null)?.outcome;
  const [outcome, setOutcome] = useState<AnswerOutcome | undefined>(answered);
  const answer = useAnswerRequest(setOutcome);
  // Counted again when the page opens, so that the number in the menu agrees with the list just loaded.
  useWaitingCounts();

  // Said once: the browser keeps the state in its history, and would give it again each time the page is loaded.
  useEffect(() => {
    if (answered !== undefined) {
      void navigate(APPOINTMENT_REQUESTS_PATH, { replace: true, state: null });
    }
  }, [answered, navigate]);

  const waiting = requests.data ?? [];
  return (
    <>
      <h1 className={pageHeader.title}>
        {t('appointmentRequests.title')}
        {waiting.length > 0 && <span className={pageHeader.count}>{waiting.length}</span>}
      </h1>
      {outcome !== undefined && <AnswerNotice outcome={outcome} />}
      <LoadingNotice loading={requests.isPending} />
      {!requests.isPending && (
        <div className={dataTable.card}>
          {requests.isError ? (
            <p role="alert" className={dataTable.loadError}>
              {t('appointmentRequests.loadError')}
            </p>
          ) : waiting.length === 0 ? (
            <p className={styles.empty}>{t('appointmentRequests.empty')}</p>
          ) : (
            <ul className={styles.list}>
              {waiting.map((request) => (
                <RequestItem key={request.id} request={request} answer={answer} />
              ))}
            </ul>
          )}
        </div>
      )}
    </>
  );
}

interface RequestItemProps {
  request: WaitingAppointmentRequest;
  answer: ReturnType<typeof useAnswerRequest>;
}

function RequestItem({ request, answer }: RequestItemProps) {
  const { t } = useTranslation();
  const [picked, setPicked] = useState<number>();
  // The slot picked may be taken meanwhile: back to the first free one.
  const chosen = picked !== undefined && request.slots[picked]?.state === 'free' ? picked : firstFreeSlot(request);
  const { customer } = request;
  return (
    <li className={styles.request}>
      <div className={styles.details}>
        <p className={styles.services}>{request.services.map((kind) => t(`services.${kind}.name`)).join(', ')}</p>
        <h2 className={styles.name}>{fullName(customer)}</h2>
        <p className={styles.contact}>
          {customer.phone}
          <br />
          {customer.address}
          <br />
          {t('appointmentRequests.receivedOn', { date: shortDayAndMonthText(inFrance(request.sentAt)) })}
        </p>
        {request.message !== undefined && (
          <div className={styles.message}>
            <p className={styles.messageTitle}>{t('appointmentRequests.message')}</p>
            <p className={styles.messageText}>{request.message}</p>
          </div>
        )}
      </div>
      <div className={styles.slots}>
        <SlotChoice slots={request.slots} chosen={chosen} onChoose={setPicked} />
      </div>
      <div className={styles.actions}>
        <Link
          to={requestCalendarPath(request.id, chosen === -1 ? undefined : chosen + 1)}
          className={styles.calendar}
          aria-label={t('appointmentRequests.showInCalendarOf', { name: fullName(customer) })}
        >
          <CalendarIcon />
          {t('appointmentRequests.showInCalendar')}
        </Link>
        <AnswerButtons request={request} chosen={chosen} answer={answer} />
      </div>
    </li>
  );
}
