import { useEffect, useId, useLayoutEffect, useRef, useState, type ChangeEvent, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { caretAfterFormat, formatPhoneInput } from '../../common/frenchPhone';
import { AddressInput } from '../address/AddressInput';
import {
  customerDetails,
  EMPTY_FORM,
  formValues,
  MAX_LENGTH,
  validateCustomer,
  type CustomerFormErrors,
  type CustomerFormValues,
} from './customerForm';
import buttons from '../../ui/Button.module.css';
import textField from '../../ui/TextField.module.css';
import styles from './CustomerFormDialog.module.css';
import { useSaveCustomer, type Customer } from './useCustomers';

interface CustomerFormDialogProps {
  /** The customer to change, or undefined to add one. */
  customer: Customer | undefined;
  /** Called with the customer saved. */
  onSaved: (customer: Customer) => void;
  onClose: () => void;
}

/** The order of the fields, to put the focus on the first one in error. */
const FIELD_ORDER: (keyof CustomerFormValues)[] = ['firstName', 'lastName', 'phone', 'email', 'address', 'notes'];

/**
 * Adds or changes a customer, in a modal dialog over the list: contact details, then notes. Saving asks no
 * confirmation; closing after a change does.
 */
export function CustomerFormDialog({ customer, onSaved, onClose }: CustomerFormDialogProps) {
  const { t } = useTranslation();
  const dialog = useRef<HTMLDialogElement>(null);
  const phoneInput = useRef<HTMLInputElement>(null);
  const formId = useId();
  const initial = customer === undefined ? EMPTY_FORM : formValues(customer);
  const [values, setValues] = useState(initial);
  // A new object at each change of the phone, so that the caret is placed again even at the same position.
  const [phoneCaret, setPhoneCaret] = useState<{ position: number } | null>(null);
  const [submitted, setSubmitted] = useState(false);
  // The fields typed in: each one is checked at every key, before the form is sent.
  const [edited, setEdited] = useState<ReadonlySet<keyof CustomerFormValues>>(new Set());
  const [confirmingClose, setConfirmingClose] = useState(false);
  const saveCustomer = useSaveCustomer();

  // A field shows its error as soon as it is typed in, and every field does once the form was sent.
  const found = validateCustomer(values);
  const errors: CustomerFormErrors = Object.fromEntries(
    FIELD_ORDER.filter((name) => submitted || edited.has(name)).map((name) => [name, found[name]]),
  );
  const changed = FIELD_ORDER.some((field) => values[field] !== initial[field]);

  useEffect(() => {
    dialog.current?.showModal();
  }, []);

  function close() {
    if (changed) {
      setConfirmingClose(true);
    } else {
      onClose();
    }
  }

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    setSubmitted(true);
    const firstInvalid = FIELD_ORDER.find((field) => found[field] !== undefined);
    if (firstInvalid !== undefined) {
      document.getElementById(`${formId}-${firstInvalid}`)?.focus();
      return;
    }
    saveCustomer.mutate({ id: customer?.id, details: customerDetails(values) }, { onSuccess: onSaved });
  }

  function change(name: keyof CustomerFormValues, value: string) {
    setValues({ ...values, [name]: value });
    setEdited(new Set(edited).add(name));
  }

  // The phone gets its spaces while it is typed, so that it is always in its usual form. React then puts the caret at
  // the end of the field: it goes back after the same digits once the formatted value is shown.
  function changePhone(input: HTMLInputElement | HTMLTextAreaElement) {
    const formatted = formatPhoneInput(input.value);
    setPhoneCaret({ position: caretAfterFormat(input.value, input.selectionStart ?? input.value.length, formatted) });
    change('phone', formatted);
  }

  useLayoutEffect(() => {
    if (phoneCaret !== null) {
      phoneInput.current?.setSelectionRange(phoneCaret.position, phoneCaret.position);
    }
  }, [phoneCaret]);

  function field(name: keyof CustomerFormValues) {
    const error = errors[name];
    return {
      id: `${formId}-${name}`,
      value: values[name],
      maxLength: MAX_LENGTH[name],
      'aria-invalid': error !== undefined,
      'aria-describedby': error === undefined ? undefined : `${formId}-${name}-error`,
      onChange: (event: ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => {
        if (name === 'phone') {
          changePhone(event.target);
        } else {
          change(name, event.target.value);
        }
      },
    };
  }

  function errorMessage(name: keyof CustomerFormValues) {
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
          {customer === undefined ? t('customers.form.newTitle') : t('customers.form.editTitle')}
        </h2>
        <button type="button" className={styles.close} aria-label={t('customers.form.close')} onClick={close}>
          <span aria-hidden="true">{t('customers.form.closeSymbol')}</span>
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
            <input
              ref={phoneInput}
              type="tel"
              className={textField.input}
              autoComplete="off"
              required
              {...field('phone')}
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
        <div className={`${styles.field} ${styles.section}`}>
          <label htmlFor={`${formId}-notes`} className={styles.legend}>
            {t('customers.form.notes')}
          </label>
          <textarea className={styles.textarea} rows={3} {...field('notes')} />
        </div>
        <div className={`${styles.footer} ${styles.section}`}>
          {saveCustomer.isError && (
            <p role="alert" className={styles.saveError}>
              {t('customers.form.saveError')}
            </p>
          )}
          <div className={styles.buttons}>
            <button type="button" className={buttons.secondary} onClick={close}>
              {t('dialog.cancel')}
            </button>
            <button type="submit" className={buttons.primary} disabled={saveCustomer.isPending}>
              {t('customers.form.save')}
            </button>
          </div>
        </div>
      </form>
      <ConfirmDialog
        open={confirmingClose}
        title={t('customers.form.discard.title')}
        confirmLabel={t('customers.form.discard.confirm')}
        cancelLabel={t('customers.form.discard.cancel')}
        onConfirm={onClose}
        onCancel={() => {
          setConfirmingClose(false);
        }}
      >
        {t('customers.form.discard.text')}
      </ConfirmDialog>
    </dialog>
  );
}
