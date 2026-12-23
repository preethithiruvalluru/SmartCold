import { useState } from 'react';
import { Alert, Button, Col, Form, Row, Table } from 'react-bootstrap';
import Icon from '../components/Icon.jsx';
import { PageHeader, Panel } from '../components/ui.jsx';
import { api, query } from '../services/api.js';
import { usePolling } from '../services/usePolling.js';

// needs: which boxes the report uses. "day" and "week" need one date, "period" needs two.
const TYPES = {
  daily: { name: 'Daily temperature', needs: 'day' },
  weekly: { name: 'Weekly temperature', needs: 'week' },
  shipment: { name: 'One shipment', needs: 'shipment' },
  violations: { name: 'Temperature violations', needs: 'period' },
  cooling: { name: 'Cooling system', needs: 'period' },
  humidity: { name: 'Humidity', needs: 'period' },
  'ai-risk': { name: 'AI spoilage risk', needs: 'nothing' },
};

const localDate = (daysAgo = 0) => {
  const date = new Date();
  date.setDate(date.getDate() - daysAgo);
  return date.toLocaleDateString('en-CA'); // 2026-12-23
};

export default function Reports() {
  const [type, setType] = useState('daily');
  const [from, setFrom] = useState(localDate(6));
  const [to, setTo] = useState(localDate());
  const [shipmentId, setShipmentId] = useState('');
  const [report, setReport] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const { data: shipments } = usePolling('/shipments', 0);
  const { needs } = TYPES[type];

  function path(format) {
    const values = {
      day: { from: to }, week: { to }, period: { from, to }, shipment: { shipmentId }, nothing: {},
    }[needs];
    return `/reports/${type}${query({ ...values, format })}`;
  }

  async function run(work) {
    setBusy(true);
    setError('');
    try {
      await work();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  const show = (event) => {
    event.preventDefault();
    run(async () => setReport({ ...(await api.get(path('json'))), path: { csv: path('csv'), pdf: path('pdf') } }));
  };
  // Downloads use the settings of the report on screen, even if the boxes were changed afterwards
  const download = (format) => run(() => api.download(report.path[format], `smartcold-${report.type}-${localDate()}.${format}`));

  return (
    <>
      <PageHeader title="Reports" />
      <Panel>
        <Form onSubmit={show}>
          <Row className="g-3 align-items-end">
            <Col md={4} lg={3}>
              <Form.Group controlId="report-type">
                <Form.Label>Report</Form.Label>
                <Form.Select value={type} onChange={(e) => setType(e.target.value)}>
                  {Object.entries(TYPES).map(([value, t]) => <option key={value} value={value}>{t.name}</option>)}
                </Form.Select>
              </Form.Group>
            </Col>
            {needs === 'period' && (
              <Col xs={6} md={3} lg={2}>
                <Form.Group controlId="report-from">
                  <Form.Label>From</Form.Label>
                  <Form.Control type="date" required max={to} value={from} onChange={(e) => setFrom(e.target.value)} />
                </Form.Group>
              </Col>
            )}
            {['day', 'week', 'period'].includes(needs) && (
              <Col xs={6} md={3} lg={2}>
                <Form.Group controlId="report-to">
                  <Form.Label>{{ day: 'Day', week: 'Last day of the week', period: 'To' }[needs]}</Form.Label>
                  <Form.Control type="date" required value={to} onChange={(e) => setTo(e.target.value)} />
                </Form.Group>
              </Col>
            )}
            {needs === 'shipment' && (
              <Col md={4} lg={3}>
                <Form.Group controlId="report-shipment">
                  <Form.Label>Shipment</Form.Label>
                  <Form.Select required value={shipmentId} onChange={(e) => setShipmentId(e.target.value)}>
                    <option value="">Choose…</option>
                    {(shipments || []).map((s) => <option key={s.id} value={s.id}>{s.shipmentCode} ({s.productName})</option>)}
                  </Form.Select>
                </Form.Group>
              </Col>
            )}
            <Col xs="auto"><Button type="submit" disabled={busy}>Show report</Button></Col>
          </Row>
        </Form>
        {error && <Alert variant="danger" className="mt-3 mb-0">{error}</Alert>}
      </Panel>

      {report && (
        <Panel title={report.title} note={report.period} actions={(
          <div className="page-actions">
            <Button size="sm" variant="outline-primary" disabled={busy} onClick={() => download('pdf')}><Icon name="download" size={16} />PDF</Button>
            <Button size="sm" variant="outline-primary" disabled={busy} onClick={() => download('csv')}><Icon name="download" size={16} />CSV</Button>
          </div>
        )}>
          {report.rows.length === 0 ? <div className="state">Nothing was recorded for this report.</div> : (
            <Table responsive>
              <thead><tr>{report.columns.map((c) => <th key={c}>{c}</th>)}</tr></thead>
              <tbody>
                {report.rows.map((row, i) => (
                  <tr key={i}>{row.map((cell, j) => <td key={report.columns[j]}>{cell === null ? '–' : String(cell)}</td>)}</tr>
                ))}
              </tbody>
            </Table>
          )}
          {report.notes.map((n) => <p className="small text-secondary mt-3 mb-0" key={n}>{n}</p>)}
        </Panel>
      )}
    </>
  );
}
