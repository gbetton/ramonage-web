import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, Navigate, useNavigate } from 'react-router';
import { dayTitle, timeText } from '../../common/dateText';
import { inFrance } from '../../common/franceTime';
import type { ServiceKind } from '../../common/services';
import { parseIsoDate } from '../../common/week';
import back from '../../ui/BackLink.module.css';
import buttons from '../../ui/Button.module.css';
import { ServiceChoice } from '../../ui/ServiceChoice';
import styles from './AppointmentRequestPage.module.css';
import type { SpaceState } from './CustomerSpacePage';
import { CUSTOMER_SPACE_PATH } from './customerSpacePaths';
import { SlotCalendar } from './SlotCalendar';
import { SpaceCard, SpaceField, SpaceFields } from './SpaceCard';
import { SpaceScreen } from './SpaceScreen';
import { SlotTakenError, useSendAppointmentRequest, useSpaceFreeSlots } from './useAppointmentRequest';
import type { SpaceCustomer } from './useSpaceCustomer';
import { visitText } from './visitText';

/** Where the signed-in customer asks for an appointment. */
export function AppointmentRequestPage() {
  const { t } = useTranslation();
  return (
    <SpaceScreen>
      {(customer) => (
        <>
          <div>
            <Link to={CUSTOMER_SPACE_PATH} className={back.back}>
              {t('customerSpace.request.back')}
            </Link>
            <h1 className={styles.title}>{t('customerSpace.request.ask')}</h1>
          </div>
          <RequestForm customer={customer} />
        </>
      )}
    </SpaceScreen>
  );
}

/**
 * The services, then the days with a free slot for them, then the times of the day chosen, then the request to send. A
 * customer whose request waits is led back to their space, which shows it.
 */
function RequestForm({ customer }: { customer: SpaceCustomer }) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  // A customer who was refused only has another slot to choose.
  const [services, setServices] = useState<readonly ServiceKind[]>(customer.appointmentRequest?.services ?? []);
  const [chosenDate, setChosenDate] = useState<string>();
  const [chosenStart, setChosenStart] = useState<string>();
  const freeSlots = useSpaceFreeSlots(services);
  const send = useSendAppointmentRequest();

  // Not while this page sends it: it then leaves by itself, to say that the request is sent.
  if (customer.appointmentRequest?.state === 'waiting' && !send.isPending && !send.isSuccess) {
    return <Navigate to={CUSTOMER_SPACE_PATH} replace />;
  }

  const days = freeSlots.data;
  // The first day with a free slot, until one is chosen.
  const day = days?.find(({ date }) => date === chosenDate) ?? days?.find(({ starts }) => starts.length > 0);
  // Not kept when it is no longer free, nor for services that take longer.
  const start = day?.starts.find((time) => time === chosenStart);
  const taken = send.error instanceof SlotTakenError;

  function submit() {
    if (start !== undefined) {
      const sent: SpaceState = { requestSent: true };
      send.mutate(
        { services: [...services], slots: [start] },
        {
          onSuccess: () => {
            void navigate(CUSTOMER_SPACE_PATH, { replace: true, state: sent });
          },
        },
      );
    }
  }

  return (
    <>
      <ServiceChoice
        id="request-services"
        legend={t('customerSpace.request.servicesQuestion')}
        hint={t('customerSpace.request.servicesHint')}
        selected={services}
        onChange={(chosen) => {
          setServices(chosen);
          send.reset();
        }}
      />
      {freeSlots.isError && (
        <div role="alert" className={styles.error}>
          <p className={styles.errorText}>{t('customerSpace.request.loadError')}</p>
          <button
            type="button"
            className={buttons.secondary}
            onClick={() => {
              void freeSlots.refetch();
            }}
          >
            {t('customerSpace.request.retry')}
          </button>
        </div>
      )}
      {freeSlots.isLoading && <p role="status">{t('customerSpace.request.searching')}</p>}
      {days !== undefined && day === undefined && <p>{t('customerSpace.request.noSlot')}</p>}
      {days !== undefined && day !== undefined && (
        <>
          <div className={styles.slots}>
            <SlotCalendar
              days={days}
              value={day.date}
              onChange={(date) => {
                setChosenDate(date);
                setChosenStart(undefined);
              }}
            />
            <section className={styles.day} aria-labelledby="request-day">
              <h2 id="request-day" className={styles.dayTitle}>
                {dayTitle(parseIsoDate(day.date) ?? new Date())}
              </h2>
              {taken && (
                <p role="alert" className={styles.taken}>
                  {t('customerSpace.request.slotTaken')}
                </p>
              )}
              {day.starts.length === 0 ? (
                <p className={styles.text}>{t('customerSpace.request.noSlotOnDay')}</p>
              ) : (
                <div className={styles.times}>
                  {day.starts.map((time) => (
                    <button
                      key={time}
                      type="button"
                      className={styles.time}
                      aria-pressed={time === start}
                      onClick={() => {
                        setChosenDate(day.date);
                        setChosenStart(time);
                        send.reset();
                      }}
                    >
                      {timeText(t, inFrance(time))}
                    </button>
                  ))}
                </div>
              )}
            </section>
          </div>
          <SpaceCard title={t('customerSpace.request.yours')}>
            <SpaceFields>
              <SpaceField label={t('customerSpace.request.services', { count: services.length })}>
                {services.map((kind) => t(`services.${kind}.name`)).join(', ')}
              </SpaceField>
              <SpaceField label={t('customerSpace.request.slot')}>
                {start === undefined ? t('customerSpace.request.noStart') : visitText(t, new Date(start))}
              </SpaceField>
              <SpaceField label={t('customers.field.address')}>{customer.address}</SpaceField>
            </SpaceFields>
            <p className={styles.text}>{t('customerSpace.request.text.waiting')}</p>
            {send.isError && !taken && (
              <p role="alert" className={styles.taken}>
                {t('customerSpace.request.sendError')}
              </p>
            )}
            <button
              type="button"
              className={buttons.primaryLarge}
              disabled={start === undefined || send.isPending}
              onClick={submit}
            >
              {t('customerSpace.request.send')}
            </button>
          </SpaceCard>
        </>
      )}
    </>
  );
}
