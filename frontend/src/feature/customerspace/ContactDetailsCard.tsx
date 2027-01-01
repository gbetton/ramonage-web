import { useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { isValidFrenchPhone, MAX_FRENCH_PHONE_LENGTH } from '../../common/frenchPhone';
import { FixedField } from '../../ui/FixedField';
import { formFields } from '../../ui/formFields';
import fieldStyles from '../../ui/FormFields.module.css';
import { PhoneInput } from '../../ui/PhoneInput';
import { SpaceAddressInput } from '../address/AddressInput';
import { EditableCard } from './EditableCard';
import { SpaceField } from './SpaceCard';
import { SpaceForm } from './SpaceForm';
import {
  SpaceAppointmentPlannedError,
  SpacePhoneUsedError,
  TooManySpacePhonesError,
  useSaveContactDetails,
  type ContactDetails,
} from './useSaveSpaceCustomer';
import type { SpaceCustomer } from './useSpaceCustomer';
import { visitInSentence } from './visitText';

interface ContactDetailsCardProps {
  contactDetails: ContactDetails;
  /** The appointment that keeps the address from being changed, until it ends. */
  nextAppointment: SpaceCustomer['nextAppointment'];
}

/** How to reach the customer and where to go, which they can change. */
export function ContactDetailsCard({ contactDetails, nextAppointment }: ContactDetailsCardProps) {
  const { t } = useTranslation();
  const { phone, address } = contactDetails;
  return (
    <EditableCard
      title={t('customerSpace.contactDetails')}
      editLabel={t('customerSpace.editContactDetails')}
      fields={
        <>
          <SpaceField label={t('customers.field.phone')}>{phone}</SpaceField>
          <SpaceField label={t('customers.field.address')}>{address}</SpaceField>
        </>
      }
      form={(close) => (
        <ContactDetailsForm initial={{ phone, address }} nextAppointment={nextAppointment} onClose={close} />
      )}
    />
  );
}

const FIELD_ORDER = ['phone', 'address'] as const;
type Field = (typeof FIELD_ORDER)[number];

/** The limit of the API. */
const MAX_ADDRESS_LENGTH = 300;

/** Why a field is not valid: the key of its message in `customerSpace.error`. */
type FieldError = 'phoneMissing' | 'phoneInvalid' | 'phoneUsed' | 'addressMissing';

function trimmed({ phone, address }: ContactDetails): ContactDetails {
  return { phone: phone.trim(), address: address.trim() };
}

/** The fields that are missing or not valid; the lengths are already limited by the fields. */
function validate(values: ContactDetails): Partial<Record<Field, FieldError>> {
  const { phone, address } = trimmed(values);
  const errors: Partial<Record<Field, FieldError>> = {};
  if (phone === '') {
    errors.phone = 'phoneMissing';
  } else if (!isValidFrenchPhone(phone)) {
    errors.phone = 'phoneInvalid';
  }
  if (address === '') {
    errors.address = 'addressMissing';
  }
  return errors;
}

interface ContactDetailsFormProps {
  initial: ContactDetails;
  nextAppointment: SpaceCustomer['nextAppointment'];
  onClose: () => void;
}

function ContactDetailsForm({ initial, nextAppointment, onClose }: ContactDetailsFormProps) {
  const { t } = useTranslation();
  const formId = useId();
  const [typed, setTyped] = useState(initial);
  // The appointment may be learned after the address was typed in: it stays the one of the record.
  const values = nextAppointment === undefined ? typed : { ...typed, address: initial.address };
  const [submitted, setSubmitted] = useState(false);
  // The number the back end refused, already used by another customer: in error until it is changed.
  const [usedPhone, setUsedPhone] = useState<string>();
  const saving = useSaveContactDetails();
  const found = validate(values);
  const shown = submitted ? { ...found } : {};
  // Not in the way of saving again: the other record may have been corrected meanwhile.
  if (usedPhone !== undefined && values.phone.trim() === usedPhone) {
    shown.phone = 'phoneUsed';
  }
  const { described, errorMessage, focusFirstInvalid } = formFields({
    formId,
    order: FIELD_ORDER,
    found,
    shown,
    message: (error: FieldError) => t(`customerSpace.error.${error}`),
    errorClassName: fieldStyles.error,
  });

  /** What the two fields have in common. */
  function field(name: Field, maxLength: number) {
    const { id, 'aria-invalid': invalid, 'aria-describedby': describedBy } = described(name);
    return {
      id,
      invalid,
      describedBy,
      maxLength,
      value: values[name],
      onChange: (value: string) => {
        setTyped({ ...typed, [name]: value });
      },
    };
  }

  function submit() {
    setSubmitted(true);
    if (!focusFirstInvalid()) {
      const details = trimmed(values);
      saving.mutate(details, {
        onSuccess: onClose,
        onError: (error) => {
          if (error instanceof SpacePhoneUsedError) {
            setUsedPhone(details.phone);
            document.getElementById(`${formId}-phone`)?.focus();
          }
        },
      });
    }
  }

  // A number already used is said under its field, and a planned appointment in place of the address typed in.
  const addressGivenUp = typed.address !== values.address;
  const saidUnderField =
    saving.error instanceof SpacePhoneUsedError ||
    (saving.error instanceof SpaceAppointmentPlannedError && addressGivenUp);
  const failed = saving.isError && !saidUnderField;

  const tooMany = saving.error instanceof TooManySpacePhonesError;

  return (
    <SpaceForm
      saving={{ isPending: saving.isPending, isError: failed }}
      failure={tooMany ? t('customerSpace.error.tooManyPhones') : undefined}
      onSubmit={submit}
      onCancel={onClose}
    >
      <div className={fieldStyles.field}>
        <label htmlFor={`${formId}-phone`} className={fieldStyles.label}>
          {t('customers.field.phone')}
        </label>
        <PhoneInput {...field('phone', MAX_FRENCH_PHONE_LENGTH)} autoComplete="tel" required />
        {errorMessage('phone')}
      </div>
      {nextAppointment === undefined ? (
        <div className={fieldStyles.field}>
          <label htmlFor={`${formId}-address`} className={fieldStyles.label}>
            {t('customers.field.address')}
          </label>
          <SpaceAddressInput {...field('address', MAX_ADDRESS_LENGTH)} />
          {errorMessage('address')}
        </div>
      ) : (
        <FixedField label={t('customers.field.address')} value={values.address}>
          {t('customerSpace.appointmentPlanned', { visit: visitInSentence(t, new Date(nextAppointment.startsAt)) })}
        </FixedField>
      )}
    </SpaceForm>
  );
}
