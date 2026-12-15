import { useRef, useState } from 'react';
import {
  IconButton,
  InputAdornment,
  Popover,
  TextField,
  useTheme
} from '@mui/material';
import ClearTwoToneIcon from '@mui/icons-material/ClearTwoTone';
import { DateRange } from 'react-date-range';
import 'react-date-range/dist/styles.css';
import 'react-date-range/dist/theme/default.css';
import { endOfDay, format, startOfDay } from 'date-fns';
import { useTranslation } from 'react-i18next';
import useDateLocale from '../../../../hooks/useDateLocale';
import useMobile from '../../../../hooks/useMobile';

type DateValue = Date | string | number | null | undefined;

interface OwnProps {
  // Dates, or ISO strings as they come back from saved filters and workflows
  value?: [DateValue, DateValue];
  onChange: (range: [Date, Date] | [null, null]) => void;
  fullWidth?: boolean;
  label?: string;
  placeholder?: string;
  required?: boolean;
  error?: boolean;
  helperText?: string;
  // Show a button that empties the range
  clearable?: boolean;
}

const toDate = (value: DateValue): Date | null => {
  const date = value ? new Date(value) : null;
  return date && !isNaN(date.getTime()) ? date : null;
};

// A read-only field showing the range; the calendar opens in a popover on
// click, Enter, Space or Alt+Down, and closes once both ends are picked.
export default function DateRangePicker({
  value,
  onChange,
  fullWidth,
  label,
  placeholder,
  required,
  error,
  helperText,
  clearable = true
}: OwnProps) {
  const { t }: { t: any } = useTranslation();
  const theme = useTheme();
  const locale = useDateLocale();
  const isMobile = useMobile();
  const anchorRef = useRef<HTMLDivElement>(null);
  const [open, setOpen] = useState(false);
  const clicks = useRef(0);
  const start = toDate(value?.[0]);
  const end = toDate(value?.[1]);

  const openPicker = () => {
    clicks.current = 0;
    setOpen(true);
  };

  return (
    <>
      <TextField
        ref={anchorRef}
        value={
          start && end
            ? `${format(start, 'PP', { locale })} ${t('to')} ${format(
                end,
                'PP',
                { locale }
              )}`
            : ''
        }
        onClick={openPicker}
        onKeyDown={(event) => {
          if (
            !(event.target instanceof HTMLInputElement) // e.g. the clear button
          )
            return;
          if (
            event.key === 'Enter' ||
            event.key === ' ' ||
            (event.altKey && event.key === 'ArrowDown')
          ) {
            event.preventDefault();
            openPicker();
          }
        }}
        InputProps={{
          readOnly: true,
          endAdornment: clearable && start && end && (
            <InputAdornment position="end">
              <IconButton
                size="small"
                aria-label={t('clear')}
                onClick={(event) => {
                  event.stopPropagation();
                  onChange([null, null]);
                }}
              >
                <ClearTwoToneIcon fontSize="small" />
              </IconButton>
            </InputAdornment>
          )
        }}
        fullWidth={fullWidth}
        label={label}
        placeholder={placeholder ?? t('select_date_range')}
        required={required}
        error={error}
        helperText={helperText}
      />
      <Popover
        open={open}
        anchorEl={anchorRef.current}
        onClose={() => setOpen(false)}
        anchorOrigin={{ vertical: 'bottom', horizontal: 'left' }}
        transformOrigin={{ vertical: 'top', horizontal: 'left' }}
      >
        <DateRange
          ranges={[
            {
              startDate: start ?? new Date(),
              endDate: end ?? new Date(),
              key: 'selection'
            }
          ]}
          onChange={({ selection }) => {
            // the end day counts in full: a range ending today includes today
            onChange([
              startOfDay(selection.startDate),
              endOfDay(selection.endDate)
            ]);
            // the first pick sets the start, the second the end
            clicks.current += 1;
            if (clicks.current >= 2) setOpen(false);
          }}
          months={isMobile ? 1 : 2}
          direction="horizontal"
          locale={locale}
          rangeColors={[theme.palette.primary.main]}
        />
      </Popover>
    </>
  );
}
