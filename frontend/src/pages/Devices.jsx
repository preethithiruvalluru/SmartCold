import { useState } from 'react';
import { Alert, Button, Form, Modal, Table } from 'react-bootstrap';
import FormDialog from '../components/FormDialog.jsx';
import Icon from '../components/Icon.jsx';
import { DataState, PageHeader, Panel, SourceTag, StatusBadge } from '../components/ui.jsx';
import { api } from '../services/api.js';
import { useAuth } from '../services/auth.jsx';
import { label, timeAgo } from '../services/format.js';
import { usePolling } from '../services/usePolling.js';

const SENSORS = ['TEMPERATURE', 'HUMIDITY', 'DOOR', 'GPS'];
const unitOptions = (units) => units.map((u) => ({ value: u.unit.id, label: `${u.unit.name} (${u.unit.code})` }));

const MQTT_PROBLEMS = {
  OFF: 'Devices cannot connect yet, because MQTT is not set up. Run iot\\setup_iot.cmd, then start the backend again.',
  DISCONNECTED: 'Devices cannot send anything, because the MQTT broker is not running. Start iot\\run_broker.cmd.',
};

const newDeviceFields = (units) => [
  { name: 'deviceUid', label: 'Device ID', required: true, maxLength: 40, help: 'For example ESP32-002' },
  { name: 'storageUnitId', label: 'Storage unit', required: true, numeric: true, options: unitOptions(units), help: 'Each unit has one device' },
  { name: 'sourceType', label: 'Kind of device', required: true,
    options: [{ value: 'HARDWARE', label: 'Real hardware (ESP32)' }, { value: 'SIMULATED', label: 'Simulated' }] },
  { name: 'firmwareVersion', label: 'Firmware version', maxLength: 20 },
  ...SENSORS.map((s) => ({ name: s, label: `${s === 'GPS' ? 'GPS' : label(s)} sensor`, type: 'checkbox' })),
];

const editDeviceFields = (units) => [
  { name: 'storageUnitId', label: 'Storage unit', required: true, numeric: true, options: unitOptions(units) },
  { name: 'firmwareVersion', label: 'Firmware version', maxLength: 20 },
  { name: 'active', label: 'In use', type: 'checkbox', wide: true },
];

const readingFields = (device) => [
  { name: 'temperatureC', label: 'Temperature', unit: '°C', type: 'number', help: 'Leave empty for a failed sensor' },
  { name: 'humidityPct', label: 'Humidity', unit: '%', type: 'number', min: 0, max: 100 },
  { name: 'coolingOn', label: 'Cooling is ON', type: 'checkbox' },
  { name: 'doorOpen', label: 'Door is open', type: 'checkbox' },
  { name: 'mainsPower', label: 'Mains power is available', type: 'checkbox' },
  { name: 'sensorOk', label: 'Temperature sensor works', type: 'checkbox' },
  ...(device?.sensors.some((s) => s.type === 'GPS') ? [
    { name: 'latitude', label: 'Latitude', type: 'number', min: -90, max: 90, help: 'Leave empty for no position' },
    { name: 'longitude', label: 'Longitude', type: 'number', min: -180, max: 180 },
    { name: 'speedKmph', label: 'Speed', unit: 'km/h', type: 'number', min: 0, max: 300 },
  ] : []),
];

const HEALTH = { GOOD: 'Works as usual', CHECK: 'Inspection recommended', LEARNING: 'Still learning' };
const compare = (recent, usual, unit, digits = 1) =>
  (recent == null ? '–' : `${recent.toFixed(digits)} ${unit} (usual ${usual.toFixed(digits)})`);

