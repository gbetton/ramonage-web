import { useTranslation } from 'react-i18next';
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
  return (
    <CustomerFormDialog
      title={customer === undefined ? t('customers.form.newTitle') : t('customers.form.editTitle')}
      initial={customer === undefined ? EMPTY_FORM : formValues(customer)}
      saving={saving}
      onSaved={onSaved}
      onClose={onClose}
    />
  );
}
