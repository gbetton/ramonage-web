import { useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { MAX_NAME_LENGTH } from './adminEmail';
import styles from './AdminsPage.module.css';
import { PencilIcon } from '../../ui/PencilIcon';
import { useRenameAdmin } from './useAdmins';

interface AdminNameCellProps {
  email: string;
  name: string | undefined;
}

/**
 * The name of an administrator added in the app, with a pencil that turns it into a field: Enter or leaving the
 * field saves it, Escape cancels.
 */
export function AdminNameCell({ email, name }: AdminNameCellProps) {
  const { t } = useTranslation();
  const renameAdmin = useRenameAdmin();
  const [draft, setDraft] = useState<string | null>(null);
  // Enter and Escape end the editing before the field loses focus: the blur that follows must do nothing.
  const finished = useRef(false);

  function startEditing() {
    finished.current = false;
    renameAdmin.reset();
    setDraft(name ?? '');
  }

  function save() {
    if (finished.current || draft === null) {
      return;
    }
    finished.current = true;
    const newName = draft.trim();
    if (newName === (name ?? '')) {
      setDraft(null);
      return;
    }
    renameAdmin.mutate(
      { email, name: newName },
      {
        onSuccess: () => {
          setDraft(null);
        },
        onError: () => {
          // Keeps the field open with the text typed, to try again.
          finished.current = false;
        },
      },
    );
  }

  function cancel() {
    finished.current = true;
    renameAdmin.reset();
    setDraft(null);
  }

  if (draft === null) {
    return (
      <span className={styles.name}>
        {name}
        <button
          type="button"
          className={styles.edit}
          aria-label={t('admins.rename.edit', { email })}
          onClick={startEditing}
        >
          <PencilIcon />
        </button>
      </span>
    );
  }
  return (
    <>
      <input
        type="text"
        className={styles.nameInput}
        value={draft}
        maxLength={MAX_NAME_LENGTH}
        placeholder={t('admins.add.namePlaceholder')}
        aria-label={t('admins.rename.field', { email })}
        aria-invalid={renameAdmin.isError}
        disabled={renameAdmin.isPending}
        // The field appears on a click on the pencil, to be typed in at once.
        autoFocus
        onChange={(event) => {
          setDraft(event.target.value);
        }}
        onKeyDown={(event) => {
          if (event.key === 'Enter') {
            save();
          } else if (event.key === 'Escape') {
            cancel();
          }
        }}
        onBlur={save}
      />
      {renameAdmin.isError && (
        <p role="alert" className={styles.nameError}>
          {t('admins.rename.error')}
        </p>
      )}
    </>
  );
}
