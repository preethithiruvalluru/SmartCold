import { SourceTag, StatusBadge } from './ui.jsx';
import { formatDateTime, label } from '../services/format.js';

/**
 * One alert. `children` can add a button; `short` leaves out the details for the dashboard.
 * `source` is where the unit's readings come from, so alerts about sample data are labelled too.
 */
export default function AlertItem({ alert, source, short, children }) {
  const resolved = alert.status === 'RESOLVED';
  const place = [alert.storageUnitCode, alert.shipmentCode].filter(Boolean).join(', shipment ');
  return (
    <li className={`alert-item severity-${alert.severity} ${resolved ? 'resolved' : ''}`}>
      <div>
        <div className="alert-title">
          <strong>{label(alert.type)}</strong>
          <StatusBadge value={alert.severity} />
          {(!short || resolved) && <StatusBadge value={alert.status} text={resolved ? 'Resolved' : 'Not resolved'} />}
          <SourceTag source={source} />
        </div>
        <p className="mt-1">{alert.description}</p>
        {!short && alert.recommendedAction && <p className="mt-1"><strong>What to do:</strong> {alert.recommendedAction}</p>}
        <p className="meta mt-1">
          {place && <>{place}. </>}Started {formatDateTime(alert.openedAt)}.
          {resolved && <> Resolved {formatDateTime(alert.resolvedAt)}{alert.resolvedByUserId ? ' by a user' : ' automatically'}.</>}
          {!short && alert.emailSentAt && <> Email sent {formatDateTime(alert.emailSentAt)}.</>}
        </p>
      </div>
      {children}
    </li>
  );
}
