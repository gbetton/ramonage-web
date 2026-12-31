import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate, useSearchParams } from 'react-router';
import { inFrance, nowInFrance } from '../../common/franceTime';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { LoadingNotice } from '../../ui/LoadingNotice';
import buttons from '../../ui/Button.module.css';
import pageHeader from '../../ui/PageHeader.module.css';
import { fullName } from '../customer/customerText';
import { useServiceDurations } from '../services/useServiceDurations';
import { useWorkingHours } from '../workinghours/useWorkingHours';
import { AppointmentDetails } from './AppointmentDetails';
import { AppointmentFormDialog } from './AppointmentFormDialog';
import { isUpcoming } from './appointmentForm';
import { appointmentsPath, savedAppointmentPath } from './appointmentPaths';
import { dayTitle } from '../../common/dateText';
import { roadText, weekText } from './appointmentText';
import { CallCustomerNotice } from './CustomerNotice';
import styles from './AppointmentsPage.module.css';
import { useAbsencesOfWeek } from '../absence/useAbsences';
import { usePlanningSettings } from '../planning/usePlanningSettings';
import { useAppointments, useDeleteAppointment, useTravelsToNext, type Appointment } from './useAppointments';
import { fromMinutes } from '../workinghours/workingHours';
import { addDays, minutesOfDay, mondayOf, parseIsoDate, sameDay, toIsoDate } from '../../common/week';
import { WeekArrow } from './WeekArrow';
import { WeekGrid } from './WeekGrid';
import { WeekPicker } from './WeekPicker';

const SUNDAY = 0;

/**
 * The appointments of a week, Monday to Saturday, as a grid, with the details of the one selected next to it. The week,
 * the day chosen in the calendar of the week, until the week changes, and the appointment selected are in the address:
 * `?semaine=2026-12-07&jour=2026-12-10&rdv=<id>`.
 */
