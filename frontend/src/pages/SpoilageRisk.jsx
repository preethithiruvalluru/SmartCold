import { useState } from 'react';
import { Alert, Button, Form, Table } from 'react-bootstrap';
import Icon from '../components/Icon.jsx';
import { DataState, PageHeader, Panel, StatusBadge } from '../components/ui.jsx';
import { api } from '../services/api.js';
import { formatDateTime, label } from '../services/format.js';
import { usePolling } from '../services/usePolling.js';

const score = (value) => Math.round(Number(value) * 100);
const ACTIVE = ['IN_TRANSIT', 'IN_STORAGE'];
const LEVELS = ['LOW', 'MEDIUM', 'HIGH'];
const EFFECTS = { too_warm: 'Too warm', too_cold: 'Too cold', humidity: 'Humidity', storage_time: 'Storage time' };

/** How many points of the score each problem explains. */
function Effects({ values }) {
  const important = Object.entries(values || {}).filter(([name, v]) => EFFECTS[name] && score(v) >= 1).sort((a, b) => b[1] - a[1]);
  if (!important.length) return null;
  return (
    <dl className="effects">
      {important.map(([name, v]) => [
        <dt key={name}>{EFFECTS[name]}</dt>,
        <div key={`${name}-bar`} className="bar" aria-hidden="true"><i style={{ width: `${score(v)}%` }} /></div>,
        <dd key={`${name}-value`}>+{score(v)}</dd>,
      ])}
    </dl>
  );
}

/** Test results, so nobody trusts the model more than it deserves. */
function ModelPanel() {
  const state = usePolling('/predictions/model', 60);
  const model = state.data;
  return (
    <Panel title="How good is the model?" note="Tested with simulated shipments that it had never seen.">
      <DataState state={state}>
        {model && (
          <>
            <p>
              {model.method}, trained with {model.training_shipments.toLocaleString('en-IN')} simulated shipments. In the test with {model.test_shipments.toLocaleString('en-IN')} others,{' '}
              <strong>{Math.round(model.test.accuracy * 100)}%</strong> got the right level. It found{' '}
              <strong>{Math.round(model.test.levels.HIGH.recall * 100)}%</strong> of the high risks.
            </p>
            <Table size="sm" className="matrix">
              <thead><tr><th>True level</th>{LEVELS.map((l) => <th key={l}>Predicted {l.toLowerCase()}</th>)}</tr></thead>
              <tbody>
                {LEVELS.map((l, row) => (
                  <tr key={l}>
                    <th scope="row">{label(l)}</th>
                    {model.test.confusion_matrix.values[row].map((n, col) => <td key={LEVELS[col]} className={row === col ? 'right' : ''}>{n}</td>)}
                  </tr>
                ))}
              </tbody>
            </Table>
            <p className="small text-secondary mt-3 mb-0">These numbers say nothing about real food or medicine, because the training data is simulated. Version {model.model_version}.</p>
          </>
        )}
      </DataState>
    </Panel>
  );
}

function RiskCard({ shipment }) {
  const state = usePolling(`/shipments/${shipment.id}/predictions`, 30);
  const predictions = state.data || [];
  const [latest, ...older] = predictions;
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function check() {
    setBusy(true);
    setError('');
    try {
      await api.post(`/shipments/${shipment.id}/predictions`);
      state.reload();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Panel title={shipment.shipmentCode} note={shipment.productName}
      actions={latest && <StatusBadge value={latest.riskLevel} text={`${label(latest.riskLevel)} risk`} />}>
      <DataState state={state} empty="No prediction yet for this shipment.">
        {latest && (
          <>
            <div className="risk-score"><b>{score(latest.riskScore)}</b><span className="text-secondary">of 100</span></div>
            <div className="risk-bar mb-3"><div className={latest.riskLevel} style={{ width: `${score(latest.riskScore)}%` }} /></div>
            <Effects values={latest.details?.effects} />
            <p>{latest.explanation}</p>
            <p className="small text-secondary mb-0">
              {formatDateTime(latest.predictedAt)}. {latest.demo && <strong>Demonstration result. </strong>}{latest.disclaimer}
            </p>
            {older.length > 0 && (
              <details className="mt-3">
                <summary>Earlier predictions ({older.length})</summary>
                <Table size="sm" className="mt-2">
                  <thead><tr><th>Time</th><th>Risk</th><th>Score</th></tr></thead>
                  <tbody>
                    {older.slice(0, 20).map((p) => (
                      <tr key={p.id}><td>{formatDateTime(p.predictedAt)}</td><td>{label(p.riskLevel)}</td><td>{score(p.riskScore)}</td></tr>
                    ))}
                  </tbody>
                </Table>
              </details>
            )}
          </>
        )}
      </DataState>
      {error && <Alert variant="warning" className="mt-3 mb-0 py-2">{error}</Alert>}
      {ACTIVE.includes(shipment.status) && (
        <div className="mt-3"><Button size="sm" variant="outline-primary" onClick={check} disabled={busy}><Icon name="refresh" size={14} />{busy ? 'Checking…' : 'Check now'}</Button></div>
      )}
    </Panel>
  );
}

export default function SpoilageRisk() {
  const state = usePolling('/shipments', 30);
  const [all, setAll] = useState(false);
  const shipments = (state.data || []).filter((s) => all || ACTIVE.includes(s.status));

  return (
    <>
      <PageHeader title="AI spoilage risk" text="An early warning from temperature history. 0 is the lowest risk and 100 is the highest.">
        <Form.Check id="all-shipments" type="switch" label="Include shipments that are not active" checked={all} onChange={(e) => setAll(e.target.checked)} />
      </PageHeader>
      <Alert variant="info" className="m-0">
        Demonstration results: the model learned from simulated shipments. It checks each active shipment every 5 minutes.
        A prediction can never prove that food or medicine is safe.
      </Alert>
      <DataState state={state}>
        {shipments.length === 0 ? <div className="state">No active shipments.</div> : (
          <div className="unit-grid">{shipments.map((s) => <RiskCard key={s.id} shipment={s} />)}</div>
        )}
      </DataState>
      <ModelPanel />
    </>
  );
}
