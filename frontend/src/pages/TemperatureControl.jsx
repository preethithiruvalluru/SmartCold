import { useState } from 'react';
import { Alert, Button, Form, Table } from 'react-bootstrap';
import Icon from '../components/Icon.jsx';
import RangeSelect from '../components/RangeSelect.jsx';
import { TemperatureChart } from '../components/UnitCharts.jsx';
import UnitForm from '../components/UnitForm.jsx';
import { ConfirmDialog, DataState, PageHeader, Panel, SourceTag, StatCard, StatusBadge } from '../components/ui.jsx';
import { api } from '../services/api.js';
import { useAuth } from '../services/auth.jsx';
import { celsius, coolingReason, duration, formatDateTime, label, range, timeAgo } from '../services/format.js';
import { usePolling } from '../services/usePolling.js';

/** Newest first, and each OFF row says how long the cooling ran. */
function withRunTime(logs) {
  let onSince = null;
  return logs.map((log) => {
    let ran = null;
    if (log.action === 'ON') onSince = log.occurredAt;
    else if (onSince) {
      ran = (new Date(log.occurredAt) - new Date(onSince)) / 1000;
      onSince = null;
    }
    return { ...log, ran };
  }).reverse();
}

/** Manual ON and OFF. The device checks its safety rules and may refuse. */
function ManualCooling({ status, ready, onDone }) {
  const [busy, setBusy] = useState(false);
  const [answer, setAnswer] = useState(null);

  async function send(action) {
    setBusy(true);
    setAnswer(null);
    try {
      const result = await api.post(`/storage-units/${status.unit.id}/cooling-command`, { action });
      setAnswer({ variant: result.accepted ? 'success' : 'warning', text: result.message });
      onDone();
    } catch (e) {
      setAnswer({ variant: 'danger', text: e.message });
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="mt-3">
      <div className="d-flex flex-wrap gap-2">
        <Button disabled={!ready || busy || status.coolingOn === true} onClick={() => send('ON')}>Switch cooling ON</Button>
        <Button variant="outline-primary" disabled={!ready || busy || status.coolingOn === false} onClick={() => send('OFF')}>Switch cooling OFF</Button>
      </div>
      {busy && <p className="small text-secondary mt-2 mb-0" role="status">Waiting for the device...</p>}
      {!ready && <p className="small text-secondary mt-2 mb-0">The buttons work when the device is online and in manual mode.</p>}
      {ready && answer && <Alert className="mt-2 mb-0 py-2" variant={answer.variant}>{answer.text}</Alert>}
    </div>
  );
}

export default function TemperatureControl() {
  const { user, isAdmin } = useAuth();
  const state = usePolling('/storage-units', 5);
  const [unitId, setUnitId] = useState('');
  const [hours, setHours] = useState(24);
  const [dialog, setDialog] = useState(null);
  const units = state.data || [];
  const status = units.find((u) => u.unit.id === Number(unitId)) || units[0];
  const unit = status?.unit;
  const logs = usePolling(unit ? `/storage-units/${unit.id}/cooling-logs?from=last-${hours}h&limit=500` : null, 15);

  const canChangeMode = isAdmin || user.role === 'WAREHOUSE_MANAGER';
  const manual = unit?.controlMode === 'MANUAL';
  const online = status?.connectivity === 'ONLINE';
  const safeMode = online && status.sensorOk === false;
  const waiting = unit && status.deviceUid && status.appliedConfigVersion !== unit.configVersion;

  async function save(values) {
    if (dialog === 'add') {
      const created = await api.post('/storage-units', values);
      setUnitId(created.id);
    } else {
      await api.put(`/storage-units/${unit.id}`, values);
    }
    state.reload();
  }

  return (
    <>
      <PageHeader title="Temperature control">
        {units.length > 0 && (
          <Form.Select aria-label="Storage unit" value={unit?.id || ''} onChange={(e) => setUnitId(e.target.value)}>
            {units.map((u) => <option key={u.unit.id} value={u.unit.id}>{u.unit.name}</option>)}
          </Form.Select>
        )}
        <RangeSelect hours={hours} onChange={setHours} />
        {isAdmin && <Button variant="light" onClick={() => setDialog('add')}><Icon name="plus" size={16} />Add unit</Button>}
      </PageHeader>

      <DataState state={state} empty="No storage units are assigned to you yet. Ask an Admin.">
        {unit && (
          <>
            <div className="stat-grid">
              <StatCard icon="snow" name="Cooling" value={status.coolingOn === null ? 'Unknown' : status.coolingOn ? 'ON' : 'OFF'}
                note={`Reported ${timeAgo(status.lastReadingAt)}`} />
              <StatCard icon="thermometer" name="Temperature now" value={status.sensorOk === false ? 'No value' : celsius(status.temperatureC)}
                tone={{ NORMAL: 'normal', WARNING: 'warning', CRITICAL: 'critical' }[status.level] || 'muted'}
                note={`Allowed ${range(unit.minTempC, unit.maxTempC)}`} />
              <StatCard icon="check" name="Target temperature" value={celsius(unit.targetTempC)} />
              <StatCard icon="device" name="Control mode" value={safeMode ? 'Safe mode' : label(unit.controlMode)}
                tone={safeMode ? 'critical' : manual ? 'warning' : 'info'}
                note={safeMode ? 'Sensor failed: cooling runs in a fixed cycle' : manual ? 'A person switches the cooling' : 'The device switches cooling itself'} />
            </div>

            <div className="two-columns">
              <Panel title="Temperature recovery" note="The blue background shows when the cooling was ON.">
                <TemperatureChart status={status} hours={hours} showCooling />
              </Panel>
              <Panel title="Cooling settings" actions={isAdmin && <Button size="sm" variant="outline-primary" onClick={() => setDialog('edit')}>Change settings</Button>}>
                <dl className="facts">
                  <dt>Cooling switches ON at</dt><dd>{celsius(unit.coolOnTempC)} or warmer</dd>
                  <dt>Cooling switches OFF at</dt><dd>{celsius(unit.coolOffTempC)} or colder</dd>
                  <dt>Shortest ON time</dt><dd>{duration(unit.minOnSeconds)}</dd>
                  <dt>Shortest OFF time</dt><dd>{duration(unit.minOffSeconds)}</dd>
                  <dt>Cooling failure alert after</dt><dd>{duration(unit.recoveryTimeoutSeconds)}</dd>
                  <dt>Device</dt>
                  <dd>{status.deviceUid ? <StatusBadge value={status.connectivity} text={`${status.deviceUid} ${status.connectivity.toLowerCase()}`} /> : 'None'}</dd>
                </dl>
                {canChangeMode && (
                  <Button className="mt-3" variant="outline-primary" onClick={() => setDialog('mode')}>
                    Change to {manual ? 'automatic' : 'manual'} mode
                  </Button>
                )}
                {canChangeMode && manual && (
                  <ManualCooling key={unit.id} status={status} ready={online && !waiting && !safeMode} onDone={state.reload} />
                )}
                <p className="small text-secondary mt-3 mb-0">
                  {!status.deviceUid ? 'This unit has no device yet. An Admin can add one on the Devices page.'
                    : !waiting ? 'The device has confirmed these settings. It keeps them without internet.'
                      : online ? 'The new settings are saved. Waiting for the device to confirm them.'
                        : 'The settings are saved. The device is offline and receives them when it is connected again.'}
                </p>
              </Panel>
            </div>

            <Panel title="Cooling history">
              <DataState state={logs} empty="Cooling was not switched in this period.">
                <Table responsive>
                  <thead><tr><th>Time</th><th>Cooling</th><th>Temperature</th><th>Ran for</th><th>Mode</th><th>Reason</th></tr></thead>
                  <tbody>
                    {withRunTime(logs.data || []).map((log) => (
                      <tr key={`${log.occurredAt}-${log.action}`}>
                        <td className="nowrap">{formatDateTime(log.occurredAt)}</td>
                        <td><strong>{log.action}</strong></td>
                        <td>{celsius(log.temperatureC)}</td>
                        <td className="nowrap">{log.ran === null ? '' : duration(log.ran)}</td>
                        <td>{label(log.controlMode)}</td>
                        <td style={{ minWidth: '13rem' }}>{coolingReason(log.reason)} <SourceTag source={log.source} /></td>
                      </tr>
                    ))}
                  </tbody>
                </Table>
              </DataState>
            </Panel>
          </>
        )}
      </DataState>

      <UnitForm show={dialog === 'edit' || dialog === 'add'} unit={dialog === 'edit' ? unit : null} onSave={save} onClose={() => setDialog(null)} />
      <ConfirmDialog show={dialog === 'mode'} title={`Change to ${manual ? 'automatic' : 'manual'} mode?`}
        text={manual
          ? `The device will switch the cooling of ${unit?.name} itself again.`
          : `The device will stop switching the cooling of ${unit?.name} by itself, so somebody must watch the temperature. It returns to automatic mode 15 minutes after the last ON or OFF.`}
        action="Change mode" onClose={() => setDialog(null)}
        onConfirm={async () => {
          await api.put(`/storage-units/${unit.id}/control-mode`, { mode: manual ? 'AUTO' : 'MANUAL' });
          state.reload();
        }} />
    </>
  );
}
