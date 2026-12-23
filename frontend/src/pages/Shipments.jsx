import { useState } from 'react';
import { Button, Dropdown, Form, Table } from 'react-bootstrap';
import FormDialog from '../components/FormDialog.jsx';
import HistoryChart from '../components/HistoryChart.jsx';
import Icon from '../components/Icon.jsx';
import { ConfirmDialog, DataState, PageHeader, Panel, StatusBadge } from '../components/ui.jsx';
import { api, query } from '../services/api.js';
import { useAuth } from '../services/auth.jsx';
import { formatDateTime, label, range } from '../services/format.js';
import { usePolling } from '../services/usePolling.js';

const STATUSES = ['PLANNED', 'IN_STORAGE', 'IN_TRANSIT', 'DELIVERED', 'CANCELLED'];
const NEXT = {
  PLANNED: ['IN_STORAGE', 'IN_TRANSIT', 'CANCELLED'],
  IN_STORAGE: ['IN_TRANSIT', 'DELIVERED', 'CANCELLED'],
  IN_TRANSIT: ['IN_STORAGE', 'DELIVERED', 'CANCELLED'],
};

/** The date box needs local time in the form 2026-12-23T18:30. */
function toDateBox(value) {
  if (!value) return '';
  const date = new Date(value);
  return new Date(date.getTime() - date.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
}

function shipmentFields(products, units) {
  return [
    { name: 'shipmentCode', label: 'Shipment ID', required: true, maxLength: 30, help: 'Unique, for example SHP-1005' },
    { name: 'productId', label: 'Product', required: true, numeric: true, options: products.map((p) => ({ value: p.id, label: p.name })) },
    { name: 'storageUnitId', label: 'Storage unit or vehicle', required: true, numeric: true,
      options: units.map((u) => ({ value: u.unit.id, label: `${u.unit.name} (${u.unit.code})` })) },
    { name: 'expectedEndAt', label: 'Expected arrival', type: 'datetime-local' },
    { name: 'quantity', label: 'Quantity', type: 'number', step: 1, min: 1 },
    { name: 'quantityUnit', label: 'Counted in', maxLength: 20, help: 'For example boxes or litres' },
    { name: 'origin', label: 'From', maxLength: 120 },
    { name: 'destination', label: 'To', maxLength: 120 },
    { name: 'destinationLat', label: 'Destination latitude', type: 'number', min: -90, max: 90, help: 'Optional, for the map' },
    { name: 'destinationLng', label: 'Destination longitude', type: 'number', min: -180, max: 180, help: 'Optional, for the map' },
  ];
}

function ShipmentDetails({ shipment, product }) {
  const period = query({ from: shipment.startedAt, to: shipment.endedAt, points: 400, limit: 2000 });
  const history = usePolling(shipment.startedAt ? `/shipments/${shipment.id}/temperature${period}` : null, 15);
  return (
    <Panel title={`Temperature of ${shipment.shipmentCode}`}
      note={`${shipment.productName}${product ? `, allowed ${range(product.minTempC, product.maxTempC)}` : ''}. Shows the whole shipment.`}>
      {shipment.startedAt ? (
        <HistoryChart state={history} valueKey="temperatureC" name="Temperature" unit="°C" color="var(--chart-temperature)" showCooling
          empty="No readings were recorded during this shipment."
          limits={[{ value: product?.maxTempC, label: 'Highest' }, { value: product?.minTempC, label: 'Lowest', below: true }]} />
      ) : <div className="state">This shipment has not started yet.</div>}
    </Panel>
  );
}

export default function Shipments() {
  const { user, isAdmin } = useAuth();
  const [status, setStatus] = useState('');
  const state = usePolling(`/shipments${query({ status })}`, 10);
  const { data: products } = usePolling('/products', 0);
  const { data: units } = usePolling('/storage-units', 0);
  const [selectedId, setSelectedId] = useState(null);
  const [form, setForm] = useState(null);
  const [change, setChange] = useState(null);

  const canEdit = isAdmin || user.role === 'WAREHOUSE_MANAGER';
  const shipments = state.data || [];
  const selected = shipments.find((s) => s.id === selectedId);
  // An inactive product can stay on its old shipment but is not offered for new ones
  const choices = (products || []).filter((p) => p.active || p.id === form?.productId);

  async function save(values) {
    if (form.id) await api.put(`/shipments/${form.id}`, values);
    else await api.post('/shipments', values);
    state.reload();
  }

  return (
    <>
      <PageHeader title="Shipments">
        <Form.Select aria-label="Status" value={status} onChange={(e) => setStatus(e.target.value)}>
          <option value="">All statuses</option>
          {STATUSES.map((s) => <option key={s} value={s}>{label(s)}</option>)}
        </Form.Select>
        {canEdit && <Button onClick={() => setForm({})} disabled={!products || !units}><Icon name="plus" size={16} />Add shipment</Button>}
      </PageHeader>
      <Panel>
        <DataState state={state} empty={status ? 'No shipment has this status.' : 'No shipments yet.'}>
          <Table responsive>
            <thead><tr><th>Shipment</th><th>Storage unit</th><th>Quantity</th><th>Route</th><th>Started</th><th>Status</th><th aria-label="Actions" /></tr></thead>
            <tbody>
              {shipments.map((s) => (
                <tr key={s.id}>
                  <td><strong>{s.shipmentCode}</strong><br /><small>{s.productName}</small></td>
                  <td className="nowrap">{s.storageUnitCode}</td>
                  <td className="nowrap">{s.quantity === null ? '–' : `${s.quantity.toLocaleString('en-IN')} ${s.quantityUnit || ''}`}</td>
                  <td>{[s.origin, s.destination].filter(Boolean).join(' to ') || '–'}</td>
                  <td className="nowrap">{formatDateTime(s.startedAt)}</td>
                  <td><StatusBadge value={s.status} /></td>
                  <td>
                    <div className="row-actions">
                      <Button size="sm" variant={s.id === selectedId ? 'primary' : 'outline-primary'} onClick={() => setSelectedId(s.id === selectedId ? null : s.id)}>Temperature</Button>
                      {NEXT[s.status] && canEdit && <Button size="sm" variant="light" onClick={() => setForm(s)} disabled={!products || !units}>Edit</Button>}
                      {NEXT[s.status] && (
                        <Dropdown align="end">
                          <Dropdown.Toggle size="sm" variant="light">Status</Dropdown.Toggle>
                          <Dropdown.Menu popperConfig={{ strategy: 'fixed' }} renderOnMount>
                            {NEXT[s.status].map((next) => (
                              <Dropdown.Item key={next} onClick={() => setChange({ shipment: s, next })}>{label(next)}</Dropdown.Item>
                            ))}
                          </Dropdown.Menu>
                        </Dropdown>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </Table>
        </DataState>
      </Panel>
      {selected && <ShipmentDetails key={selected.id} shipment={selected} product={products?.find((p) => p.id === selected.productId)} />}

      <FormDialog show={Boolean(form)} size="lg" title={form?.id ? `Edit ${form.shipmentCode}` : 'Add shipment'} action="Save"
        fields={shipmentFields(choices, units || [])} initial={form && { ...form, expectedEndAt: toDateBox(form.expectedEndAt) }}
        onSubmit={save} onClose={() => setForm(null)} />
      <ConfirmDialog show={Boolean(change)} title="Change shipment status?" action="Change status" danger={change?.next === 'CANCELLED'}
        text={change && (
          <>
            {change.shipment.shipmentCode} changes from {label(change.shipment.status).toLowerCase()} to <strong>{label(change.next).toLowerCase()}</strong>.
            {!['IN_STORAGE', 'IN_TRANSIT'].includes(change.next) && ' This cannot be changed back.'}
          </>
        )}
        onConfirm={async () => {
          await api.put(`/shipments/${change.shipment.id}/status`, { status: change.next });
          state.reload();
        }} onClose={() => setChange(null)} />
    </>
  );
}
