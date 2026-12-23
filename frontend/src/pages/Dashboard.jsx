import { useState } from 'react';
import { Form } from 'react-bootstrap';
import { Link } from 'react-router';
import AlertItem from '../components/AlertItem.jsx';
import RangeSelect from '../components/RangeSelect.jsx';
import ShipmentMap from '../components/ShipmentMap.jsx';
import { TemperatureChart } from '../components/UnitCharts.jsx';
import { DataState, PageHeader, Panel, StatCard, StatusBadge } from '../components/ui.jsx';
import { celsius, formatTime, percent } from '../services/format.js';
import { usePolling } from '../services/usePolling.js';

export default function Dashboard() {
  const state = usePolling('/dashboard', 5);
  const locations = usePolling('/shipments/locations', 10);
  const [unitId, setUnitId] = useState('');
  const [hours, setHours] = useState(24);
  const d = state.data;
  const selected = d?.units.find((u) => u.unit.id === Number(unitId)) || d?.units[0];
  const unhealthy = d ? d.criticalUnits + d.warningUnits : 0;

  return (
    <>
      <PageHeader title="Dashboard" text={state.updatedAt && `Refreshes every 5 seconds. Last update ${formatTime(state.updatedAt)}.`} />
      <DataState state={state}>
        {d && (
          <>
            <div className="stat-grid">
              <StatCard icon="box" name="Total shipments" value={d.totalShipments} />
              <StatCard icon="map" name="Active shipments" value={d.activeShipments} />
              <StatCard icon={unhealthy ? 'warning' : 'check'} name="Normal storage units" value={`${d.normalUnits} of ${d.totalUnits}`}
                tone={unhealthy ? 'warning' : d.normalUnits ? 'normal' : 'muted'}
                note={`${d.warningUnits} warning, ${d.criticalUnits} critical, ${d.noDataUnits} no data`} />
              <StatCard icon={d.openViolations ? 'warning' : 'check'} name="Temperature violations" value={d.openViolations}
                tone={d.openViolations ? 'critical' : 'normal'} note={d.openViolations ? 'Not resolved yet' : 'Nothing open'} />
              <StatCard icon="thermometer" name="Average temperature" value={celsius(d.averageTemperatureC)} note="Last reading of all units" />
              <StatCard icon="drop" name="Average humidity" value={percent(d.averageHumidityPct)} note="Last reading of all units" />
              <StatCard icon="snow" name="Cooling system" value={`${d.coolingOnUnits} ON`} note={`${d.totalUnits} units in total`} />
              <StatCard icon="wifi" name="Devices online" value={`${d.devicesOnline} of ${d.totalDevices}`}
                tone={d.totalDevices && d.devicesOnline === d.totalDevices ? 'normal' : 'muted'} />
            </div>

            <div className="two-columns">
              <Panel title="Temperature history" actions={(
                <div className="page-actions">
                  <Form.Select aria-label="Storage unit" value={selected?.unit.id || ''} onChange={(e) => setUnitId(e.target.value)}>
                    {d.units.map((u) => <option key={u.unit.id} value={u.unit.id}>{u.unit.name}</option>)}
                  </Form.Select>
                  <RangeSelect hours={hours} onChange={setHours} />
                </div>
              )}>
                {selected ? <TemperatureChart status={selected} hours={hours} /> : <div className="state">No storage units are assigned to you yet.</div>}
              </Panel>
              <Panel title="Recent alerts" actions={<Link to="/alerts">All alerts</Link>}>
                {d.recentAlerts.length === 0 ? <div className="state">No alerts.</div> : (
                  <ul className="alert-list">{d.recentAlerts.map((a) => <AlertItem key={a.id} alert={a} short
                    source={d.units.find((u) => u.unit.id === a.storageUnitId)?.readingSource} />)}</ul>
                )}
              </Panel>
            </div>

            <div className="two-columns">
              <Panel title="Shipment locations" actions={<Link to="/tracking">GPS tracking</Link>}>
                <DataState state={locations}>
                  {locations.data && <ShipmentMap locations={locations.data} small />}
                </DataState>
              </Panel>
              <Panel title="AI spoilage risk" note="Latest prediction of each active shipment" actions={<Link to="/risk">Details</Link>}>
                <div className="d-grid gap-2">
                  {['HIGH', 'MEDIUM', 'LOW'].map((level) => (
                    <div className="d-flex justify-content-between align-items-center" key={level}>
                      <StatusBadge value={level} text={`${level.charAt(0)}${level.slice(1).toLowerCase()} risk`} />
                      <strong>{d.riskSummary[level] || 0} {d.riskSummary[level] === 1 ? 'shipment' : 'shipments'}</strong>
                    </div>
                  ))}
                </div>
                {d.riskIsDemo && <p className="text-secondary small mt-3 mb-0">Demonstration results, based on sample or simulated data.</p>}
              </Panel>
            </div>
          </>
        )}
      </DataState>
    </>
  );
}
