import { useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { isValidFrenchPhone, MAX_FRENCH_PHONE_LENGTH } from '../../common/frenchPhone';
import { formFields } from '../../ui/formFields';
import fieldStyles from '../../ui/FormFields.module.css';
import { PhoneInput } from '../../ui/PhoneInput';
import { SpaceAddressInput } from '../address/AddressInput';
import { EditableCard } from './EditableCard';
import { SpaceField } from './SpaceCard';
import { SpaceForm } from './SpaceForm';
import { SpacePhoneUsedError, useSaveContactDetails, type ContactDetails } from './useSaveSpaceCustomer';

/** How to reach the customer and where to go, which they can change. */
export function ContactDetailsCard({ contactDetails }: { contactDetails: ContactDetails }) {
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
      form={(close) => <ContactDetailsForm initial={{ phone, address }} onClose={close} />}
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

function ContactDetailsForm({ initial, onClose }: { initial: ContactDetails; onClose: () => void }) {
  const { t } = useTranslation();
  const formId = useId();
  const [values, setValues] = useState(initial);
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
        setValues({ ...values, [name]: value });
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

  // A number already used is said under its field.
  const failed = saving.isError && !(saving.error instanceof SpacePhoneUsedError);

  return (
    <SpaceForm saving={{ isPending: saving.isPending, isError: failed }} onSubmit={submit} onCancel={onClose}>
      <div className={fieldStyles.field}>
        <label htmlFor={`${formId}-phone`} className={fieldStyles.label}>
          {t('customers.field.phone')}
        </label>
        <PhoneInput {...field('phone', MAX_FRENCH_PHONE_LENGTH)} autoComplete="tel" required />
        {errorMessage('phone')}
      </div>
      <div className={fieldStyles.field}>
        <label htmlFor={`${formId}-address`} className={fieldStyles.label}>
          {t('customers.field.address')}
        </label>
        <SpaceAddressInput {...field('address', MAX_ADDRESS_LENGTH)} />
        {errorMessage('address')}
      </div>
    </SpaceForm>
  );
}
