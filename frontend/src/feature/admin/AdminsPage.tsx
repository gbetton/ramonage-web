import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import type { components } from '../../api/schema';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import { AbsencesCard } from '../absence/AbsencesCard';
import { useCurrentAdmin } from '../auth/useCurrentAdmin';
import { CompanySettingsForm } from '../company/CompanySettingsForm';
import { SiteOpeningCard } from '../opening/SiteOpeningCard';
import { PlanningSettingsForm } from '../planning/PlanningSettingsForm';
import { RouteSettingsForm } from '../route/RouteSettingsForm';
import { ServiceDurationsForm } from '../services/ServiceDurationsForm';
import { WorkingHoursForm } from '../workinghours/WorkingHoursForm';
import { AddAdminForm } from './AddAdminForm';
import { AdminNameCell } from './AdminNameCell';
import { normalizeEmail } from './adminEmail';
import buttons from '../../ui/Button.module.css';
import dataTable from '../../ui/DataTable.module.css';
import pageHeader from '../../ui/PageHeader.module.css';
import styles from './AdminsPage.module.css';
import { useAdmins, useRemoveAdmin } from './useAdmins';
import hidden from '../../ui/VisuallyHidden.module.css';

type Admin = components['schemas']['Admin'];

const ADDED_ON_FORMAT = new Intl.DateTimeFormat('fr-FR', { day: 'numeric', month: 'short', year: 'numeric' });

/** The Google accounts allowed to sign in to the instance, and the form to add one. */
export function AdminsPage() {
  const { t } = useTranslation();
  const { data: currentAdmin } = useCurrentAdmin();
  const admins = useAdmins();
  const removeAdmin = useRemoveAdmin();
  const [toRemove, setToRemove] = useState<Admin | null>(null);

  const isSelf = (admin: Admin) =>
    currentAdmin !== null && currentAdmin !== undefined && normalizeEmail(currentAdmin.email) === admin.email;

  function closeDialog() {
    setToRemove(null);
    removeAdmin.reset();
  }

  return (
    <>
      <div>
        <h1 className={pageHeader.title}>{t('admins.title')}</h1>
        <p className={pageHeader.intro}>{t('admins.intro')}</p>
      </div>
      <div className={styles.columns}>
        <div className={styles.mainColumn}>
          <div className={dataTable.card}>
            {admins.isError ? (
              <p role="alert" className={dataTable.loadError}>
                {t('admins.loadError')}
              </p>
            ) : (
              <table className={dataTable.table}>
                <thead>
                  <tr>
                    <th scope="col">{t('admins.column.email')}</th>
                    <th scope="col">{t('admins.column.name')}</th>
                    <th scope="col">{t('admins.column.addedOn')}</th>
                    <th scope="col">
                      <span className={hidden.visuallyHidden}>{t('admins.column.actions')}</span>
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {admins.data?.map((admin) => (
                    <tr key={admin.email}>
                      <td className={styles.email}>
                        <span className={styles.address}>{admin.email}</span>
                        {admin.primary && <span className={styles.primaryBadge}>{t('admins.primary')}</span>}
                        {isSelf(admin) && <span className={styles.selfBadge}>{t('admins.you')}</span>}
                      </td>
                      <td>
                        {admin.primary ? (
                          t('admins.primaryName')
                        ) : (
                          <AdminNameCell email={admin.email} name={admin.name} />
                        )}
                      </td>
                      <td>
                        {admin.addedAt === undefined
                          ? t('admins.addedWithInstance')
                          : ADDED_ON_FORMAT.format(new Date(admin.addedAt))}
                      </td>
                      <td>
                        {admin.primary ? (
                          <span className={styles.locked}>{t('admins.notRemovable')}</span>
                        ) : isSelf(admin) ? (
                          <span className={styles.locked}>{t('admins.signedIn')}</span>
                        ) : (
                          <button
                            type="button"
                            className={buttons.dangerOutline}
                            aria-label={t('admins.removeAccount', { email: admin.email })}
                            onClick={() => {
                              setToRemove(admin);
                            }}
                          >
                            {t('admins.remove')}
                          </button>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
          {/* Once the list tells whether the signed-in administrator is the primary one. */}
          {admins.data !== undefined && (
            <SiteOpeningCard canChange={admins.data.some((admin) => admin.primary && isSelf(admin))} />
          )}
          <CompanySettingsForm />
          <WorkingHoursForm />
          <ServiceDurationsForm />
          <PlanningSettingsForm />
          <RouteSettingsForm />
          <AbsencesCard />
        </div>
        <AddAdminForm />
      </div>
      <ConfirmDialog
        open={toRemove !== null}
        title={t('admins.removeDialog.title')}
        confirmLabel={t('admins.remove')}
        pending={removeAdmin.isPending}
        error={removeAdmin.isError ? t('admins.removeDialog.error') : null}
        onCancel={closeDialog}
        onConfirm={() => {
          if (toRemove !== null) {
            removeAdmin.mutate(toRemove.email, { onSuccess: closeDialog });
          }
        }}
      >
        {toRemove !== null && t('admins.removeDialog.text', { email: toRemove.email })}
      </ConfirmDialog>
    </>
  );
}
