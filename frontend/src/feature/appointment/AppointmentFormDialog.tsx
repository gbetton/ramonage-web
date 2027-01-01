import { useEffect, useId, useRef, useState, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { nowInFrance } from '../../common/franceTime';
import { SERVICE_KINDS, type ServiceKind } from '../../common/services';
import { toggled } from '../../common/toggled';
import { ChoiceGroup } from '../../ui/ChoiceGroup';
import { DiscardChangesDialog } from '../../ui/DiscardChangesDialog';
import { formFields } from '../../ui/formFields';
import { NearnessSlider } from '../../ui/NearnessSlider';
import { useDiscardConfirmation } from '../../ui/useDiscardConfirmation';
import buttons from '../../ui/Button.module.css';
import textField from '../../ui/TextField.module.css';
import dialogStyles from '../customer/CustomerFormDialog.module.css';
import { sortName } from '../customer/customerText';
import { usePlanningSettings } from '../planning/usePlanningSettings';
import { minutesOf, useServiceDurations } from '../services/useServiceDurations';
import { useWorkingHours } from '../workinghours/useWorkingHours';
import {
  appointmentDetails,
  durationMinutes,
  emptyForm,
  endAfter,
  endOptions,
  formValues,
  isChanged,
  movesVisit,
  MAX_NOTES_LENGTH,
  proposedEnd,
  startOptions,
  validateAppointment,
  type AppointmentFieldError,
  type AppointmentFormErrors,
  type AppointmentFormValues,
} from './appointmentForm';
import { durationText, slotText, townOf } from './appointmentText';
import { AvailabilityCalendar } from './AvailabilityCalendar';
import { CustomerPicker } from './CustomerPicker';
import { DaySlots } from './DaySlots';
import { NextSlots } from './NextSlots';
import type { SuggestedSlot } from './proximity';
import styles from './AppointmentFormDialog.module.css';
import { MoveAppointmentDialog } from './MoveAppointmentDialog';
import {
  AppointmentConflictError,
  useSaveAppointment,
  type Appointment,
  type AppointmentDetails,
} from './useAppointments';
import { useNextSlots } from './useNextSlots';
import { parseIsoDate } from '../../common/week';

interface AppointmentFormDialogProps {
  /** The appointment to change, or undefined to add one. */
  appointment: Appointment | undefined;
  /** For a new appointment: its day, its start ("09:30"), its end and its customer, if already known. */
  day?: Date | undefined;
  start?: string | undefined;
  /** Proposed from the time that the services take when not given. */
  end?: string | undefined;
  customer?: CustomerOfForm | undefined;
  onSaved: (appointment: Appointment) => void;
  onClose: () => void;
}

/** What the form shows of a customer. */
interface CustomerOfForm {
  id: string;
  firstName?: string;
  lastName: string;
  address: string;
}

type Field = keyof AppointmentFormErrors;

/** The order of the fields, to put the focus on the first one in error. */
const FIELD_ORDER: Field[] = ['customer', 'services', 'date', 'start', 'end'];

/** How long the services take while the settings are not known: as long as the shortest usual visit. */
const USUAL_MINUTES = 60;

/** Up to which distance or driving time another appointment is near, when the form opens. */
const DEFAULT_NEARNESS = 10;

/**
 * Adds or changes an appointment, in a modal dialog: the customer, searched as it is typed, the services, the day, the start and the
 * end, then notes. Saving asks for a confirmation only to move an upcoming appointment, as its customer is told; closing
 * after a change does too.
 */
export function AppointmentFormDialog({
  appointment,
  day,
  start,
  end,
  customer,
  onSaved,
  onClose,
}: AppointmentFormDialogProps) {
  const { t } = useTranslation();
  const dialog = useRef<HTMLDialogElement>(null);
  const formId = useId();
  // "Durand Camille - Annecy": the customer chosen.
  const label = (chosen: CustomerOfForm) =>
    t('appointments.form.customerChosen', { name: sortName(chosen), town: townOf(chosen.address) });
  const { data: workingHours } = useWorkingHours();
  const { data: durations } = useServiceDurations();
  const servicesMinutes = (services: readonly ServiceKind[]) =>
    durations === undefined ? USUAL_MINUTES : minutesOf(durations, services);
  // Back to the default at each opening of the form.
  const [nearness, setNearness] = useState(DEFAULT_NEARNESS);
  // A start already chosen comes with its end, or else the end proposed, as when the start is chosen in the form.
  const [initial] = useState(() => {
    if (appointment !== undefined) {
      return formValues(appointment, label(appointment.customer));
    }
    const empty = emptyForm(day ?? nowInFrance(), customer && { id: customer.id, label: label(customer) }, start, end);
    return start !== undefined && end === undefined
      ? { ...empty, end: proposedEnd(workingHours, start, servicesMinutes(empty.services)) }
      : empty;
  });
  const [values, setValues] = useState(initial);
  const [submitted, setSubmitted] = useState(false);
  const [edited, setEdited] = useState<ReadonlySet<Field>>(new Set());
  // The move to confirm: what to save, or null for none.
  const [move, setMove] = useState<AppointmentDetails | null>(null);
  const saveAppointment = useSaveAppointment();
  // The distance until the settings are known, as on a new account.
  const travel = usePlanningSettings().data?.travel ?? 'distance';
  const nextSlots = useNextSlots({ customerId: values.customerId, nearness, exceptId: appointment?.id });

  const found = validateAppointment(values);
  const errors: AppointmentFormErrors = Object.fromEntries(
    FIELD_ORDER.filter((name) => submitted || edited.has(name)).map((name) => [name, found[name]]),
  );
  const duration = durationMinutes(values);
  const chosenDay = parseIsoDate(values.date);
  const { close, confirmation } = useDiscardConfirmation(isChanged(values, initial), onClose);
  const { described, errorMessage, focusFirstInvalid } = formFields({
    formId,
    order: FIELD_ORDER,
    found,
    shown: errors,
    message: (error: AppointmentFieldError) => t(`appointments.form.error.${error}`),
    errorClassName: dialogStyles.error,
  });

  useEffect(() => {
    dialog.current?.showModal();
  }, []);

  function change(changes: Partial<AppointmentFormValues>, field?: Field) {
    setValues({ ...values, ...changes });
    if (field !== undefined) {
      setEdited(new Set(edited).add(field));
    }
  }

  /** The end of an appointment that starts at the given time: the one chosen, or else the one proposed. */
  function endFor(time: string, services: readonly ServiceKind[]) {
    return endAfter(workingHours, time, servicesMinutes(services), edited.has('end') ? values.end : undefined);
  }

  /** Sets the day and the start of a suggested slot, and moves the end with it unless it was chosen. */
  function pickSlot(slot: SuggestedSlot) {
    setValues({
      ...values,
      date: slot.date,
      start: slot.time,
      end: endFor(slot.time, values.services),
    });
    setEdited(new Set(edited).add('date').add('start'));
  }

  /** Sets the start, from the menu or the day's slots, and moves the end with it unless it was chosen. */
  function chooseStart(time: string) {
    change({ start: time, end: endFor(time, values.services) }, 'start');
  }

  /** Adds or removes a service, and moves the end with the time they take unless it was chosen. */
  function toggleService(kind: ServiceKind) {
    const services = toggled(SERVICE_KINDS, values.services, kind);
    const end = values.start === '' || services.length === 0 ? values.end : endFor(values.start, services);
    change({ services, end }, 'services');
  }

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    setSubmitted(true);
    if (focusFirstInvalid()) {
      return;
    }
    const details = appointmentDetails(values);
    if (appointment !== undefined && movesVisit(appointment, details)) {
      setMove(details);
    } else {
      save(details);
    }
  }

  function save(details: AppointmentDetails) {
    saveAppointment.mutate(
      { id: appointment?.id, details },
      {
        onSuccess: onSaved,
        // Back to the form, which tells why.
        onError: () => {
          setMove(null);
        },
      },
    );
  }

  return (
    <dialog
      ref={dialog}
      className={dialogStyles.dialog}
      aria-labelledby={`${formId}-title`}
      onCancel={(event) => {
        // Escape goes through the same check as the close button.
        event.preventDefault();
        close();
      }}
    >
      <div className={dialogStyles.header}>
        <h2 id={`${formId}-title`} className={dialogStyles.title}>
          {appointment === undefined ? t('appointments.form.newTitle') : t('appointments.form.editTitle')}
        </h2>
        <button type="button" className={dialogStyles.close} aria-label={t('dialog.close')} onClick={close}>
          <span aria-hidden="true">{t('dialog.closeSymbol')}</span>
        </button>
      </div>
      <form className={dialogStyles.form} noValidate onSubmit={submit}>
        <div className={styles.fields}>
          <div className={`${dialogStyles.field} ${dialogStyles.wide}`}>
            <label htmlFor={`${formId}-customer`}>{t('appointments.form.customer')}</label>
            <CustomerPicker
              id={`${formId}-customer`}
              value={values.customerSearch}
              invalid={errors.customer !== undefined}
              describedBy={errors.customer === undefined ? undefined : `${formId}-customer-error`}
              onType={(text) => {
                // No error while searching: the customer is only missing once the form is sent.
                change({ customerSearch: text, customerId: undefined });
              }}
              onPick={(picked) => {
                change({ customerSearch: label(picked), customerId: picked.id }, 'customer');
              }}
            />
            {errorMessage('customer')}
          </div>
          <div className={dialogStyles.wide}>
            <ChoiceGroup
              id={`${formId}-services`}
              legend={t('appointments.form.services')}
              choices={SERVICE_KINDS.map((kind) => ({ value: kind, label: t(`services.${kind}.name`) }))}
              selected={values.services}
              onToggle={toggleService}
              describedBy={errors.services === undefined ? undefined : `${formId}-services-error`}
            />
            {errorMessage('services')}
          </div>
          <div className={dialogStyles.wide}>
            <NearnessSlider id={`${formId}-nearness`} travel={travel} value={nearness} onChange={setNearness} />
          </div>
          <div className={dialogStyles.wide}>
            <NextSlots id={`${formId}-next`} suggestions={nextSlots} onPick={pickSlot} />
          </div>
          <div className={`${dialogStyles.field} ${dialogStyles.wide}`}>
            <span id={`${formId}-date-label`}>{t('appointments.form.date')}</span>
            <AvailabilityCalendar
              id={`${formId}-date`}
              labelledBy={`${formId}-date-label`}
              describedBy={errors.date === undefined ? undefined : `${formId}-date-error`}
              invalid={errors.date !== undefined}
              value={values.date}
              onChange={(date) => {
                change({ date }, 'date');
              }}
              exceptId={appointment?.id}
              customerId={values.customerId}
              nearness={nearness}
            />
            {errorMessage('date')}
          </div>
          <div className={styles.slots}>
            {workingHours !== undefined && chosenDay !== null && (
              <DaySlots
                day={chosenDay}
                workingHours={workingHours}
                start={values.start}
                onPick={chooseStart}
                exceptId={appointment?.id}
                customerId={values.customerId}
                nearness={nearness}
              />
            )}
            <div className={styles.times}>
              <div className={dialogStyles.field}>
                <label htmlFor={`${formId}-start`}>{t('appointments.form.start')}</label>
                <select
                  className={`${textField.input} ${textField.select}`}
                  required
                  value={values.start}
                  onChange={(event) => {
                    chooseStart(event.target.value);
                  }}
                  {...described('start')}
                >
                  <option value="" disabled>
                    {t('appointments.form.chooseTime')}
                  </option>
                  {startOptions(workingHours, values.start).map((time) => (
                    <option key={time} value={time}>
                      {slotText(t, time)}
                    </option>
                  ))}
                </select>
                {errorMessage('start')}
              </div>
              <div className={dialogStyles.field}>
                <label htmlFor={`${formId}-end`}>{t('appointments.form.end')}</label>
                <select
                  className={`${textField.input} ${textField.select}`}
                  required
                  disabled={values.start === ''}
                  value={values.end}
                  onChange={(event) => {
                    change({ end: event.target.value }, 'end');
                  }}
                  {...described('end')}
                >
                  <option value="" disabled>
                    {t('appointments.form.chooseTime')}
                  </option>
                  {endOptions(workingHours, values.start, values.end).map((time) => (
                    <option key={time} value={time}>
                      {slotText(t, time)}
                    </option>
                  ))}
                </select>
                {errorMessage('end') ||
                  (duration !== null && (
                    <span className={styles.duration}>
                      {t('appointments.form.duration', { duration: durationText(t, duration) })}
                    </span>
                  ))}
              </div>
            </div>
          </div>
          <div className={`${dialogStyles.field} ${dialogStyles.wide}`}>
            <label htmlFor={`${formId}-notes`}>{t('appointments.form.notes')}</label>
            <span id={`${formId}-notes-hint`} className={dialogStyles.hint}>
              {t('customers.field.notesHint')}
            </span>
            <textarea
              id={`${formId}-notes`}
              aria-describedby={`${formId}-notes-hint`}
              className={dialogStyles.textarea}
              rows={3}
              maxLength={MAX_NOTES_LENGTH}
              value={values.notes}
              onChange={(event) => {
                change({ notes: event.target.value });
              }}
            />
          </div>
        </div>
        <div className={`${dialogStyles.footer} ${dialogStyles.section}`}>
          {saveAppointment.isError && (
            <p role="alert" className={dialogStyles.saveError}>
              {saveAppointment.error instanceof AppointmentConflictError
                ? t('appointments.form.conflict')
                : t('appointments.form.saveError')}
            </p>
          )}
          <div className={dialogStyles.buttons}>
            <button type="button" className={buttons.secondary} onClick={close}>
              {t('dialog.cancel')}
            </button>
            <button type="submit" className={buttons.primary} disabled={saveAppointment.isPending}>
              {t('appointments.form.save')}
            </button>
          </div>
        </div>
      </form>
      <DiscardChangesDialog {...confirmation} />
      {appointment !== undefined && move !== null && (
        <MoveAppointmentDialog
          open
          appointment={appointment}
          startsAt={move.startsAt}
          pending={saveAppointment.isPending}
          onConfirm={() => {
            save(move);
          }}
          onCancel={() => {
            setMove(null);
          }}
        />
      )}
    </dialog>
  );
}
