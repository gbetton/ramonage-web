import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import buttons from '../../ui/Button.module.css';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { Modal } from '../../ui/Modal';
import { useDeleteAccount } from './useDeleteAccount';
import type { SpaceCustomer } from './useSpaceCustomer';
import { visitInSentence } from './visitText';

interface DeleteAccountProps {
  /** Keeps the account from being deleted, in progress or planned. */
  nextAppointment: SpaceCustomer['nextAppointment'];
}

/**
 * The button with which the customer deletes their account themselves, once they have confirmed it. While an appointment
 * is planned, they are told which one instead, and to call.
 */
export function DeleteAccount({ nextAppointment }: DeleteAccountProps) {
  const { t } = useTranslation();
  const [confirming, setConfirming] = useState(false);
  const deleteAccount = useDeleteAccount();

  function close() {
    setConfirming(false);
    deleteAccount.reset();
  }

  return (
    <>
      <button
        type="button"
        className={buttons.dangerOutline}
        onClick={() => {
          setConfirming(true);
        }}
      >
        {t('customerSpace.account.delete')}
      </button>
      {nextAppointment === undefined ? (
        <ConfirmDialog
          open={confirming}
          title={t('customerSpace.account.deleteTitle')}
          confirmLabel={t('customerSpace.account.delete')}
          cancelLabel={t('customerSpace.account.keep')}
          pending={deleteAccount.isPending}
          error={deleteAccount.isError ? t('customerSpace.account.deleteError') : null}
          onConfirm={() => {
            deleteAccount.mutate();
          }}
          onCancel={close}
        >
          {t('customerSpace.account.deleteText')}
        </ConfirmDialog>
      ) : (
        <Modal
          open={confirming}
          title={t('customerSpace.account.plannedTitle')}
          text={t('customerSpace.account.plannedText', {
            visit: visitInSentence(t, new Date(nextAppointment.startsAt)),
          })}
          onClose={close}
          actions={
            <button type="button" className={buttons.secondary} onClick={close}>
              {t('dialog.close')}
            </button>
          }
        />
      )}
    </>
  );
}
