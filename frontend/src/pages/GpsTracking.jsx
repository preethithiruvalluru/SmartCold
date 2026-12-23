import { useState } from 'react';
import { Button, Table } from 'react-bootstrap';
import ShipmentMap from '../components/ShipmentMap.jsx';
import { DataState, PageHeader, Panel, SourceTag, StatusBadge } from '../components/ui.jsx';
import { timeAgo } from '../services/format.js';
import { usePolling } from '../services/usePolling.js';

export default function GpsTracking() {
  const state = usePolling('/shipments/locations', 5);
  const [selectedId, setSelectedId] = useState(null);
  const shipments = state.data || [];
  const selected = shipments.find((s) => s.shipmentId === selectedId);
  const route = usePolling(selected ? `/shipments/${selectedId}/gps` : null, 15);

  return (
    <>
      <PageHeader title="GPS tracking" text="Latest position of every active shipment. Red means the shipment has an unresolved temperature violation." />
      <DataState state={state} empty="There are no active shipments now.">
        <Panel>
          <ShipmentMap locations={selected ? [selected] : shipments} route={selected ? route.data || [] : []} />
        </Panel>
        <Panel title="Active shipments" actions={selected && <Button size="sm" variant="light" onClick={() => setSelectedId(null)}>Show all on the map</Button>}>
          <Table responsive>
            <thead><tr><th>Shipment</th><th>Unit</th><th>Route</th><th>Temperature</th><th>Speed</th><th>Last position</th><th aria-label="Actions" /></tr></thead>
            <tbody>
              {shipments.map((s) => (
                <tr key={s.shipmentId}>
                  <td><strong>{s.shipmentCode}</strong><br /><small>{s.productName}</small></td>
                  <td>{s.storageUnitCode}<br /><StatusBadge value={s.status} /></td>
                  <td>{[s.origin, s.destination].filter(Boolean).join(' to ') || '–'}</td>
                  <td><StatusBadge value={s.temperatureViolation ? 'CRITICAL' : 'NORMAL'} text={s.temperatureViolation ? 'Violation' : 'No violation'} /></td>
                  <td className="nowrap">{s.speedKmph === null ? '–' : `${Number(s.speedKmph).toFixed(0)} km/h`}</td>
                  <td>
                    {s.latitude === null ? <span className="text-secondary">No GPS position</span> : (
                      <>{timeAgo(s.recordedAt)} <SourceTag source={s.source} /><br /><small>{Number(s.latitude).toFixed(4)}, {Number(s.longitude).toFixed(4)}</small></>
                    )}
                  </td>
                  <td>
                    {s.latitude !== null && (
                      <div className="row-actions">
                        <Button size="sm" variant={s === selected ? 'primary' : 'outline-primary'} onClick={() => setSelectedId(s.shipmentId)}>Show route</Button>
                      </div>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </Table>
        </Panel>
      </DataState>
    </>
  );
}
