import {
  Button,
  CircularProgress,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Typography
} from '@mui/material';
import { useTranslation } from 'react-i18next';
import { useContext, useState } from 'react';
import { useDispatch } from '../../../../store';
import {
  defaultReportConfig,
  getPDFReport,
  ReportConfig
} from '../../../../slices/workOrder';
import ReportConfigFields from './ReportConfigFields';
import { CustomSnackBarContext } from '../../../../contexts/CustomSnackBarContext';
import { getErrorMessage } from '../../../../utils/api';

interface ReportConfigModalProps {
  open: boolean;
  onClose: () => void;
  workOrderId: number;
}

export default function ReportConfigModal({
  open,
  onClose,
  workOrderId
}: ReportConfigModalProps) {
  const { t }: { t: any } = useTranslation();
  const dispatch = useDispatch();
  const { showSnackBar } = useContext(CustomSnackBarContext);
  const [config, setConfig] = useState<ReportConfig>(defaultReportConfig);
  const [generating, setGenerating] = useState<boolean>(false);

  const handleToggle = (key: keyof ReportConfig) =>
    setConfig((prev) => ({ ...prev, [key]: !prev[key] }));

  const handleGenerate = () => {
    setGenerating(true);
    dispatch(getPDFReport(workOrderId, config))
      .then(onClose)
      .catch((err) => showSnackBar(getErrorMessage(err), 'error'))
      .finally(() => setGenerating(false));
  };

  return (
    <Dialog fullWidth maxWidth="sm" open={open} onClose={onClose}>
      <DialogTitle sx={{ p: 3 }}>
        <Typography variant="h4" gutterBottom>
          {t('pdf_report')}
        </Typography>
        <Typography variant="subtitle2">
          {t('customize_report_description')}
        </Typography>
      </DialogTitle>
      <DialogContent dividers sx={{ p: 3 }}>
        <ReportConfigFields config={config} onToggle={handleToggle} />
      </DialogContent>
      <DialogActions>
        <Button variant="outlined" onClick={onClose}>
          {t('cancel')}
        </Button>
        <Button
          variant="contained"
          onClick={handleGenerate}
          disabled={generating}
          startIcon={generating ? <CircularProgress size="1rem" /> : null}
        >
          {t('to_export')}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
