import { Dialog, DialogContent, DialogTitle, Typography } from '@mui/material';
import { useContext } from 'react';
import { useTranslation } from 'react-i18next';
import * as Yup from 'yup';
import Form from './index';
import { CustomSnackBarContext } from '../../../../contexts/CustomSnackBarContext';
import { getErrorMessage } from '../../../../utils/api';

// Small "name only" form opened from a select's "Create ..." option.
export default function InlineCreateDialog({
  open,
  title,
  name,
  onClose,
  onCreate
}: {
  open: boolean;
  title: string;
  name: string;
  onClose: () => void;
  onCreate: (name: string) => Promise<void>;
}) {
  const { t } = useTranslation();
  const { showSnackBar } = useContext(CustomSnackBarContext);
  return (
    <Dialog fullWidth maxWidth="xs" open={open} onClose={onClose}>
      <DialogTitle sx={{ p: 3 }}>
        <Typography variant="h4">{title}</Typography>
      </DialogTitle>
      <DialogContent dividers sx={{ p: 3 }}>
        <Form
          fields={[
            { name: 'name', type: 'text', label: t('name'), required: true }
          ]}
          validation={Yup.object().shape({
            name: Yup.string().trim().required(t('required_name'))
          })}
          values={{ name }}
          submitText={t('create')}
          onSubmit={(values) =>
            onCreate(values.name.trim())
              .then(onClose)
              .catch((err) => showSnackBar(getErrorMessage(err), 'error'))
          }
        />
      </DialogContent>
    </Dialog>
  );
}
