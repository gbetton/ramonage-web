import type { UseMutationResult } from '@tanstack/react-query';
import { useEffect, useId, useRef, useState, type ChangeEvent, type SubmitEvent } from 'react';
import { Trans, useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { FluePipeChoice, HeatingSystemChoices, InsertChoices } from '../../ui/ApplianceChoices';
import { DiscardChangesDialog } from '../../ui/DiscardChangesDialog';
import { FixedField } from '../../ui/FixedField';
import { PhoneInput } from '../../ui/PhoneInput';
import { useDiscardConfirmation } from '../../ui/useDiscardConfirmation';
import { inFrance } from '../../common/franceTime';
import { AddressInput } from '../address/AddressInput';
import { savedAppointmentPath } from '../appointment/appointmentPaths';
import { dateAndTime } from '../appointment/appointmentText';
import type { AppointmentDate } from '../appointment/useAppointments';
import {
  customerDetails,
  isChanged,
  MAX_LENGTH,
  validateCustomer,
  type CustomerFormErrors,
  type CustomerFormValues,
  type TextField,
} from './customerForm';
import buttons from '../../ui/Button.module.css';
import textField from '../../ui/TextField.module.css';
import textLink from '../../ui/TextLink.module.css';
import styles from './CustomerFormDialog.module.css';
import { customerPath } from './customerPaths';
import { fullName } from './customerText';
import {
  AppointmentPlannedError,
  EmailUsedError,
  PhoneUsedError,
  type Customer,
  type CustomerDetails,
  type CustomerName,
} from './useCustomers';

interface CustomerFormDialogProps {
  title: string;
  /** What the form starts with. */
  initial: CustomerFormValues;
  /** The appointment that keeps the address from being changed, if any. */
  plannedAppointment?: AppointmentDate | undefined;
  /** Sends the details once they are valid. */
  saving: Pick<UseMutationResult<Customer, Error, CustomerDetails>, 'mutate' | 'isPending' | 'error'>;
  /** Called with the customer saved. */
  onSaved: (customer: Customer) => void;
  onClose: () => void;
}

/** The order of the fields, to put the focus on the first one in error. */
const FIELD_ORDER: (keyof CustomerFormValues)[] = ['firstName', 'lastName', 'phone', 'email', 'address', 'notes'];

/**
 * The details of a customer to add or change, in a modal dialog over the page: contact details, appliances, then notes.
 * Saving asks no confirmation; closing after a change does.
 */
export function CustomerFormDialog({
  title,
  initial,
  plannedAppointment,
  saving,
  onSaved,
  onClose,
}: CustomerFormDialogProps) {
  const { t } = useTranslation();
  const dialog = useRef<HTMLDialogElement>(null);
  const formId = useId();
  const [typed, setTyped] = useState(initial);
  // The appointment may be learned after the address was typed in: it stays the one of the record.
  const values = plannedAppointment === undefined ? typed : { ...typed, address: initial.address };
  const [submitted, setSubmitted] = useState(false);
  // The fields typed in: each one is checked at every key, before the form is sent.
  const [edited, setEdited] = useState<ReadonlySet<keyof CustomerFormValues>>(new Set());

  // What the back end refused, already used by another customer: in error until it is changed.
  const [usedPhone, setUsedPhone] = useState<{ phone: string; holder: CustomerName }>();
  const [usedEmail, setUsedEmail] = useState<string>();

  // A field shows its error as soon as it is typed in, and every field does once the form was sent.
  const found = validateCustomer(values);
  const errors: CustomerFormErrors = Object.fromEntries(
    FIELD_ORDER.filter((name) => submitted || edited.has(name)).map((name) => [name, found[name]]),
  );
  // Not in the way of saving again: the other record may have been corrected meanwhile.
  if (values.phone.trim() === usedPhone?.phone) {
    errors.phone = 'phoneUsed';
  }
  if (usedEmail !== undefined && values.email.trim() === usedEmail) {
    errors.email = 'emailUsed';
  }
  const { close, confirmation } = useDiscardConfirmation(isChanged(values, initial), onClose);

  useEffect(() => {
    dialog.current?.showModal();
  }, []);

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    setSubmitted(true);
    const firstInvalid = FIELD_ORDER.find((field) => found[field] !== undefined);
    if (firstInvalid !== undefined) {
      document.getElementById(`${formId}-${firstInvalid}`)?.focus();
      return;
    }
    const details = customerDetails(values);
    saving.mutate(details, {
      onSuccess: onSaved,
      onError: (error) => {
        if (error instanceof PhoneUsedError) {
          setUsedPhone({ phone: details.phone, holder: error.holder });
          document.getElementById(`${formId}-phone`)?.focus();
        } else if (error instanceof EmailUsedError) {
          setUsedEmail(details.email);
          document.getElementById(`${formId}-email`)?.focus();
        }
      },
    });
  }

  function change<K extends keyof CustomerFormValues>(name: K, value: CustomerFormValues[K]) {
    setTyped({ ...typed, [name]: value });
    setEdited(new Set(edited).add(name));
  }

  function field(name: TextField) {
    const error = errors[name];
    return {
      id: `${formId}-${name}`,
      value: values[name],
      maxLength: MAX_LENGTH[name],
      'aria-invalid': error !== undefined,
      'aria-describedby': error === undefined ? undefined : `${formId}-${name}-error`,
      onChange: (event: ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => {
        change(name, event.target.value);
      },
    };
  }

  function errorMessage(name: TextField) {
    const error = errors[name];
    return (
      error !== undefined && (
        <span id={`${formId}-${name}-error`} className={styles.error}>
          {error === 'phoneUsed' && usedPhone !== undefined ? (
            <PhoneUsedMessage holder={usedPhone.holder} />
          ) : (
            t(`customers.form.error.${error}`)
          )}
        </span>
      )
    );
  }

  // The notice that took the place of the address typed in says why it was refused.
  const addressGivenUp = typed.address !== values.address;
  const saidUnderField =
    saving.error instanceof PhoneUsedError ||
    saving.error instanceof EmailUsedError ||
    (saving.error instanceof AppointmentPlannedError && addressGivenUp);

  return (
    <dialog
      ref={dialog}
      className={styles.dialog}
      aria-labelledby={`${formId}-title`}
      onCancel={(event) => {
        // Escape goes through the same check as the close button.
        event.preventDefault();
        close();
      }}
    >
      <div className={styles.header}>
        <h2 id={`${formId}-title`} className={styles.title}>
          {title}
        </h2>
        <button type="button" className={styles.close} aria-label={t('dialog.close')} onClick={close}>
          <span aria-hidden="true">{t('dialog.closeSymbol')}</span>
        </button>
      </div>
      <form className={styles.form} noValidate onSubmit={submit}>
        <fieldset className={styles.contact}>
          <legend className={styles.legend}>{t('customers.form.contact')}</legend>
          <div className={styles.field}>
            <label htmlFor={`${formId}-firstName`}>{t('customers.form.firstName')}</label>
            <input type="text" className={textField.input} autoComplete="off" {...field('firstName')} />
          </div>
          <div className={styles.field}>
            <label htmlFor={`${formId}-lastName`}>{t('customers.form.lastName')}</label>
            <input type="text" className={textField.input} autoComplete="off" required {...field('lastName')} />
            {errorMessage('lastName')}
          </div>
          <div className={styles.field}>
            <label htmlFor={`${formId}-phone`}>{t('customers.form.phone')}</label>
            <PhoneInput
              id={`${formId}-phone`}
              value={values.phone}
              maxLength={MAX_LENGTH.phone}
              required
              invalid={errors.phone !== undefined}
              describedBy={errors.phone === undefined ? undefined : `${formId}-phone-error`}
              onChange={(phone) => {
                change('phone', phone);
              }}
            />
            {errorMessage('phone')}
          </div>
          <div className={styles.field}>
            <label htmlFor={`${formId}-email`}>{t('customers.form.email')}</label>
            <input type="email" className={textField.input} autoComplete="off" {...field('email')} />
            {errorMessage('email')}
          </div>
          {plannedAppointment === undefined ? (
            <div className={`${styles.field} ${styles.wide}`}>
              <label htmlFor={`${formId}-address`}>{t('customers.form.address')}</label>
              <AddressInput
                id={`${formId}-address`}
                value={values.address}
                maxLength={MAX_LENGTH.address}
                invalid={errors.address !== undefined}
                describedBy={errors.address === undefined ? undefined : `${formId}-address-error`}
                onChange={(address) => {
                  change('address', address);
                }}
              />
              {errorMessage('address')}
            </div>
          ) : (
            <div className={styles.wide}>
              <FixedField label={t('customers.field.address')} value={values.address}>
                <AppointmentPlannedMessage appointment={plannedAppointment} />
              </FixedField>
            </div>
          )}
        </fieldset>
        <div className={`${styles.appliances} ${styles.section}`}>
          <InsertChoices
            selected={values.inserts}
            hint={t('customers.form.insertsHint')}
            onChange={(inserts) => {
              change('inserts', inserts);
            }}
          />
          <FluePipeChoice
            present={values.fluePipe}
            onChange={(present) => {
              change('fluePipe', present);
            }}
          />
          <HeatingSystemChoices
            selected={values.heatingSystems}
            onChange={(heatingSystems) => {
              change('heatingSystems', heatingSystems);
            }}
          />
        </div>
        <div className={`${styles.field} ${styles.section}`}>
          <label htmlFor={`${formId}-notes`} className={styles.legend}>
            {t('customers.form.notes')}
          </label>
          <span id={`${formId}-notes-hint`} className={styles.hint}>
            {t('customers.field.notesHint')}
          </span>
          <textarea
            className={styles.textarea}
            rows={3}
            {...field('notes')}
            aria-describedby={`${formId}-notes-hint`}
          />
        </div>
        <div className={`${styles.footer} ${styles.section}`}>
          {saving.error !== null && !saidUnderField && (
            <p role="alert" className={styles.saveError}>
              {t('customers.form.saveError')}
            </p>
          )}
          <div className={styles.buttons}>
            <button type="button" className={buttons.secondary} onClick={close}>
              {t('dialog.cancel')}
            </button>
            <button type="submit" className={buttons.primary} disabled={saving.isPending}>
              {t('customers.form.save')}
            </button>
          </div>
        </div>
      </form>
      <DiscardChangesDialog {...confirmation} />
    </dialog>
  );
}

/** Whose number it is, with a link to their record: in a new tab, so that what is typed in the form stays. */
function PhoneUsedMessage({ holder }: { holder: CustomerName }) {
  return (
    <Trans
      i18nKey="customers.form.error.phoneUsed"
      components={{
        customer: (
          <Link to={customerPath(holder.id)} target="_blank" className={textLink.link}>
            {fullName(holder)}
          </Link>
        ),
      }}
    />
  );
}

/** Which appointment keeps the address from being changed, with a link to it: in a new tab, like a customer's. */
function AppointmentPlannedMessage({ appointment }: { appointment: AppointmentDate }) {
  const { t } = useTranslation();
  return (
    <Trans
      i18nKey="customers.form.appointmentPlanned"
      components={{
        appointment: (
          <Link to={savedAppointmentPath(appointment)} target="_blank" className={textLink.link}>
            {dateAndTime(t, inFrance(appointment.startsAt))}
          </Link>
        ),
      }}
    />
  );
}
