import { useTranslation } from 'react-i18next';
import { INSERT_TYPES } from '../../common/insertTypes';
import { CustomerFormDialog } from '../customer/CustomerFormDialog';
import { EMPTY_FORM } from '../customer/customerForm';
import type { Customer } from '../customer/useCustomers';
import type { ReceivedCallbackRequest } from './CallbackRequestTable';
import { useCreateCustomer } from './useCallbackRequests';

interface CreateCustomerDialogProps {
  request: ReceivedCallbackRequest;
  /** Called with the customer created. */
  onCreated: (customer: Customer) => void;
  onClose: () => void;
}

/** Creates the customer of a request, from a form that starts with what the visitor gave. */
export function CreateCustomerDialog({ request, onCreated, onClose }: CreateCustomerDialogProps) {
  const { t } = useTranslation();
  const creating = useCreateCustomer(request.id);
  return (
    <CustomerFormDialog
      title={t('customers.form.newTitle')}
      initial={{
        ...EMPTY_FORM,
        firstName: request.firstName,
        lastName: request.lastName,
        phone: request.phone,
        // The town alone, to be completed.
        address: request.town,
        inserts: INSERT_TYPES.filter((type) => request.inserts.includes(type)),
      }}
      saving={creating}
      onSaved={onCreated}
      onClose={onClose}
    />
  );
}
