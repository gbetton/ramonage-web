import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ConfirmDialog } from '../../ui/ConfirmDialog';
import buttons from '../../ui/Button.module.css';
import dataTable from '../../ui/DataTable.module.css';
import formCard from '../../ui/FormCard.module.css';
import { PencilIcon } from '../admin/PencilIcon';
import { absenceDateText, absenceTimesText } from './absenceForm';
import { AbsenceFormDialog } from './AbsenceFormDialog';
import styles from './AbsencesCard.module.css';
import { useDeleteAbsence, useUpcomingAbsences, type Absence } from './useAbsences';
import hidden from '../../ui/VisuallyHidden.module.css';

/** The form being shown: none, a new absence, or the absence to change. */
type Editing = { absence: Absence | undefined } | null;

/**
 * The absences to come, for the whole instance: the days or slots when nobody is available, grayed but still bookable
 * in the appointment form. Adding or changing one opens a dialog; deleting one asks for a confirmation.
 */
export function AbsencesCard() {
  const { t } = useTranslation();
  const absences = useUpcomingAbsences();
  const deleteAbsence = useDeleteAbsence();
  const [editing, setEditing] = useState<Editing>(null);
  const [toDelete, setToDelete] = useState<Absence | null>(null);

  function closeDelete() {
    setToDelete(null);
    deleteAbsence.reset();
  }

  return (
    <section className={formCard.card} aria-labelledby="absences-title">
      <div className={styles.heading}>
        <h2 id="absences-title" className={formCard.title}>
          {t('absences.title')}
        </h2>
        <button
          type="button"
          className={buttons.primary}
          onClick={() => {
            setEditing({ absence: undefined });
          }}
        >
          {t('absences.add')}
        </button>
      </div>
      <p className={formCard.help}>{t('absences.help')}</p>
      {absences.isError && (
        <p role="alert" className={formCard.error}>
          {t('absences.loadError')}
        </p>
      )}
      {absences.data?.length === 0 && <p className={styles.empty}>{t('absences.empty')}</p>}
      {absences.data !== undefined && absences.data.length > 0 && (
        <div className={`${dataTable.card} ${styles.list}`}>
          <table className={dataTable.table}>
            <thead>
              <tr>
                <th scope="col">{t('absences.column.date')}</th>
                <th scope="col">{t('absences.column.times')}</th>
                <th scope="col">{t('absences.column.text')}</th>
                <th scope="col">
                  <span className={hidden.visuallyHidden}>{t('absences.column.actions')}</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {absences.data.map((absence) => {
                const date = absenceDateText(absence.date);
                return (
                  <tr key={absence.id}>
                    <td className={styles.date}>{date}</td>
                    <td className={styles.times}>{absenceTimesText(t, absence)}</td>
                    <td>{absence.text}</td>
                    <td className={styles.actions}>
                      <button
                        type="button"
                        className={styles.icon}
                        aria-label={t('absences.edit', { date })}
                        onClick={() => {
                          setEditing({ absence });
                        }}
                      >
                        <PencilIcon />
                      </button>
                      <button
                        type="button"
                        className={`${styles.icon} ${styles.delete}`}
                        aria-label={t('absences.delete', { date })}
                        onClick={() => {
                          setToDelete(absence);
                        }}
                      >
                        <span aria-hidden="true">{t('dialog.closeSymbol')}</span>
                      </button>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
      {editing !== null && (
        <AbsenceFormDialog
          absence={editing.absence}
          onClose={() => {
            setEditing(null);
          }}
        />
      )}
      <ConfirmDialog
        open={toDelete !== null}
        title={t('absences.deleteDialog.title')}
        confirmLabel={t('absences.deleteDialog.confirm')}
        pending={deleteAbsence.isPending}
        error={deleteAbsence.isError ? t('absences.deleteDialog.error') : null}
        onCancel={closeDelete}
        onConfirm={() => {
          if (toDelete !== null) {
            deleteAbsence.mutate(toDelete.id, { onSuccess: closeDelete });
          }
        }}
      >
        {toDelete !== null &&
          t('absences.deleteDialog.text', {
            date: absenceDateText(toDelete.date),
            times: absenceTimesText(t, toDelete),
          })}
      </ConfirmDialog>
    </section>
  );
}
