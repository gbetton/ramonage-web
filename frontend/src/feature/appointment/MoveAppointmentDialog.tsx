import type { TFunction } from 'i18next';
import { useTranslation } from 'react-i18next';
import { dayTitle, timeText } from '../../common/dateText';
import { inFrance } from '../../common/franceTime';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { fullName } from '../customer/customerText';
import { CustomerNotice } from './CustomerNotice';
import type { Appointment } from './useAppointments';

interface MoveAppointmentDialogProps {
  open: boolean;
  /** The appointment as it is before the move. */
  appointment: Appointment;
  /** Its new start, as the API takes it. */
  startsAt: string;
  pending: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

/** Asks before moving an upcoming appointment, as its customer is told: from when to when, and how they learn of it. */
export function MoveAppointmentDialog({
  open,
  appointment,
  startsAt,
  pending,
  onConfirm,
  onCancel,
}: MoveAppointmentDialogProps) {
  const { t } = useTranslation();
  return (
    <ConfirmDialog
      open={open}
      title={t('appointments.moveDialog.title')}
      confirmLabel={t('appointments.moveDialog.confirm')}
      destructive={false}
      pending={pending}
      notice={<CustomerNotice customer={appointment.customer} />}
      onConfirm={onConfirm}
      onCancel={onCancel}
    >
      {t('appointments.moveDialog.text', {
        name: fullName(appointment.customer),
        from: momentText(t, appointment.startsAt),
        to: momentText(t, startsAt),
      })}
    </ConfirmDialog>
  );
}

/** "mardi 19 janvier à 10 h" */
function momentText(t: TFunction, startsAt: string): string {
  const start = inFrance(startsAt);
  return t('appointments.moveDialog.moment', { day: dayTitle(start).toLowerCase(), time: timeText(t, start) });
}
