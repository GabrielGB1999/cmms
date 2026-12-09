import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import ConfirmDialog from '../content/own/components/ConfirmDialog';

// Asks before closing a form modal with unsaved edits. Wire onDirtyChange to
// <Form>, requestClose to the Dialog's onClose and render discardDialog.
// A successful submit closes the modal directly, so it never asks.
export default function useDiscardGuard(close: () => void) {
  const { t } = useTranslation();
  const [dirty, setDirty] = useState<boolean>(false);
  const [asking, setAsking] = useState<boolean>(false);
  return {
    onDirtyChange: setDirty,
    requestClose: () => (dirty ? setAsking(true) : close()),
    discardDialog: (
      <ConfirmDialog
        open={asking}
        onCancel={() => setAsking(false)}
        onConfirm={() => {
          setAsking(false);
          setDirty(false);
          close();
        }}
        confirmText={t('discard_changes')}
        question={t('discard_changes_question')}
      />
    )
  };
}
