import { useState } from 'react';
import { Button, Form } from 'react-bootstrap';
import AlertItem from '../components/AlertItem.jsx';
import { ConfirmDialog, DataState, PageHeader } from '../components/ui.jsx';
import { api, query } from '../services/api.js';
import { label } from '../services/format.js';
import { usePolling } from '../services/usePolling.js';

export default function Alerts() {
  const [status, setStatus] = useState('OPEN');
  const [severity, setSeverity] = useState('');
  const [closing, setClosing] = useState(null);
  const state = usePolling(`/alerts${query({ status, severity, limit: 200 })}`, 5);
  const { data: units } = usePolling('/storage-units', 30);

  return (
    <>
      <PageHeader title="Alerts" text="Most alerts close automatically when the problem is over. A shipment violation stays until a person resolves it.">
        <Form.Select aria-label="Status" value={status} onChange={(e) => setStatus(e.target.value)}>
          <option value="OPEN">Not resolved</option>
          <option value="RESOLVED">Resolved</option>
          <option value="">All alerts</option>
        </Form.Select>
        <Form.Select aria-label="Severity" value={severity} onChange={(e) => setSeverity(e.target.value)}>
          <option value="">All severities</option>
          <option value="CRITICAL">Critical</option>
          <option value="WARNING">Warning</option>
          <option value="INFO">Info</option>
        </Form.Select>
      </PageHeader>
      <DataState state={state} empty={status === 'OPEN' ? 'No unresolved alerts.' : 'No alerts match these filters.'}>
        <ul className="alert-list">
          {(state.data || []).map((a) => (
            <AlertItem key={a.id} alert={a} source={units?.find((u) => u.unit.id === a.storageUnitId)?.readingSource}>
              {a.status === 'OPEN' && (
                <div><Button size="sm" variant="outline-primary" onClick={() => setClosing(a)}>Mark as resolved</Button></div>
              )}
            </AlertItem>
          ))}
        </ul>
      </DataState>
      <ConfirmDialog show={Boolean(closing)} title="Mark this alert as resolved?" action="Mark as resolved"
        text={closing && `${label(closing.type)}: ${closing.description} If the problem is still there, the next reading opens a new alert.`}
        onConfirm={async () => {
          await api.put(`/alerts/${closing.id}/resolve`);
          state.reload();
        }} onClose={() => setClosing(null)} />
    </>
  );
}
