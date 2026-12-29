import { useEffect, useId, useRef, useState, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { nowInFrance } from '../../common/franceTime';
import { DiscardChangesDialog } from '../../ui/DiscardChangesDialog';
import { formFields } from '../../ui/formFields';
import { useDiscardConfirmation } from '../../ui/useDiscardConfirmation';
import buttons from '../../ui/Button.module.css';
import textField from '../../ui/TextField.module.css';
import dialogStyles from '../customer/CustomerFormDialog.module.css';
import { slotText } from '../appointment/appointmentText';
import { toIsoDate } from '../appointment/week';
import {
  absenceDetails,
  absenceFormValues,
  emptyAbsenceForm,
  endTimes,
  isAbsenceChanged,
  MAX_TEXT_LENGTH,
  START_TIMES,
  validateAbsence,
  type AbsenceError,
  type AbsenceFormErrors,
  type AbsenceFormValues,
} from './absenceForm';
import styles from './AbsencesCard.module.css';
import { useSaveAbsence, type Absence } from './useAbsences';

interface AbsenceFormDialogProps {
  /** The absence to change, or undefined to add one. */
  absence: Absence | undefined;
  onClose: () => void;
}

type Field = keyof AbsenceFormErrors;

/** The order of the fields, to put the focus on the first one in error. */
const FIELD_ORDER: Field[] = ['date', 'start', 'end'];

/**
 * Adds or changes an absence, in a modal dialog: its day, a whole day or a slot with its start and end, and its text.
 * Closing after a change asks for a confirmation.
 */
export function AbsenceFormDialog({ absence, onClose }: AbsenceFormDialogProps) {
  const { t } = useTranslation();
  const dialog = useRef<HTMLDialogElement>(null);
  const formId = useId();
  const [initial] = useState(() =>
    absence === undefined ? emptyAbsenceForm(toIsoDate(nowInFrance())) : absenceFormValues(absence),
  );
  const [values, setValues] = useState(initial);
  const [submitted, setSubmitted] = useState(false);
  const saveAbsence = useSaveAbsence();
  const found = validateAbsence(values);
  const errors: AbsenceFormErrors = submitted ? found : {};
  const { close, confirmation } = useDiscardConfirmation(isAbsenceChanged(values, initial), onClose);
  const { described, errorMessage, focusFirstInvalid } = formFields({
    formId,
    order: FIELD_ORDER,
    found,
    shown: errors,
    message: (error: AbsenceError) => t(`absences.form.error.${error}`),
    errorClassName: dialogStyles.error,
  });

  useEffect(() => {
    dialog.current?.showModal();
  }, []);

  function change(changes: Partial<AbsenceFormValues>) {
    setValues({ ...values, ...changes });
  }

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    setSubmitted(true);
    if (focusFirstInvalid()) {
      return;
    }
    saveAbsence.mutate({ id: absence?.id, details: absenceDetails(values) }, { onSuccess: onClose });
  }

  function timeSelect(name: 'start' | 'end', times: readonly string[]) {
    return (
      <div className={dialogStyles.field}>
        <label htmlFor={`${formId}-${name}`}>{t(`absences.form.${name}`)}</label>
        <select
          className={`${textField.input} ${textField.select}`}
          value={values[name]}
          onChange={(event) => {
            const time = event.target.value;
            // An end that no longer comes after the start is chosen again.
            change(
              name === 'start' && !endTimes(time).includes(values.end) ? { start: time, end: '' } : { [name]: time },
            );
          }}
          {...described(name)}
        >
          <option value="" disabled>
            {t('absences.form.chooseTime')}
          </option>
          {times.map((time) => (
            <option key={time} value={time}>
              {slotText(t, time)}
            </option>
          ))}
        </select>
        {errorMessage(name)}
      </div>
    );
  }

  return (
    <dialog
      ref={dialog}
      className={`${dialogStyles.dialog} ${styles.dialog}`}
      aria-labelledby={`${formId}-title`}
      onCancel={(event) => {
        // Escape goes through the same check as the close button.
        event.preventDefault();
        close();
      }}
    >
      <div className={dialogStyles.header}>
        <h2 id={`${formId}-title`} className={dialogStyles.title}>
          {absence === undefined ? t('absences.form.newTitle') : t('absences.form.editTitle')}
        </h2>
        <button type="button" className={dialogStyles.close} aria-label={t('dialog.close')} onClick={close}>
          <span aria-hidden="true">{t('dialog.closeSymbol')}</span>
        </button>
      </div>
      <form className={dialogStyles.form} noValidate onSubmit={submit}>
        <div className={dialogStyles.field}>
          <label htmlFor={`${formId}-date`}>{t('absences.form.date')}</label>
          <input
            type="date"
            className={textField.input}
            required
            value={values.date}
            onChange={(event) => {
              change({ date: event.target.value });
            }}
            {...described('date')}
          />
          {errorMessage('date')}
        </div>
        <fieldset className={styles.kind}>
          <legend className={styles.kindLegend}>{t('absences.form.kind')}</legend>
          {(['day', 'slot'] as const).map((kind) => (
            <label key={kind} className={styles.choice}>
              <input
                type="radio"
                name={`${formId}-kind`}
                checked={values.kind === kind}
                onChange={() => {
                  change({ kind });
                }}
              />
              {t(`absences.form.${kind}`)}
            </label>
          ))}
        </fieldset>
        {values.kind === 'slot' && (
          <div className={styles.slot}>
            {timeSelect('start', START_TIMES)}
            {timeSelect('end', endTimes(values.start))}
          </div>
        )}
        <div className={dialogStyles.field}>
          <label htmlFor={`${formId}-text`}>{t('absences.form.text')}</label>
          <input
            id={`${formId}-text`}
            type="text"
            className={textField.input}
            maxLength={MAX_TEXT_LENGTH}
            value={values.text}
            onChange={(event) => {
              change({ text: event.target.value });
            }}
          />
        </div>
        <div className={`${dialogStyles.footer} ${dialogStyles.section}`}>
          {saveAbsence.isError && (
            <p role="alert" className={dialogStyles.saveError}>
              {t('absences.form.saveError')}
            </p>
          )}
          <div className={dialogStyles.buttons}>
            <button type="button" className={buttons.secondary} onClick={close}>
              {t('dialog.cancel')}
            </button>
            <button type="submit" className={buttons.primary} disabled={saveAbsence.isPending}>
              {absence === undefined ? t('absences.form.add') : t('absences.form.save')}
            </button>
          </div>
        </div>
      </form>
      <DiscardChangesDialog {...confirmation} />
    </dialog>
  );
}