export function AppointmentsPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const today = nowInFrance();
  const monday = mondayOf(parseIsoDate(params.get('semaine')) ?? today);
  const selectedId = params.get('rdv') ?? undefined;
  // The day chosen in the calendar, only while its week is shown, and never a Sunday, which the calendar does not offer.
  const chosenDay = parseIsoDate(params.get('jour'));
  const activeDay =
    chosenDay !== null && chosenDay.getDay() !== SUNDAY && sameDay(mondayOf(chosenDay), monday) ? chosenDay : undefined;
  const appointments = useAppointments(monday);
  const { data: workingHours } = useWorkingHours();
  // Known before the form opens, which proposes the end of the appointment from them.
  useServiceDurations();
  const travelsToNext = useTravelsToNext(monday).data;
  const travel = usePlanningSettings().data?.travel;
  // Until the absences are known, or if they cannot be, the week is shown without them.
  const absences = useAbsencesOfWeek(monday).data ?? [];
  const deleteAppointment = useDeleteAppointment();
  const [deleting, setDeleting] = useState(false);
  // The form shown: { appointment: undefined } to add one, with the start chosen in the grid if any; null for none.
  const [form, setForm] = useState<{ appointment: Appointment | undefined; start?: Date; end?: Date } | null>(null);

  const all = appointments.data ?? [];
  const selected = all.find((appointment) => appointment.id === selectedId);
  const hasSunday = all.some((appointment) => sameDay(inFrance(appointment.startsAt), addDays(monday, 6)));
  const week = toIsoDate(monday);
  // Shown once both the roads and how the administrator wants them are known: never a distance for a time.
  const travels = new Map(
    travel === undefined
      ? []
      : [...(travelsToNext?.values() ?? [])].map((road) => [road.appointmentId, roadText(t, travel, road)] as const),
  );
  const day = activeDay && toIsoDate(activeDay);

  function showWeek(other: Date) {
    void navigate(appointmentsPath({ week: toIsoDate(other) }));
  }

  function closeDeleteDialog() {
    setDeleting(false);
    deleteAppointment.reset();
  }

  return (
    <>
      <div className={pageHeader.bar}>
        <h1 className={pageHeader.title}>{t('appointments.title')}</h1>
        <div className={pageHeader.tools}>
          <WeekArrow
            to="previous"
            onClick={() => {
              showWeek(addDays(monday, -7));
            }}
          />
          <WeekPicker
            monday={monday}
            today={today}
            active={activeDay}
            label={weekText(t, monday, addDays(monday, hasSunday ? 6 : 5))}
            onPick={(picked) => {
              void navigate(appointmentsPath({ week: toIsoDate(mondayOf(picked)), day: toIsoDate(picked) }));
            }}
          />
          <WeekArrow
            to="next"
            onClick={() => {
              showWeek(addDays(monday, 7));
            }}
          />
          <button
            type="button"
            className={buttons.secondary}
            onClick={() => {
              void navigate(appointmentsPath());
            }}
          >
            {t('appointments.today')}
          </button>
          <button
            type="button"
            className={buttons.primary}
            onClick={() => {
              setForm({ appointment: undefined });
            }}
          >
            {t('appointments.new')}
          </button>
        </div>
      </div>
      <LoadingNotice loading={appointments.isPending} />
      <div className={styles.columns}>
        <div className={styles.agenda}>
          {appointments.isError && (
            <p role="alert" className={styles.message}>
              {t('appointments.loadError')}
            </p>
          )}
          <WeekGrid
            monday={monday}
            today={today}
            appointments={all}
            loading={appointments.isPending}
            absences={absences}
            workingHours={workingHours}
            travels={travels}
            activeDay={activeDay}
            selectedId={selectedId}
            onSelect={(appointment) => {
              void navigate(appointmentsPath({ week, day, id: appointment.id }));
            }}
            onPickSlot={(start, end) => {
              setForm({ appointment: undefined, start, end });
            }}
          />
        </div>
        {selected !== undefined && (
          <AppointmentDetails
            appointment={selected}
            onEdit={() => {
              setForm({ appointment: selected });
            }}
            onDelete={() => {
              setDeleting(true);
            }}
            onClose={() => {
              void navigate(appointmentsPath({ week, day }));
            }}
          />
        )}
      </div>
      {form !== null && (
        <AppointmentFormDialog
          appointment={form.appointment}
          // A new appointment is on the slot chosen, or else the day chosen in the calendar, or else today in the current
          // week, and on Monday in another.
          day={form.start ?? activeDay ?? (sameDay(mondayOf(today), monday) ? today : monday)}
          start={form.start && fromMinutes(minutesOfDay(form.start))}
          end={form.end && fromMinutes(minutesOfDay(form.end))}
          onClose={() => {
            setForm(null);
          }}
          onSaved={(saved) => {
            setForm(null);
            void navigate(savedAppointmentPath(saved));
          }}
        />
      )}
      <ConfirmDialog
        open={deleting && selected !== undefined}
        title={t('appointments.deleteDialog.title')}
        confirmLabel={t('appointments.delete')}
        pending={deleteAppointment.isPending}
        error={deleteAppointment.isError ? t('appointments.deleteDialog.error') : null}
        // The others are told by email; nobody waits for a past appointment.
        notice={
          selected !== undefined &&
          !selected.customer.hasEmail &&
          isUpcoming(selected) && <CallCustomerNotice phone={selected.customer.phone} />
        }
        onCancel={closeDeleteDialog}
        onConfirm={() => {
          if (selected !== undefined) {
            deleteAppointment.mutate(selected.id, {
              onSuccess: () => {
                closeDeleteDialog();
                void navigate(appointmentsPath({ week, day }));
              },
            });
          }
        }}
      >
        {selected !== undefined &&
          t('appointments.deleteDialog.text', {
            name: fullName(selected.customer),
            day: dayTitle(inFrance(selected.startsAt)).toLowerCase(),
          })}
      </ConfirmDialog>
    </>
  );
}
