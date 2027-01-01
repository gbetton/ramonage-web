import { useTranslation } from 'react-i18next';
import { longDateText, timeText } from '../../common/dateText';
import { inFrance } from '../../common/franceTime';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { useAppointmentDates } from '../appointment/useAppointments';
import { fullName } from './customerText';
import styles from './DeleteCustomerDialog.module.css';
import { useDeleteCustomer, type Customer } from './useCustomers';

interface DeleteCustomerDialogProps {
  customer: Customer;
  onDeleted: () => void;
  onClose: () => void;
}

/** Deletes a customer once confirmed, with a notice when an appointment of theirs is planned: nobody else tells them. */
export function DeleteCustomerDialog({ customer, onDeleted, onClose }: DeleteCustomerDialogProps) {
  const { t } = useTranslation();
  const deleteCustomer = useDeleteCustomer();
  const planned = useAppointmentDates(customer.id).data?.planned;
  const start = planned && inFrance(planned.startsAt);
  return (
    <ConfirmDialog
      open
      title={t('customers.deleteDialog.title')}
      notice={
        start && (
          <p className={styles.appointment}>
            {t('customers.deleteDialog.appointment', { date: longDateText(start), time: timeText(t, start) })}
          </p>
        )
      }
      confirmLabel={t('customers.delete')}
      pending={deleteCustomer.isPending}
      error={deleteCustomer.isError ? t('customers.deleteDialog.error') : null}
      onCancel={onClose}
      onConfirm={() => {
        deleteCustomer.mutate(customer.id, { onSuccess: onDeleted });
      }}
    >
      {t('customers.deleteDialog.text', { name: fullName(customer) })}
    </ConfirmDialog>
  );
}
