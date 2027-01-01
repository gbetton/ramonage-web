import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { PRIVACY_POLICY_PATH } from '../../common/privacyPolicyPath';
import buttons from '../../ui/Button.module.css';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { Modal } from '../../ui/Modal';
import textLink from '../../ui/TextLink.module.css';
import styles from './AccountCard.module.css';
import { useDeleteAccount } from './useDeleteAccount';
import type { SpaceCustomer } from './useSpaceCustomer';
import { visitInSentence } from './visitText';

interface AccountCardProps {
  /** Keeps the account from being deleted, in progress or planned. */
  nextAppointment: SpaceCustomer['nextAppointment'];
}

/**
 * At the end of the space: the customer reads how their data is used, and deletes their account themselves, once they
 * have confirmed it. While an appointment is planned, they are told which one instead, and to call.
 */
export function AccountCard({ nextAppointment }: AccountCardProps) {
  const { t } = useTranslation();
  const [confirming, setConfirming] = useState(false);
  const deleteAccount = useDeleteAccount();

  function close() {
    setConfirming(false);
    deleteAccount.reset();
  }

  return (
    <section className={styles.card} aria-labelledby="account-title">
      <div className={styles.heading}>
        <h2 id="account-title" className={styles.title}>
          {t('customerSpace.account.title')}
        </h2>
        {/* In a new tab, so that what is typed in another card of the space stays. */}
        <Link to={PRIVACY_POLICY_PATH} target="_blank" className={textLink.alone}>
          {t('company.privacyPolicy')}
        </Link>
      </div>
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
    </section>
  );
}
