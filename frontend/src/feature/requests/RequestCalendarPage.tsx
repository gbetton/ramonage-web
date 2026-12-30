import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router';
import { inFrance, nowInFrance } from '../../common/franceTime';
import { addDays, mondayOf, parseIsoDate, sameDay, toIsoDate } from '../../common/week';
import { LoadingNotice } from '../../ui/LoadingNotice';
import { useAbsencesOfWeek } from '../absence/useAbsences';
import { roadText, townOf, weekText } from '../appointment/appointmentText';
import { useAppointments, useTravelsToNext, type Appointment } from '../appointment/useAppointments';
import { WeekArrow } from '../appointment/WeekArrow';
import { WeekGrid } from '../appointment/WeekGrid';
import { fullName, sortName } from '../customer/customerText';
import { useDistances } from '../location/useDistances';
import { usePlanningSettings } from '../planning/usePlanningSettings';
import { useWorkingHours } from '../workinghours/useWorkingHours';
import backLink from '../../ui/BackLink.module.css';
import pageHeader from '../../ui/PageHeader.module.css';
import { AnswerButtons } from './AnswerButtons';
import { AnswerNotice } from './AnswerNotice';
import styles from './RequestCalendarPage.module.css';
import { APPOINTMENT_REQUESTS_PATH, requestCalendarPath, type RequestsState } from './appointmentRequestPaths';
import { SlotChoice } from './SlotChoice';
import { useAnswerRequest, type AnswerOutcome } from './useAnswerRequest';
import {
  firstFreeSlot,
  useAppointmentRequests,
  type RequestedSlot,
  type WaitingAppointmentRequest,
} from './useAppointmentRequests';

/**
 * An appointment request in the agenda, on the week of the slot chosen, to see what is around it. The slot, from 1 for
 * the first choice, and another week, if any, are in the address:
 * `/demandes-de-rendez-vous/<id>?creneau=2&semaine=2027-01-18`.
 */
export function RequestCalendarPage() {
  const { t } = useTranslation();
  const { requestId } = useParams();
  const requests = useAppointmentRequests();
  const request = requests.data?.find(({ id }) => id === requestId);
  if (request !== undefined) {
    return <RequestCalendar request={request} />;
  }
  return (
    <>
      <div>
        <BackToRequests />
        <h1 className={pageHeader.title}>{t('appointmentRequests.titleWithoutName')}</h1>
      </div>
      <LoadingNotice loading={requests.isPending} />
      {!requests.isPending && (
        <p role="alert" className={styles.message}>
          {t(requests.isError ? 'appointmentRequests.loadError' : 'appointmentRequests.notWaiting')}
        </p>
      )}
    </>
  );
}

function BackToRequests() {
  const { t } = useTranslation();
  return (
    <Link to={APPOINTMENT_REQUESTS_PATH} className={backLink.back}>
      {t('appointmentRequests.back')}
    </Link>
  );
}

function endOf(startsAt: string, durationMinutes: number): number {
  return new Date(startsAt).getTime() + durationMinutes * 60_000;
}

/** The appointments of the day of the slot that come just before and after it, if any. */
function neighbors(appointments: readonly Appointment[], slot: RequestedSlot | undefined) {
  if (slot === undefined) {
    return { before: undefined, after: undefined };
  }
  const day = inFrance(slot.startsAt);
  const start = new Date(slot.startsAt).getTime();
  const end = endOf(slot.startsAt, slot.durationMinutes);
  const sameDayOnes = appointments.filter(({ startsAt }) => sameDay(inFrance(startsAt), day));
  return {
    before: sameDayOnes.filter((other) => endOf(other.startsAt, other.durationMinutes) <= start).at(-1),
    after: sameDayOnes.find((other) => new Date(other.startsAt).getTime() >= end),
  };
}

