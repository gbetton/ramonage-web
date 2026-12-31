import { useEffect, useId, useRef, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import buttons from './Button.module.css';
import styles from './ConfirmDialog.module.css';

interface ConfirmDialogProps {
  /** Shows the dialog as a modal while true. */
  open: boolean;
  title: string;
  /** What the action does, in a sentence. */
  children: ReactNode;
  /** Shown under the sentence, such as a notice about who will be told. */
  notice?: ReactNode;
  /** Label of the button that confirms, such as "Retirer". */
  confirmLabel: string;
  /** Whether something is lost by confirming: the button is then red, as by default. */
  destructive?: boolean;
  /** Label of the button that gives up; "Annuler" by default. */
  cancelLabel?: string;
  /** Disables the buttons while the action runs. */
  pending?: boolean;
  /** Why the action failed, shown in the dialog. */
  error?: string | null;
  onConfirm: () => void;
  /** Called on "Annuler" and on Escape. */
  onCancel: () => void;
}

/** Asks for confirmation before an action with consequences, in a modal dialog in the style of the app. */
export function ConfirmDialog({
  open,
  title,
  children,
  notice,
  confirmLabel,
  destructive = true,
  cancelLabel,
  pending = false,
  error = null,
  onConfirm,
  onCancel,
}: ConfirmDialogProps) {
  const { t } = useTranslation();
  const dialog = useRef<HTMLDialogElement>(null);
  const titleId = useId();

  useEffect(() => {
    const element = dialog.current;
    if (element === null) {
      return;
    }
    if (open && !element.open) {
      element.showModal();
    } else if (!open && element.open) {
      element.close();
    }
  }, [open]);

  return (
    <dialog
      ref={dialog}
      className={styles.dialog}
      aria-labelledby={titleId}
      onCancel={(event) => {
        // Escape closes the dialog through the parent, which owns the open state.
        event.preventDefault();
        onCancel();
      }}
    >
      <h2 id={titleId} className={styles.title}>
        {title}
      </h2>
      <p className={styles.text}>{children}</p>
      {notice}
      {error !== null && (
        <p role="alert" className={styles.error}>
          {error}
        </p>
      )}
      <div className={styles.actions}>
        <button type="button" className={buttons.secondary} disabled={pending} onClick={onCancel}>
          {cancelLabel ?? t('dialog.cancel')}
        </button>
        <button
          type="button"
          className={destructive ? buttons.danger : buttons.primary}
          disabled={pending}
          onClick={onConfirm}
        >
          {confirmLabel}
        </button>
      </div>
    </dialog>
  );
}
