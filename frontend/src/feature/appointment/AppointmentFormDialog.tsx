import { useEffect, useId, useRef, useState, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { DiscardChangesDialog } from '../../ui/DiscardChangesDialog';
import { useDiscardConfirmation } from '../../ui/useDiscardConfirmation';
import buttons from '../../ui/Button.module.css';
import textField from '../../ui/TextField.module.css';
import dialogStyles from '../customer/CustomerFormDialog.module.css';
import { sortName } from '../customer/customerText';
import { useWorkingHours } from '../workinghours/useWorkingHours';
import {
  appointmentDetails,
  durationMinutes,
  emptyForm,
  endAfter,
  endOptions,
  formValues,
  isChanged,
  MAX_NOTES_LENGTH,
  proposedEnd,
  startOptions,
  validateAppointment,
  type AppointmentFormErrors,
  type AppointmentFormValues,
} from './appointmentForm';
import { durationText, slotText, townOf } from './appointmentText';
import { AvailabilityCalendar } from './AvailabilityCalendar';
import { CustomerPicker } from './CustomerPicker';
import { DaySlots } from './DaySlots';
import { DEFAULT_NEARNESS, NearnessSlider } from './NearnessSlider';
import styles from './AppointmentFormDialog.module.css';
import { AppointmentConflictError, useSaveAppointment, type Appointment } from './useAppointments';
import { parseIsoDate } from './week';

interface AppointmentFormDialogProps {
  /** The appointment to change, or undefined to add one. */
  appointment: Appointment | undefined;
  /** For a new appointment: its day, its start ("09:30"), its end and its customer, if already known. */
  day?: Date | undefined;
  start?: string | undefined;
  /** Proposed an hour after the start when not given. */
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
const FIELD_ORDER: Field[] = ['customer', 'date', 'start', 'end'];

/**
 * Adds or changes an appointment, in a modal dialog: the customer, searched as it is typed, the day, the start and the
 * end, then notes. Saving asks no confirmation; closing after a change does.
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
  // Back to the default at each opening of the form.
  const [nearness, setNearness] = useState(DEFAULT_NEARNESS);
  // A start already chosen comes with its end, or else the end proposed, as when the start is chosen in the form.
  const [initial] = useState(() =>
    appointment === undefined
      ? emptyForm(
          day ?? new Date(),
          customer && { id: customer.id, label: label(customer) },
          start,
          end ?? (start && proposedEnd(workingHours, start)),
        )
      : formValues(appointment, label(appointment.customer)),
  );
  const [values, setValues] = useState(initial);
  const [submitted, setSubmitted] = useState(false);
  const [edited, setEdited] = useState<ReadonlySet<Field>>(new Set());
  const saveAppointment = useSaveAppointment();

  const found = validateAppointment(values);
  const errors: AppointmentFormErrors = Object.fromEntries(
    FIELD_ORDER.filter((name) => submitted || edited.has(name)).map((name) => [name, found[name]]),
  );
  const duration = durationMinutes(values);
  const chosenDay = parseIsoDate(values.date);
  const { close, confirmation } = useDiscardConfirmation(isChanged(values, initial), onClose);

  useEffect(() => {
    dialog.current?.showModal();
  }, []);

  function change(changes: Partial<AppointmentFormValues>, field?: Field) {
    setValues({ ...values, ...changes });
    if (field !== undefined) {
      setEdited(new Set(edited).add(field));
    }
  }

  /** Sets the start, from the menu or the day's slots, and moves the end with it unless it was chosen. */
  function chooseStart(time: string) {
    change({ start: time, end: endAfter(workingHours, time, values.end, edited.has('end')) }, 'start');
  }

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    setSubmitted(true);
    const firstInvalid = FIELD_ORDER.find((field) => found[field] !== undefined);
    if (firstInvalid !== undefined) {
      document.getElementById(`${formId}-${firstInvalid}`)?.focus();
      return;
    }
    saveAppointment.mutate({ id: appointment?.id, details: appointmentDetails(values) }, { onSuccess: onSaved });
  }

  function described(name: Field) {
    return {
      id: `${formId}-${name}`,
      'aria-invalid': errors[name] !== undefined,
      'aria-describedby': errors[name] === undefined ? undefined : `${formId}-${name}-error`,
    };
  }

  function errorMessage(name: Field) {
    const error = errors[name];
    return (
      error !== undefined && (
        <span id={`${formId}-${name}-error`} className={dialogStyles.error}>
          {t(`appointments.form.error.${error}`)}
        </span>
      )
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
            <NearnessSlider id={`${formId}-nearness`} value={nearness} onChange={setNearness} />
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
              workingHours={workingHours}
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
            <textarea
              id={`${formId}-notes`}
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
    </dialog>
  );
}
