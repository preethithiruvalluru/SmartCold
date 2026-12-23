import { useState } from 'react';
import { Button, Table } from 'react-bootstrap';
import FormDialog from '../components/FormDialog.jsx';
import Icon from '../components/Icon.jsx';
import { ConfirmDialog, DataState, PageHeader, Panel, StatusBadge } from '../components/ui.jsx';
import { api } from '../services/api.js';
import { CATEGORY_NAMES, celsius, range } from '../services/format.js';
import { usePolling } from '../services/usePolling.js';

const FIELDS = [
  { name: 'name', label: 'Name', required: true, maxLength: 100 },
  { name: 'category', label: 'Category', required: true, options: Object.entries(CATEGORY_NAMES).map(([value, label]) => ({ value, label })) },
  { name: 'minTempC', label: 'Lowest allowed temperature', unit: '°C', type: 'number', required: true },
  { name: 'maxTempC', label: 'Highest allowed temperature', unit: '°C', type: 'number', required: true },
  { name: 'targetTempC', label: 'Target temperature', unit: '°C', type: 'number', required: true },
  { name: 'warningMarginC', label: 'Warning margin', unit: '°C', type: 'number', min: 0, required: true, help: 'Orange when the reading is this close to a limit' },
  { name: 'minHumidityPct', label: 'Lowest humidity', unit: '%', type: 'number', min: 0, max: 100, help: 'Leave empty if it does not matter' },
  { name: 'maxHumidityPct', label: 'Highest humidity', unit: '%', type: 'number', min: 0, max: 100, help: 'Leave empty if it does not matter' },
  { name: 'limitSource', label: 'Where do these limits come from?', required: true, wide: true, maxLength: 500, help: 'For example the product label or your quality team' },
  { name: 'active', label: 'In use', type: 'checkbox', wide: true },
];

export default function Products() {
  const state = usePolling('/products', 0);
  const [form, setForm] = useState(null);
  const [removing, setRemoving] = useState(null);

  async function save(values) {
    if (form.id) await api.put(`/products/${form.id}`, values);
    else await api.post('/products', values);
    state.reload();
  }

  return (
    <>
      <PageHeader title="Product limits" text="The temperature and humidity each product needs. The sample products use demo values: check them before real use.">
        <Button onClick={() => setForm({ active: true })}><Icon name="plus" size={16} />Add product</Button>
      </PageHeader>
      <Panel>
        <DataState state={state} empty="No products yet.">
          <Table responsive>
            <thead><tr><th>Product</th><th>Temperature</th><th>Target</th><th>Warning margin</th><th>Humidity</th><th>Source of limits</th><th>Status</th><th aria-label="Actions" /></tr></thead>
            <tbody>
              {(state.data || []).map((p) => (
                <tr key={p.id}>
                  <td><strong>{p.name}</strong><br /><small>{CATEGORY_NAMES[p.category]}</small></td>
                  <td className="nowrap">{range(p.minTempC, p.maxTempC)}</td>
                  <td className="nowrap">{celsius(p.targetTempC)}</td>
                  <td className="nowrap">{celsius(p.warningMarginC)}</td>
                  <td className="nowrap">{range(p.minHumidityPct, p.maxHumidityPct, '%')}</td>
                  <td><small>{p.limitSource}</small></td>
                  <td><StatusBadge value={p.active ? 'ACTIVE' : 'DISABLED'} text={p.active ? 'In use' : 'Not in use'} /></td>
                  <td>
                    <div className="row-actions">
                      <Button size="sm" variant="light" onClick={() => setForm(p)}>Edit</Button>
                      {p.active && <Button size="sm" variant="light" onClick={() => setRemoving(p)}>Stop using</Button>}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </Table>
        </DataState>
      </Panel>
      <FormDialog show={Boolean(form)} size="lg" title={form?.id ? `Edit ${form.name}` : 'Add product'} action="Save"
        fields={FIELDS} initial={form} onSubmit={save} onClose={() => setForm(null)} />
      <ConfirmDialog show={Boolean(removing)} title={`Stop using ${removing?.name}?`} action="Stop using"
        text="It can no longer be chosen for new shipments. Old shipments and reports keep it. You can switch it on again with Edit."
        onConfirm={async () => {
          await api.delete(`/products/${removing.id}`);
          state.reload();
        }} onClose={() => setRemoving(null)} />
    </>
  );
}