/** Predictive maintenance: the newest cooling cycles compared with the usual ones of the same unit. */
function EquipmentHealth() {
  const state = usePolling('/storage-units/maintenance', 30);
  return (
    <Panel title="Health of the cooling units" note="Compares the last 3 cooling cycles with the usual ones. It needs 11 cycles before it can compare.">
      <DataState state={state} empty="No storage units with a device.">
        <Table responsive>
          <thead><tr><th>Storage unit</th><th>Result</th><th>Cooling speed</th><th>Cooling time</th><th>Cycles</th></tr></thead>
          <tbody>
            {(state.data || []).map((h) => (
              <tr key={h.unitId}>
                <td><strong>{h.unitCode}</strong><br /><small>{h.unitName}</small></td>
                <td><StatusBadge value={h.state} text={HEALTH[h.state]} />{h.findings.map((f) => <div key={f}><small>{f}</small></div>)}</td>
                <td>{compare(h.recentSpeed, h.usualSpeed, '°C/min', 2)}</td>
                <td>{compare(h.recentOnMinutes, h.usualOnMinutes, 'min')}</td>
                <td>{h.cycles}</td>
              </tr>
            ))}
          </tbody>
        </Table>
      </DataState>
    </Panel>
  );
}

function SensorDialog({ device, onChanged, onClose }) {
  const [error, setError] = useState('');

  async function change(sensor, status) {
    setError('');
    try {
      await api.put(`/sensors/${sensor.id}/status`, { status });
      onChanged();
    } catch (e) {
      setError(e.message);
    }
  }

  return (
    <Modal show={Boolean(device)} onHide={onClose} centered>
      <Modal.Header closeButton><Modal.Title as="h2">Sensors of {device?.deviceUid}</Modal.Title></Modal.Header>
      <Modal.Body>
        {error && <Alert variant="danger">{error}</Alert>}
        <Table>
          <thead><tr><th>Sensor</th><th>Model</th><th>Status</th></tr></thead>
          <tbody>
            {device?.sensors.map((s) => (
              <tr key={s.id}>
                <td>{s.type === 'GPS' ? 'GPS' : label(s.type)}</td>
                <td>{s.model || '–'}</td>
                <td>
                  <Form.Select size="sm" aria-label={`Status of ${s.type}`} value={s.status} onChange={(e) => change(s, e.target.value)}>
                    <option value="OK">OK</option><option value="FAULT">Fault</option><option value="DISABLED">Disabled</option>
                  </Form.Select>
                </td>
              </tr>
            ))}
          </tbody>
        </Table>
      </Modal.Body>
    </Modal>
  );
}

