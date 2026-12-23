import { useState } from 'react';
import { Form } from 'react-bootstrap';
import RangeSelect from '../components/RangeSelect.jsx';
import UnitCard from '../components/UnitCard.jsx';
import { HumidityChart, TemperatureChart } from '../components/UnitCharts.jsx';
import { DataState, PageHeader, Panel } from '../components/ui.jsx';
import { formatTime } from '../services/format.js';
import { usePolling } from '../services/usePolling.js';

export default function LiveMonitoring() {
  const state = usePolling('/storage-units', 5);
  const [level, setLevel] = useState('');
  const [selectedId, setSelectedId] = useState(null);
  const [hours, setHours] = useState(24);
  const units = state.data || [];
  const shown = units.filter((u) => !level || u.level === level);
  const selected = units.find((u) => u.unit.id === selectedId) || units[0];

  return (
    <>
      <PageHeader title="Live monitoring" text={state.updatedAt && `Refreshes every 5 seconds. Last update ${formatTime(state.updatedAt)}.`}>
        <Form.Select aria-label="Status" value={level} onChange={(e) => setLevel(e.target.value)}>
          <option value="">All units</option>
          <option value="NORMAL">Normal</option>
          <option value="WARNING">Warning</option>
          <option value="CRITICAL">Critical</option>
          <option value="NO_DATA">No data</option>
        </Form.Select>
        <RangeSelect hours={hours} onChange={setHours} />
      </PageHeader>
      <DataState state={state} empty="No storage units are assigned to you yet. Ask an Admin.">
        {shown.length === 0 && units.length > 0 && <div className="state">No unit has this status now.</div>}
        <div className="unit-grid">
          {shown.map((u) => (
            <UnitCard key={u.unit.id} status={u} selected={u === selected} onSelect={() => setSelectedId(u.unit.id)} />
          ))}
        </div>
        {selected && (
          <>
            <Panel title={`Temperature: ${selected.unit.name}`}><TemperatureChart status={selected} hours={hours} showCooling /></Panel>
            <Panel title={`Humidity: ${selected.unit.name}`}><HumidityChart status={selected} hours={hours} /></Panel>
          </>
        )}
      </DataState>
    </>
  );
}
