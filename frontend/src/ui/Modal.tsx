import { useEffect, useId, useRef, type ReactNode } from 'react';
import styles from './Modal.module.css';

interface ModalProps {
  /** Shows the dialog as a modal while true. */
  open: boolean;
  title: string;
  /** What it says, in a sentence. */
  text: ReactNode;
  /** Shown under the sentence, such as a notice or an error. */
  children?: ReactNode;
  /** The buttons, the main one last. */
  actions: ReactNode;
  /** Called on Escape. */
  onClose: () => void;
}

/** The frame of the small dialogs, in the style of the app: a title, a sentence and buttons. */
export function Modal({ open, title, text, children, actions, onClose }: ModalProps) {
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
        onClose();
      }}
    >
      <h2 id={titleId} className={styles.title}>
        {title}
      </h2>
      <p className={styles.text}>{text}</p>
      {children}
      <div className={styles.actions}>{actions}</div>
    </dialog>
  );
}
