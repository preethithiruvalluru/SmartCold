import HistoryChart from './HistoryChart.jsx';
import { formatDateTime } from '../services/format.js';
import { usePolling } from '../services/usePolling.js';

// "last-24h" is replaced by the real time in usePolling. points=400 keeps long periods fast.
const history = (unitId, kind, hours) =>
  (unitId ? `/storage-units/${unitId}/${kind}?from=last-${hours}h&points=400&limit=2000` : null);

const nothing = (status) => (status?.lastReadingAt
  ? `No readings in this period. The last reading was on ${formatDateTime(status.lastReadingAt)}. Choose a longer period.`
  : 'This unit has not sent any readings yet.');

export function TemperatureChart({ status, hours, showCooling }) {
  const state = usePolling(history(status?.unit.id, 'temperature', hours), 15);
  const unit = status?.unit;
  return (
    <HistoryChart state={state} valueKey="temperatureC" name="Temperature" unit="°C" color="var(--chart-temperature)"
      showCooling={showCooling} empty={nothing(status)}
      limits={[{ value: unit?.maxTempC, label: 'Highest' }, { value: unit?.minTempC, label: 'Lowest', below: true }]} />
  );
}

export function HumidityChart({ status, hours }) {
  const state = usePolling(history(status?.unit.id, 'humidity', hours), 15);
  const unit = status?.unit;
  return (
    <HistoryChart state={state} valueKey="humidityPct" name="Humidity" unit="%" color="var(--chart-humidity)" empty={nothing(status)}
      limits={[{ value: unit?.maxHumidityPct, label: 'Highest' }, { value: unit?.minHumidityPct, label: 'Lowest', below: true }]} />
  );
}
