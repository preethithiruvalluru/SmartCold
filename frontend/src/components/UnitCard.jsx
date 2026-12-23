import { Button, Card } from 'react-bootstrap';
import { SourceTag, StatusBadge } from './ui.jsx';
import { celsius, percent, range, timeAgo } from '../services/format.js';

/** Current state of one storage unit. The colour describes the last reading, so its age is shown too. */
export default function UnitCard({ status, selected, onSelect }) {
  const { unit, level } = status;
  return (
    <Card as="article" className={`unit-card level-${level}`}>
      <div className="unit-top">
        <div><strong>{unit.name}</strong><small>{unit.code}</small></div>
        <StatusBadge value={level} />
      </div>
      <div className="unit-reading">
        <div><b>{status.sensorOk === false ? 'No value' : celsius(status.temperatureC)}</b><small>Allowed {range(unit.minTempC, unit.maxTempC)}</small></div>
        <div className="second"><b>{percent(status.humidityPct)}</b><small>Humidity</small></div>
      </div>
      {status.reasons.length > 0 && level !== 'NORMAL' && (
        <ul className={`reasons tone-${level === 'CRITICAL' ? 'critical' : level === 'WARNING' ? 'warning' : 'muted'}`}>
          {status.reasons.map((r) => <li key={r}>{r}</li>)}
        </ul>
      )}
      <dl className="facts">
        <dt>Shipment</dt><dd>{status.activeShipmentCode || 'None'}</dd>
        <dt>Cooling</dt><dd>{status.coolingOn === null ? '–' : status.coolingOn ? 'ON' : 'OFF'}</dd>
        <dt>Door</dt><dd>{status.doorOpen === null ? '–' : status.doorOpen ? 'Open' : 'Closed'}</dd>
        <dt>Last reading</dt><dd>{timeAgo(status.lastReadingAt)}</dd>
      </dl>
      <div className="d-flex flex-wrap align-items-center gap-2 mt-auto">
        <StatusBadge value={status.connectivity} text={status.connectivity === 'ONLINE' ? 'Device online' : 'Device offline'} />
        <SourceTag source={status.readingSource} />
        {onSelect && (
          <Button size="sm" className="ms-auto" variant={selected ? 'primary' : 'outline-primary'} aria-pressed={selected} onClick={onSelect}>
            {selected ? 'Shown below' : 'Show graphs'}
          </Button>
        )}
      </div>
    </Card>
  );
}
