import { useState } from 'react';

/**
 * Closing a form: at once without changes, after a confirmation with some. Returns the close action of the form, and
 * the props of its {@link DiscardChangesDialog}.
 */
export function useDiscardConfirmation(changed: boolean, onClose: () => void) {
  const [confirming, setConfirming] = useState(false);
  return {
    close: () => {
      if (changed) {
        setConfirming(true);
      } else {
        onClose();
      }
    },
    confirmation: {
      open: confirming,
      onConfirm: onClose,
      onCancel: () => {
        setConfirming(false);
      },
    },
  };
}
