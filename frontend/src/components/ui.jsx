// Small building blocks used on every page.
import { useState } from 'react';
import { Alert, Button, Card, Modal, Spinner } from 'react-bootstrap';
import Icon from './Icon.jsx';
import { formatTime, label } from '../services/format.js';

export function PageHeader({ title, text, children }) {
  return (
    <div className="page-header">
      <div>
        <h1>{title}</h1>
        {text && <p>{text}</p>}
      </div>
      {children && <div className="page-actions">{children}</div>}
    </div>
  );
}

export function Panel({ title, note, actions, children, className = '' }) {
  return (
    <Card as="section" className={`panel ${className}`}>
      {(title || actions) && (
        <div className="panel-head">
          <div>
            {title && <h2>{title}</h2>}
            {note && <p>{note}</p>}
          </div>
          {actions}
        </div>
      )}
      {children}
    </Card>
  );
}

/** One number with a name. `tone` adds a coloured icon: normal, warning, critical or info. */
export function StatCard({ icon, name, value, note, tone = 'info' }) {
  return (
    <Card className="stat">
      <span className={`stat-icon tone-${tone}`}><Icon name={icon} /></span>
      <div>
        <div className="stat-name">{name}</div>
        <div className="stat-value">{value}</div>
        {note && <div className="stat-note">{note}</div>}
      </div>
    </Card>
  );
}

const TONES = {
  NORMAL: ['normal', 'check'], WARNING: ['warning', 'warning'], CRITICAL: ['critical', 'warning'],
  NO_DATA: ['muted', 'minus'], INFO: ['info', 'bell'],
  LOW: ['normal', 'check'], MEDIUM: ['warning', 'warning'], HIGH: ['critical', 'warning'],
  ONLINE: ['normal', 'wifi'], OFFLINE: ['muted', 'wifi'],
  OPEN: ['critical', 'bell'], RESOLVED: ['normal', 'check'],
  ACTIVE: ['normal', 'check'], PENDING: ['warning', 'clock'], DISABLED: ['muted', 'minus'],
  PLANNED: ['muted', 'clock'], IN_TRANSIT: ['info', 'map'], IN_STORAGE: ['info', 'box'],
  DELIVERED: ['normal', 'check'], CANCELLED: ['muted', 'close'],
  GOOD: ['normal', 'check'], CHECK: ['warning', 'warning'], LEARNING: ['muted', 'clock'],
  OK: ['normal', 'check'], FAULT: ['critical', 'warning'],
};

/** Colour, icon and words together, so the meaning never depends on colour alone. */
export function StatusBadge({ value, text }) {
  const [tone, icon] = TONES[value] || ['muted', 'minus'];
  return (
    <span className={`status tone-${tone}`}><Icon name={icon} size={14} />{text || label(value)}</span>
  );
}

/** Shows where a value came from. Real hardware data has no tag. */
export function SourceTag({ source }) {
  if (!source || source === 'HARDWARE') return null;
  return (
    <span className="source-tag" title="This is not a real hardware measurement">
      {source === 'SAMPLE' ? 'Sample data' : 'Simulated data'}
    </span>
  );
}

/** Loading, error and empty states in one place. Children show as soon as there is data. */
export function DataState({ state, empty, children }) {
  const { data, error, loading, updatedAt } = state;
  if (loading) {
    return <div className="state"><Spinner size="sm" /> Loading…</div>;
  }
  if (error && !data) {
    return <Alert variant="danger" className="m-0">{error.message}</Alert>;
  }
  return (
    <>
      {error && (
        <Alert variant="warning" className="py-2">
          {error.message} Showing data from {formatTime(updatedAt)}.
        </Alert>
      )}
      {Array.isArray(data) && data.length === 0 && empty ? <div className="state">{empty}</div> : children}
    </>
  );
}

/** Asks before doing something that cannot be taken back. */
export function ConfirmDialog({ show, title, text, action, danger, onConfirm, onClose }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function confirm() {
    setBusy(true);
    setError('');
    try {
      await onConfirm();
      onClose();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Modal show={show} onHide={onClose} onExited={() => setError('')} centered>
      <Modal.Header closeButton><Modal.Title as="h2">{title}</Modal.Title></Modal.Header>
      <Modal.Body>
        {text}
        {error && <Alert variant="danger" className="mt-3 mb-0">{error}</Alert>}
      </Modal.Body>
      <Modal.Footer>
        <Button variant="light" onClick={onClose}>Go back</Button>
        <Button variant={danger ? 'danger' : 'primary'} onClick={confirm} disabled={busy}>{action}</Button>
      </Modal.Footer>
    </Modal>
  );
}
