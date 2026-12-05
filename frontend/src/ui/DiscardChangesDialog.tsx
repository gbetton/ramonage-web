import { useTranslation } from 'react-i18next';
import { ConfirmDialog } from './ConfirmDialog';

interface DiscardChangesDialogProps {
  open: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

/** Asks before closing a form whose changes would be lost; see useDiscardConfirmation. */
export function DiscardChangesDialog({ open, onConfirm, onCancel }: DiscardChangesDialogProps) {
  const { t } = useTranslation();
  return (
    <ConfirmDialog
      open={open}
      title={t('dialog.discard.title')}
      confirmLabel={t('dialog.discard.confirm')}
      cancelLabel={t('dialog.discard.cancel')}
      onConfirm={onConfirm}
      onCancel={onCancel}
    >
      {t('dialog.discard.text')}
    </ConfirmDialog>
  );
}
