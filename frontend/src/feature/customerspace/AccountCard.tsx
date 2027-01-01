import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import buttons from '../../ui/Button.module.css';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import styles from './AccountCard.module.css';
import { useDeleteAccount } from './useDeleteAccount';

/** At the end of the space: the customer deletes their account themselves, once they have confirmed it. */
export function AccountCard() {
  const { t } = useTranslation();
  const [confirming, setConfirming] = useState(false);
  const deleteAccount = useDeleteAccount();
  return (
    <section className={styles.card} aria-labelledby="account-title">
      <div className={styles.about}>
        <h2 id="account-title" className={styles.title}>
          {t('customerSpace.account.title')}
        </h2>
        <p className={styles.text}>{t('customerSpace.account.text')}</p>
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
        onCancel={() => {
          setConfirming(false);
          deleteAccount.reset();
        }}
      >
        {t('customerSpace.account.deleteText')}
      </ConfirmDialog>
    </section>
  );
}
