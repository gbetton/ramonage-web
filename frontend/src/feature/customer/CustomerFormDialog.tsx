import type { UseMutationResult } from '@tanstack/react-query';
import { useEffect, useId, useRef, useState, type ChangeEvent, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { INSERT_TYPES } from '../../common/insertTypes';
import { DiscardChangesDialog } from '../../ui/DiscardChangesDialog';
import { PhoneInput } from '../../ui/PhoneInput';
import { useDiscardConfirmation } from '../../ui/useDiscardConfirmation';
import { AddressInput } from '../address/AddressInput';
import { ChoiceGroup } from './ChoiceGroup';
import {
  customerDetails,
  HEATING_SYSTEMS,
  isChanged,
  MAX_LENGTH,
  toggled,
  validateCustomer,
  type CustomerFormErrors,
  type CustomerFormValues,
  type TextField,
} from './customerForm';
import buttons from '../../ui/Button.module.css';
import textField from '../../ui/TextField.module.css';
import styles from './CustomerFormDialog.module.css';
import { EmailUsedError, type Customer, type CustomerDetails } from './useCustomers';

interface CustomerFormDialogProps {
  title: string;
  /** What the form starts with. */
  initial: CustomerFormValues;
  /** Sends the details once they are valid. */
  saving: Pick<UseMutationResult<Customer, Error, CustomerDetails>, 'mutate' | 'isPending' | 'error'>;
  /** Called with the customer saved. */
  onSaved: (customer: Customer) => void;
  onClose: () => void;
}

/** The order of the fields, to put the focus on the first one in error. */
const FIELD_ORDER: (keyof CustomerFormValues)[] = ['firstName', 'lastName', 'phone', 'email', 'address', 'notes'];

/** The answers about the flue pipe, as toggle buttons. */
const FLUE_PIPE_CHOICES = ['yes', 'no'] as const;

/**
 * The details of a customer to add or change, in a modal dialog over the page: contact details, appliances, then notes.
 * Saving asks no confirmation; closing after a change does.
 */
export function CustomerFormDialog({ title, initial, saving, onSaved, onClose }: CustomerFormDialogProps) {
  const { t } = useTranslation();
  const dialog = useRef<HTMLDialogElement>(null);
  const formId = useId();
  const [values, setValues] = useState(initial);
  const [submitted, setSubmitted] = useState(false);
  // The fields typed in: each one is checked at every key, before the form is sent.
  const [edited, setEdited] = useState<ReadonlySet<keyof CustomerFormValues>>(new Set());

  // The address the back end refused, already used by another customer: in error until it is changed.
  const [usedEmail, setUsedEmail] = useState<string>();

  // A field shows its error as soon as it is typed in, and every field does once the form was sent.
  const found = validateCustomer(values);
  const errors: CustomerFormErrors = Object.fromEntries(
    FIELD_ORDER.filter((name) => submitted || edited.has(name)).map((name) => [name, found[name]]),
  );
  // Not in the way of saving again: the other record may have been corrected meanwhile.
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
        if (error instanceof EmailUsedError) {
          setUsedEmail(details.email);
          document.getElementById(`${formId}-email`)?.focus();
        }
      },
    });
  }

  function change<K extends keyof CustomerFormValues>(name: K, value: CustomerFormValues[K]) {
    setValues({ ...values, [name]: value });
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
          {t(`customers.form.error.${error}`)}
        </span>
      )
    );
  }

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
        </fieldset>
        <div className={`${styles.appliances} ${styles.section}`}>
          <ChoiceGroup
            legend={t('customers.form.inserts')}
            hint={t('customers.form.insertsHint')}
            choices={INSERT_TYPES.map((type) => ({ value: type, label: t(`customers.appliance.insert.${type}`) }))}
            selected={values.inserts}
            onToggle={(type) => {
              change('inserts', toggled(INSERT_TYPES, values.inserts, type));
            }}
          />
          <ChoiceGroup
            legend={t('customers.form.fluePipe')}
            choices={FLUE_PIPE_CHOICES.map((answer) => ({
              value: answer,
              label: t(`customers.appliance.fluePipe.${answer}`),
            }))}
            selected={[values.fluePipe ? 'yes' : 'no']}
            onToggle={(answer) => {
              // One answer at a time, always given.
              change('fluePipe', answer === 'yes');
            }}
          />
          <ChoiceGroup
            legend={t('customers.form.heatingSystems')}
            choices={HEATING_SYSTEMS.map((system) => ({
              value: system,
              label: t(`customers.appliance.heatingSystem.${system}`),
            }))}
            selected={values.heatingSystems}
            onToggle={(system) => {
              change('heatingSystems', toggled(HEATING_SYSTEMS, values.heatingSystems, system));
            }}
          />
        </div>
        <div className={`${styles.field} ${styles.section}`}>
          <label htmlFor={`${formId}-notes`} className={styles.legend}>
            {t('customers.form.notes')}
          </label>
          <textarea className={styles.textarea} rows={3} {...field('notes')} />
        </div>
        <div className={`${styles.footer} ${styles.section}`}>
          {saving.error !== null && !(saving.error instanceof EmailUsedError) && (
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
