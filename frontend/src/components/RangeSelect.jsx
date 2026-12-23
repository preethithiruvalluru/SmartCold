import { Form } from 'react-bootstrap';

const RANGES = [
  [1, 'Last hour'], [6, 'Last 6 hours'], [24, 'Last 24 hours'], [24 * 7, 'Last 7 days'], [24 * 30, 'Last 30 days'],
];

export default function RangeSelect({ hours, onChange }) {
  return (
    <Form.Select aria-label="Time period" value={hours} onChange={(e) => onChange(Number(e.target.value))}>
      {RANGES.map(([value, text]) => <option key={value} value={value}>{text}</option>)}
    </Form.Select>
  );
}
