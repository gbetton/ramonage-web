import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useLocation, useNavigate } from 'react-router';
import { AccountCard } from './AccountCard';
import { ContactDetailsCard } from './ContactDetailsCard';
import styles from './CustomerSpacePage.module.css';
import { APPOINTMENT_REQUEST_PATH, CUSTOMER_SPACE_PATH } from './customerSpacePaths';
import { InstallationCard } from './InstallationCard';
import { LastAppointment } from './LastAppointment';
import { NextAppointment } from './NextAppointment';
import { PassingNotice } from './PassingNotice';
import { RequestCard } from './RequestCard';
import { SpaceScreen } from './SpaceScreen';
import { RequestAnsweredError, useCancelAppointmentRequest } from './useAppointmentRequest';

/** What the page to ask for an appointment tells this one, once the request is sent. */
export interface SpaceState {
  requestSent: true;
}

/** The home of the space of the signed-in customer. */
export function CustomerSpacePage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const justSent = (useLocation().state as SpaceState | null)?.requestSent === true;
  const [sent] = useState(justSent);
  // Here rather than in the card of the request, which goes with it.
  const cancel = useCancelAppointmentRequest();

  // Said once: the browser keeps the state in its history, and would give it again each time the page is loaded.
  useEffect(() => {
    if (justSent) {
      void navigate(CUSTOMER_SPACE_PATH, { replace: true, state: null });
    }
  }, [justSent, navigate]);

  return (
    <SpaceScreen
      band={(customer) => (
        <>
          <h1 className={styles.title}>
            {t('customerSpace.greeting', {
              name: [customer.firstName, customer.lastName].filter((part) => part !== undefined).join(' '),
            })}
          </h1>
          <NextAppointment appointment={customer.nextAppointment} address={customer.address} />
          {/* A refused request has its own button, on its card. */}
          {customer.appointmentRequest === undefined && (
            <Link to={APPOINTMENT_REQUEST_PATH} className={styles.request}>
              {t('customerSpace.request.ask')}
            </Link>
          )}
        </>
      )}
    >
      {(customer) => (
        <>
          {/* Nothing to tell any more once the request is answered. */}
          {sent && customer.appointmentRequest?.state === 'waiting' && (
            <PassingNotice>{t('customerSpace.request.sent')}</PassingNotice>
          )}
          {cancel.isSuccess && <PassingNotice>{t('customerSpace.request.cancelled')}</PassingNotice>}
          {cancel.error instanceof RequestAnsweredError && (
            <p role="alert" className={styles.answered}>
              {t('customerSpace.request.answered')}
            </p>
          )}
          {customer.appointmentRequest !== undefined && (
            <RequestCard request={customer.appointmentRequest} onCancel={cancel.mutate} cancelling={cancel} />
          )}
          <LastAppointment appointment={customer.lastAppointment} />
          <div className={styles.cards}>
            <ContactDetailsCard contactDetails={customer} nextAppointment={customer.nextAppointment} />
            <InstallationCard installation={customer} />
          </div>
          <AccountCard nextAppointment={customer.nextAppointment} />
        </>
      )}
    </SpaceScreen>
  );
}
