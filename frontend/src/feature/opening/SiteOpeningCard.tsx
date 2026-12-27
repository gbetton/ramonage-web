import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import formCard from '../../ui/FormCard.module.css';
import { Switch } from '../../ui/Switch';
import styles from './SiteOpeningCard.module.css';
import { useChangeSiteOpening, useSiteOpening, type SiteOpening } from './useSiteOpening';

/**
 * Whether the public site is open to the visitors. The primary administrator, who [canChange] it, opens or closes it
 * after a confirmation; the others only see its state.
 */
export function SiteOpeningCard({ canChange }: { canChange: boolean }) {
  const { t } = useTranslation();
  const opening = useSiteOpening();
  const saved = opening.data;
  const open = saved?.publicSite;

  return (
    <section className={formCard.card} aria-labelledby="site-opening-title">
      <div className={styles.heading}>
        <h2 id="site-opening-title" className={formCard.title}>
          {t('opening.title')}
        </h2>
        {open !== undefined && !canChange && (
          <span className={open ? styles.open : styles.closed}>{t(open ? 'opening.open' : 'opening.closed')}</span>
        )}
      </div>
      {opening.isError && (
        <p role="alert" className={formCard.error}>
          {t('opening.loadError')}
        </p>
      )}
      {saved !== undefined &&
        (canChange ? (
          <PublicSiteSwitch opening={saved} />
        ) : (
          <>
            <p className={formCard.help}>{t(open ? 'opening.openText' : 'opening.closedText')}</p>
            <p className={formCard.help}>{t('opening.primaryOnly')}</p>
          </>
        ))}
    </section>
  );
}

function PublicSiteSwitch({ opening }: { opening: SiteOpening }) {
  const { t } = useTranslation();
  const changeOpening = useChangeSiteOpening();
  const [confirming, setConfirming] = useState(false);
  const open = opening.publicSite;
  const change = open ? 'close' : 'open';

  function closeDialog() {
    setConfirming(false);
    changeOpening.reset();
  }

  return (
    <div className={styles.setting}>
      <div className={styles.description}>
        <span id="public-site-label" className={styles.label}>
          {t('opening.switch')}
        </span>
        <p id="public-site-state" className={formCard.help}>
          {t(open ? 'opening.openText' : 'opening.closedText')}
        </p>
      </div>
      <Switch
        checked={open}
        labelledBy="public-site-label"
        describedBy="public-site-state"
        onClick={() => {
          setConfirming(true);
        }}
      />
      <ConfirmDialog
        open={confirming}
        title={t(`opening.dialog.${change}.title`)}
        confirmLabel={t(`opening.dialog.${change}.confirm`)}
        destructive={false}
        pending={changeOpening.isPending}
        error={changeOpening.isError ? t('opening.dialog.error') : null}
        onCancel={closeDialog}
        onConfirm={() => {
          changeOpening.mutate({ ...opening, publicSite: !open }, { onSuccess: closeDialog });
        }}
      >
        {t(`opening.dialog.${change}.text`)}
      </ConfirmDialog>
    </div>
  );
}
