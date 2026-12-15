import { Card, CardContent } from '@mui/material';
import DateRangePicker from '../components/form/DateRangePicker';

interface OwnProps {
  start: Date;
  end: Date;
  setStart: (date: Date) => void;
  setEnd: (date: Date) => void;
}

export default function({ start, end, setEnd, setStart }: OwnProps) {
  return (
    <Card>
      <CardContent sx={{ display: 'flex', justifyContent: 'center', alignItems: 'center' }}>
        <DateRangePicker
          value={[start, end]}
          clearable={false}
          onChange={([newStart, newEnd]) => {
            if (!newStart || !newEnd) return;
            setStart(newStart);
            setEnd(newEnd);
          }}
          fullWidth
        />
      </CardContent>
    </Card>
  );
}