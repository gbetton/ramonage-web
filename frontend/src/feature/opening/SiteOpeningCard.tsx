import { useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import formCard from '../../ui/FormCard.module.css';
import { Switch } from '../../ui/Switch';
import styles from './SiteOpeningCard.module.css';
import { useChangeSiteOpening, useSiteOpening, type SiteOpening } from './useSiteOpening';

/**
 * What is open to the visitors: the public site, and the customer account, which needs the site to be open too. The
 * primary administrator, who [canChange] them, opens or closes each after a confirmation; the others only see their
 * state.
 */
export function SiteOpeningCard({ canChange }: { canChange: boolean }) {
  const { t } = useTranslation();
  const opening = useSiteOpening();

  return (
    <section className={formCard.card} aria-labelledby="site-opening-title">
      <h2 id="site-opening-title" className={formCard.title}>
        {t('opening.title')}
      </h2>
      {opening.isError && (
        <p role="alert" className={formCard.error}>
          {t('opening.loadError')}
        </p>
      )}
      {opening.data !== undefined && (
        <>
          <PublicSiteSetting opening={opening.data} canChange={canChange} />
          <CustomerAccountSetting opening={opening.data} canChange={canChange} />
          {!canChange && <p className={formCard.help}>{t('opening.primaryOnly')}</p>}
        </>
      )}
    </section>
  );
}

interface SettingProps {
  opening: SiteOpening;
  canChange: boolean;
}

function PublicSiteSetting({ opening, canChange }: SettingProps) {
  const { t } = useTranslation();
  const open = opening.publicSite;
  const change = open ? 'close' : 'open';
  const text = t(`opening.publicSite.dialog.${change}.text`);

  return (
    <Setting
      name={t('opening.publicSite.name')}
      state={t(open ? 'opening.publicSite.openText' : 'opening.publicSite.closedText')}
      open={open}
      canChange={canChange}
      changed={{ ...opening, publicSite: !open }}
      dialogTitle={t(`opening.publicSite.dialog.${change}.title`)}
      dialogText={opening.customerAccount ? `${text} ${t(`opening.publicSite.dialog.${change}.withAccount`)}` : text}
      confirmLabel={t(`opening.publicSite.dialog.${change}.confirm`)}
    />
  );
}

function CustomerAccountSetting({ opening, canChange }: SettingProps) {
  const { t } = useTranslation();
  const open = opening.publicSite && opening.customerAccount;
  const change = open ? 'close' : 'open';

  function state() {
    if (!opening.publicSite) {
      return t(opening.customerAccount ? 'opening.customerAccount.keptText' : 'opening.customerAccount.waitingText');
    }
    return t(open ? 'opening.customerAccount.openText' : 'opening.customerAccount.closedText');
  }

  return (
    <Setting
      name={t('opening.customerAccount.name')}
      state={state()}
      open={open}
      canChange={canChange}
      disabled={!opening.publicSite}
      changed={{ ...opening, customerAccount: !open }}
      dialogTitle={t(`opening.customerAccount.dialog.${change}.title`)}
      dialogText={t(`opening.customerAccount.dialog.${change}.text`)}
      confirmLabel={t(`opening.customerAccount.dialog.${change}.confirm`)}
    />
  );
}

interface OneSettingProps {
  name: string;
  /** What its state means for the visitors. */
  state: string;
  open: boolean;
  canChange: boolean;
  disabled?: boolean;
  /** What is open once the change is confirmed. */
  changed: SiteOpening;
  dialogTitle: string;
  dialogText: string;
  confirmLabel: string;
}

/** A line of the card: its name, what its state means, and the switch or, for those who cannot change it, a tag. */
function Setting({
  name,
  state,
  open,
  canChange,
  disabled = false,
  changed,
  dialogTitle,
  dialogText,
  confirmLabel,
}: OneSettingProps) {
  const { t } = useTranslation();
  const changeOpening = useChangeSiteOpening();
  const [confirming, setConfirming] = useState(false);
  const id = useId();

  function closeDialog() {
    setConfirming(false);
    changeOpening.reset();
  }

  return (
    <div className={styles.setting}>
      <div className={styles.description}>
        <span id={`${id}-name`} className={styles.label}>
          {name}
        </span>
        <p id={`${id}-state`} className={formCard.help}>
          {state}
        </p>
      </div>
      {canChange ? (
        <Switch
          checked={open}
          disabled={disabled}
          labelledBy={`${id}-name`}
          describedBy={`${id}-state`}
          onClick={() => {
            setConfirming(true);
          }}
        />
      ) : (
        <span className={open ? styles.open : styles.closed}>{t(open ? 'opening.open' : 'opening.closed')}</span>
      )}
      <ConfirmDialog
        open={confirming}
        title={dialogTitle}
        confirmLabel={confirmLabel}
        destructive={false}
        pending={changeOpening.isPending}
        error={changeOpening.isError ? t('opening.dialogError') : null}
        onCancel={closeDialog}
        onConfirm={() => {
          changeOpening.mutate(changed, { onSuccess: closeDialog });
        }}
      >
        {dialogText}
      </ConfirmDialog>
    </div>
  );
}