export default function Devices() {
  const { isAdmin } = useAuth();
  const state = usePolling('/devices', 5);
  const unitsState = usePolling('/storage-units', 15);
  const health = usePolling('/health', 10);
  const [dialog, setDialog] = useState({ kind: null, device: null });
  const [message, setMessage] = useState('');
  const devices = state.data || [];
  const units = unitsState.data || [];
  const freeUnits = units.filter((u) => !devices.some((d) => d.storageUnitId === u.unit.id));
  const close = () => setDialog({ kind: null, device: null });
  const open = (kind, device = null) => {
    setMessage('');
    setDialog({ kind, device });
  };
  // Use the newest copy, so the sensor list changes after an update
  const device = devices.find((d) => d.id === dialog.device?.id) || null;

  async function add(values) {
    const { TEMPERATURE, HUMIDITY, DOOR, GPS, ...rest } = values;
    const chosen = { TEMPERATURE, HUMIDITY, DOOR, GPS };
    await api.post('/devices', { ...rest, sensors: SENSORS.filter((s) => chosen[s]) });
    state.reload();
  }

  async function sendReading({ latitude, longitude, speedKmph, ...values }) {
    const hasPosition = latitude !== null && longitude !== null && latitude !== undefined;
    const result = await api.post('/telemetry', {
      ...values,
      messageId: `web-${crypto.randomUUID()}`,
      deviceId: device.deviceUid,
      recordedAt: new Date().toISOString(),
      mode: 'AUTO',
      gps: hasPosition ? { latitude, longitude, speedKmph } : null,
    });
    setMessage(`The simulated reading of ${device.deviceUid} is saved. ${result.openAlerts.length
      ? `Unresolved alerts of this unit: ${result.openAlerts.map((a) => label(a).toLowerCase()).join(', ')}.`
      : 'This unit has no unresolved alerts.'}`);
    state.reload();
  }

  return (
    <>
      <PageHeader title="Devices" text="A device is offline when its connection breaks, or when it has not sent anything for 60 seconds.">
        {isAdmin && <Button onClick={() => open('add')} disabled={!unitsState.data}><Icon name="plus" size={16} />Add device</Button>}
      </PageHeader>
      {MQTT_PROBLEMS[health.data?.mqtt] && <Alert variant="warning" className="m-0">{MQTT_PROBLEMS[health.data.mqtt]}</Alert>}
      {message && <Alert variant="success" className="m-0" dismissible onClose={() => setMessage('')}>{message}</Alert>}
      <Panel>
        <DataState state={state} empty="No devices yet.">
          <Table responsive>
            <thead><tr><th>Device</th><th>Storage unit</th><th>Connection</th><th>Sensors</th><th>Firmware</th>{isAdmin && <th aria-label="Actions" />}</tr></thead>
            <tbody>
              {devices.map((d) => (
                <tr key={d.id}>
                  <td><strong>{d.deviceUid}</strong><br /><SourceTag source={d.sourceType} />{!d.active && <small> Not in use</small>}</td>
                  <td className="nowrap">{d.storageUnitCode}</td>
                  <td><StatusBadge value={d.connectivity} /><br /><small>Last seen {timeAgo(d.lastSeenAt)}</small></td>
                  <td>
                    <div className="d-flex flex-wrap gap-1">
                      {d.sensors.map((s) => (
                        <StatusBadge key={s.id} value={s.status} text={`${s.type === 'GPS' ? 'GPS' : label(s.type)}${s.status === 'OK' ? '' : ` ${s.status.toLowerCase()}`}`} />
                      ))}
                    </div>
                  </td>
                  <td>{d.firmwareVersion || '–'}</td>
                  {isAdmin && (
                    <td>
                      <div className="row-actions">
                        <Button size="sm" variant="light" onClick={() => open('sensors', d)}>Sensors</Button>
                        <Button size="sm" variant="light" onClick={() => open('edit', d)}>Edit</Button>
                        {d.active && <Button size="sm" variant="outline-primary" onClick={() => open('reading', d)}>Send test reading</Button>}
                      </div>
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </Table>
        </DataState>
      </Panel>
      <EquipmentHealth />

      <FormDialog show={dialog.kind === 'add'} title="Add device" action="Add device" fields={newDeviceFields(freeUnits)}
        initial={{ TEMPERATURE: true, HUMIDITY: true, DOOR: true }} onSubmit={add} onClose={close}>
        {freeUnits.length === 0 && <Alert variant="warning">Every storage unit already has a device. Add a unit on the Temperature control page first.</Alert>}
      </FormDialog>
      <FormDialog show={dialog.kind === 'edit'} title={`Edit ${device?.deviceUid}`} action="Save"
        fields={editDeviceFields(units.filter((u) => u.unit.id === device?.storageUnitId || freeUnits.includes(u)))} initial={device}
        onSubmit={async (values) => {
          await api.put(`/devices/${device.id}`, values);
          state.reload();
        }} onClose={close} />
      <FormDialog show={dialog.kind === 'reading'} title={`Test reading for ${device?.deviceUid}`} action="Send" fields={readingFields(device)}
        initial={{ mainsPower: true, sensorOk: true }} onSubmit={sendReading} onClose={close}>
        <p className="text-secondary">Saves one reading as if the device had sent it. It is always stored and shown as simulated data.</p>
      </FormDialog>
      <SensorDialog device={dialog.kind === 'sensors' ? device : null} onChanged={state.reload} onClose={close} />
    </>
  );
}