function RequestCalendar({ request }: { request: WaitingAppointmentRequest }) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const { customer, slots } = request;
  const [failure, setFailure] = useState<AnswerOutcome>();
  const answer = useAnswerRequest((outcome) => {
    if (outcome.kind === 'accepted' || outcome.kind === 'refused') {
      void navigate(APPOINTMENT_REQUESTS_PATH, { state: { outcome } satisfies RequestsState });
    } else {
      setFailure(outcome);
    }
  });
  const asked = Number(params.get('creneau')) - 1;
  const chosen = slots[asked]?.state === 'free' ? asked : firstFreeSlot(request);
  const slot = slots[chosen];
  // Without any slot still free, the week of the first choice.
  const slotDay = inFrance((slot ?? slots[0])?.startsAt ?? new Date());
  const monday = mondayOf(parseIsoDate(params.get('semaine')) ?? slotDay);

  const appointments = useAppointments(monday);
  const { data: workingHours } = useWorkingHours();
  const absences = useAbsencesOfWeek(monday).data ?? [];
  const travelsToNext = useTravelsToNext(monday).data;
  const travel = usePlanningSettings().data?.travel;
  const all = appointments.data ?? [];
  const { before, after } = neighbors(all, slot);
  const roadIn = useDistances(before?.customer.id, [customer.id]).data?.get(customer.id);
  const roadOut = useDistances(customer.id, after === undefined ? [] : [after.customer.id]).data?.get(
    after?.customer.id ?? '',
  );

  const roads = new Map<string, { meters: number; seconds: number } | undefined>(travelsToNext);
  if (before !== undefined) {
    // The road to the slot, in place of the one to the next appointment: none while it is not known.
    roads.set(before.id, roadIn);
  }
  if (slot !== undefined) {
    roads.set(slot.startsAt, roadOut);
  }
  const travels = new Map(
    [...roads].flatMap(([id, road]) =>
      travel === undefined || road === undefined ? [] : [[id, roadText(t, travel, road)] as const],
    ),
  );

  const slotNumber = chosen === -1 ? undefined : chosen + 1;
  const hasSunday = [...all, ...slots].some(({ startsAt }) => sameDay(inFrance(startsAt), addDays(monday, 6)));

  function choose(index: number) {
    void navigate(requestCalendarPath(request.id, index + 1), { replace: true });
  }

  function showWeek(other: Date) {
    void navigate(requestCalendarPath(request.id, slotNumber, toIsoDate(other)), { replace: true });
  }

  return (
    <>
      <div className={pageHeader.bar}>
        <div>
          <BackToRequests />
          <h1 className={pageHeader.title}>{t('appointmentRequests.titleOf', { name: fullName(customer) })}</h1>
        </div>
        <div className={pageHeader.tools}>
          <WeekArrow
            to="previous"
            onClick={() => {
              showWeek(addDays(monday, -7));
            }}
          />
          <strong className={styles.week}>{weekText(t, monday, addDays(monday, hasSunday ? 6 : 5))}</strong>
          <WeekArrow
            to="next"
            onClick={() => {
              showWeek(addDays(monday, 7));
            }}
          />
        </div>
      </div>
      {failure !== undefined && <AnswerNotice outcome={failure} />}
      <LoadingNotice loading={appointments.isPending} />
      <div className={styles.columns}>
        <div className={styles.agenda}>
          {appointments.isError && (
            <p role="alert" className={styles.agendaMessage}>
              {t('appointments.loadError')}
            </p>
          )}
          <WeekGrid
            monday={monday}
            today={nowInFrance()}
            activeDay={undefined}
            appointments={all}
            loading={appointments.isPending}
            absences={absences}
            workingHours={workingHours}
            travels={travels}
            request={{
              slots: slots.flatMap(({ startsAt, durationMinutes, state }, index) =>
                state === 'free'
                  ? [
                      {
                        id: startsAt,
                        startsAt,
                        durationMinutes,
                        name: sortName(customer),
                        text:
                          index === chosen
                            ? townOf(customer.address)
                            : t('appointmentRequests.choice', { count: index + 1, ordinal: true }),
                        chosen: index === chosen,
                      },
                    ]
                  : [],
              ),
              near: new Set([before, after].flatMap((appointment) => appointment?.id ?? [])),
              onChoose: (startsAt) => {
                choose(slots.findIndex((other) => other.startsAt === startsAt));
              },
              phoneDay: (slotDay.getDay() + 6) % 7,
            }}
          />
        </div>
        <section className={styles.panel} aria-label={t('appointmentRequests.titleWithoutName')}>
          <div>
            <p className={styles.services}>{request.services.map((kind) => t(`services.${kind}.name`)).join(', ')}</p>
            <p className={styles.contact}>
              {customer.phone}
              <br />
              {customer.address}
            </p>
          </div>
          <SlotChoice slots={slots} chosen={chosen} onChoose={choose} />
          <div className={styles.actions}>
            <AnswerButtons request={request} chosen={chosen} answer={answer} />
          </div>
        </section>
      </div>
    </>
  );
}
