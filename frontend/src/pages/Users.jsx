import { useState } from 'react';
import { Alert, Button, Form, Modal, Table } from 'react-bootstrap';
import FormDialog from '../components/FormDialog.jsx';
import { DataState, PageHeader, Panel, StatusBadge } from '../components/ui.jsx';
import { api } from '../services/api.js';
import { formatDateTime, ROLE_NAMES } from '../services/format.js';
import { usePolling } from '../services/usePolling.js';

const USER_FIELDS = [
  { name: 'fullName', label: 'Full name', required: true, maxLength: 100, wide: true },
  { name: 'role', label: 'Role', options: Object.entries(ROLE_NAMES).map(([value, label]) => ({ value, label })) },
  { name: 'status', label: 'Status', required: true,
    options: [{ value: 'PENDING', label: 'Waiting for approval' }, { value: 'ACTIVE', label: 'Active' }, { value: 'DISABLED', label: 'Disabled' }] },
];
const PASSWORD_FIELDS = [
  { name: 'newPassword', label: 'New password', type: 'password', autoComplete: 'new-password', required: true, wide: true, help: '8 to 72 characters' },
];

const toggle = (list, id) => (list.includes(id) ? list.filter((x) => x !== id) : [...list, id]);

function AccessForm({ user, onClose }) {
  const detail = usePolling(`/users/${user.id}`, 0);
  const units = usePolling('/storage-units', 0);
  const shipments = usePolling('/shipments', 0);
  const [changes, setChanges] = useState({});
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const unitIds = changes.unitIds || detail.data?.storageUnitIds || [];
  const shipmentIds = changes.shipmentIds || detail.data?.shipmentIds || [];
  const current = (shipments.data || []).filter((s) => !['DELIVERED', 'CANCELLED'].includes(s.status) || detail.data?.shipmentIds.includes(s.id));
  const problem = [detail, units, shipments].find((s) => s.error)?.error.message;
  const ready = detail.data && units.data && shipments.data;

  async function save(event) {
    event.preventDefault();
    setBusy(true);
    setError('');
    try {
      await api.put(`/users/${user.id}/assignments`, { storageUnitIds: unitIds, shipmentIds });
      onClose();
    } catch (e) {
      setError(e.message);
      setBusy(false);
    }
  }

  return (
    <Form onSubmit={save}>
      <Modal.Body>
        <p className="text-secondary">{user.fullName} sees only the units and shipments chosen here.</p>
        {!ready && !problem && <div className="state">Loading…</div>}
        {ready && (
          <>
            <fieldset>
              <legend className="form-label">Storage units and vehicles</legend>
              <div className="check-list">
                {units.data.map((u) => (
                  <Form.Check key={u.unit.id} id={`unit-${u.unit.id}`} label={u.unit.name} checked={unitIds.includes(u.unit.id)}
                    onChange={() => setChanges({ ...changes, unitIds: toggle(unitIds, u.unit.id) })} />
                ))}
              </div>
            </fieldset>
            <fieldset className="mt-3">
              <legend className="form-label">Shipments</legend>
              <div className="check-list">
                {current.map((s) => (
                  <Form.Check key={s.id} id={`shipment-${s.id}`} label={`${s.shipmentCode} (${s.storageUnitCode})`} checked={shipmentIds.includes(s.id)}
                    onChange={() => setChanges({ ...changes, shipmentIds: toggle(shipmentIds, s.id) })} />
                ))}
              </div>
            </fieldset>
          </>
        )}
        {(error || problem) && <Alert variant="danger" className="mt-3 mb-0">{error || problem}</Alert>}
      </Modal.Body>
      <Modal.Footer>
        <Button variant="light" onClick={onClose}>Cancel</Button>
        <Button type="submit" disabled={busy || !ready}>Save</Button>
      </Modal.Footer>
    </Form>
  );
}

export default function Users() {
  const state = usePolling('/users', 15);
  const [dialog, setDialog] = useState({ kind: null, user: null });
  const users = state.data || [];
  const waiting = users.filter((u) => u.status === 'PENDING').length;
  const close = () => setDialog({ kind: null, user: null });

  return (
    <>
      <PageHeader title="Users" text="New people register themselves. They can log in after you give them a role and set the status to Active." />
      {waiting > 0 && <Alert variant="warning" className="m-0">{waiting === 1 ? '1 person is' : `${waiting} people are`} waiting for approval.</Alert>}
      <Panel>
        <DataState state={state}>
          <Table responsive>
            <thead><tr><th>Name</th><th>Role</th><th>Status</th><th>Registered</th><th aria-label="Actions" /></tr></thead>
            <tbody>
              {users.map((u) => (
                <tr key={u.id}>
                  <td><strong>{u.fullName}</strong><br /><small>{u.email}</small></td>
                  <td>{ROLE_NAMES[u.role] || 'No role yet'}</td>
                  <td><StatusBadge value={u.status} text={u.status === 'PENDING' ? 'Waiting for approval' : undefined} /></td>
                  <td className="nowrap">{formatDateTime(u.createdAt)}</td>
                  <td>
                    <div className="row-actions">
                      <Button size="sm" variant={u.status === 'PENDING' ? 'primary' : 'light'} onClick={() => setDialog({ kind: 'edit', user: u })}>
                        {u.status === 'PENDING' ? 'Review' : 'Edit'}
                      </Button>
                      {u.role && u.role !== 'ADMIN' && <Button size="sm" variant="light" onClick={() => setDialog({ kind: 'access', user: u })}>Units and shipments</Button>}
                      <Button size="sm" variant="light" onClick={() => setDialog({ kind: 'password', user: u })}>Reset password</Button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </Table>
        </DataState>
      </Panel>
      <FormDialog show={dialog.kind === 'edit'} title={`Edit ${dialog.user?.fullName}`} action="Save" fields={USER_FIELDS} initial={dialog.user}
        onSubmit={async (values) => {
          await api.put(`/users/${dialog.user.id}`, values);
          state.reload();
        }} onClose={close} />
      <FormDialog show={dialog.kind === 'password'} title={`Reset password of ${dialog.user?.fullName}`} action="Reset password" fields={PASSWORD_FIELDS}
        onSubmit={(values) => api.put(`/users/${dialog.user.id}/password`, values)} onClose={close} />
      <Modal show={dialog.kind === 'access'} onHide={close} centered>
        <Modal.Header closeButton><Modal.Title as="h2">Units and shipments</Modal.Title></Modal.Header>
        {dialog.kind === 'access' && <AccessForm user={dialog.user} onClose={close} />}
      </Modal>
    </>
  );
}
