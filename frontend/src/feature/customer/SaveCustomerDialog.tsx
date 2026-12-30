import { useTranslation } from 'react-i18next';
import { useAppointmentDates } from '../appointment/useAppointments';
import { CustomerFormDialog } from './CustomerFormDialog';
import { EMPTY_FORM, formValues } from './customerForm';
import { useSaveCustomer, type Customer } from './useCustomers';

interface SaveCustomerDialogProps {
  /** The customer to change, or undefined to add one. */
  customer: Customer | undefined;
  /** Called with the customer saved. */
  onSaved: (customer: Customer) => void;
  onClose: () => void;
}

/** Adds a customer from an empty form, or changes one. */
export function SaveCustomerDialog({ customer, onSaved, onClose }: SaveCustomerDialogProps) {
  const { t } = useTranslation();
  const saving = useSaveCustomer(customer?.id);
  // Until they are known, or without them, the back end still refuses to change the address.
  const dates = useAppointmentDates(customer?.id);
  return (
    <CustomerFormDialog
      title={customer === undefined ? t('customers.form.newTitle') : t('customers.form.editTitle')}
      initial={customer === undefined ? EMPTY_FORM : formValues(customer)}
      plannedAppointment={dates.data?.planned}
      saving={saving}
      onSaved={onSaved}
      onClose={onClose}
    />
  );
}
