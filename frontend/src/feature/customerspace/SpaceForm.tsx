import { useEffect, useRef, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import buttons from '../../ui/Button.module.css';
import formCard from '../../ui/FormCard.module.css';
import fieldStyles from '../../ui/FormFields.module.css';
import styles from './SpaceCard.module.css';

interface SpaceFormProps {
  /** Whether what was sent is being saved, and whether that failed. */
  saving: { isPending: boolean; isError: boolean };
  /** Why saving failed, when it is known. */
  failure?: string | undefined;
  onSubmit: () => void;
  onCancel: () => void;
  children: ReactNode;
}

/** The form of a card: its fields, then "Annuler" and "Enregistrer". What is typed stays when saving fails. */
export function SpaceForm({ saving, failure, onSubmit, onCancel, children }: SpaceFormProps) {
  const { t } = useTranslation();
  const form = useRef<HTMLFormElement>(null);

  // The button that opened the form is gone: the focus goes on to the first field.
  useEffect(() => {
    form.current?.querySelector<HTMLElement>('input, button')?.focus();
  }, []);

  return (
    <form
      ref={form}
      className={fieldStyles.form}
      noValidate
      onSubmit={(event) => {
        event.preventDefault();
        onSubmit();
      }}
    >
      {children}
      {saving.isError && (
        <p role="alert" className={formCard.error}>
          {failure ?? t('customers.form.saveError')}
        </p>
      )}
      <div className={styles.buttons}>
        <button type="button" className={buttons.secondary} onClick={onCancel}>
          {t('dialog.cancel')}
        </button>
        <button type="submit" className={buttons.primary} disabled={saving.isPending}>
          {t('customers.form.save')}
        </button>
      </div>
    </form>
  );
}
