import { useState } from 'react';
import { Button, Table } from 'react-bootstrap';
import {
  CartesianGrid, Line, LineChart, ReferenceArea, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis,
} from 'recharts';
import { DataState, SourceTag } from './ui.jsx';
import { formatDateTime, formatTime } from '../services/format.js';

const DAY = 24 * 3600 * 1000;
const dayMonth = new Intl.DateTimeFormat('en-IN', { day: 'numeric', month: 'short' });

/**
 * Prepares the points for the graph. When readings stop for a long time an empty point is added,
 * so the line breaks there. A joined line would suggest measurements that do not exist.
 */
function prepare(rows, valueKey) {
  const points = rows
    .filter((r) => r[valueKey] !== null)
    .map((r) => ({ time: new Date(r.recordedAt).getTime(), value: Number(r[valueKey]), coolingOn: r.coolingOn, source: r.source }));
  const steps = points.slice(1).map((p, i) => p.time - points[i].time).sort((a, b) => a - b);
  const usual = steps[Math.floor(steps.length / 2)] || 60000;
  const longest = Math.max(usual * 6, 120000);
  const withGaps = [];
  points.forEach((p, i) => {
    if (i > 0 && p.time - points[i - 1].time > longest) withGaps.push({ time: points[i - 1].time + 1, value: null });
    withGaps.push(p);
  });
  return { points, withGaps };
}

/** Whole, evenly spaced numbers for the side of the graph, with some space above and below the values. */
function yTicks(values) {
  const low = Math.min(...values);
  const high = Math.max(...values);
  const step = [1, 2, 5, 10, 20, 50].find((s) => (high - low) / s <= 5) || 100;
  const ticks = [];
  for (let t = Math.floor((low - step * 0.3) / step) * step; t < high + step * 1.3; t += step) ticks.push(t);
  return ticks;
}

/** Joins neighbouring "cooling ON" readings into bands for the background. */
function coolingBands(withGaps) {
  const bands = [];
  let start = null;
  let last = null;
  withGaps.forEach((p) => {
    if (p.coolingOn) {
      start ??= p.time;
      last = p.time;
    } else if (start !== null) {
      bands.push([start, p.value === null ? last : p.time]);
      start = null;
    }
  });
  if (start !== null) bands.push([start, last]);
  return bands;
}

function Tip({ active, payload, name, unit }) {
  const point = payload?.[0]?.payload;
  if (!active || !point || point.value === null) return null;
  return (
    <div className="chart-tip">
      <b>{point.value.toFixed(1)} {unit}</b>
      {name}, {formatDateTime(point.time)}
      {point.coolingOn !== undefined && <div>Cooling {point.coolingOn ? 'ON' : 'OFF'}</div>}
      <div><SourceTag source={point.source} /></div>
    </div>
  );
}

/**
 * Line graph of one measurement over time.
 * - state: result of usePolling for a list of readings
 * - limits: [{ value, label }] shown as dashed lines
 * - showCooling: shades the times when cooling was ON
 */
export default function HistoryChart({ state, valueKey, name, unit, color, limits = [], showCooling, empty }) {
  const [asTable, setAsTable] = useState(false);
  const { points, withGaps } = prepare(state.data || [], valueKey);
  const lines = limits.filter((l) => l.value !== null && l.value !== undefined);
  const values = [...points.map((p) => p.value), ...lines.map((l) => Number(l.value))];
  const ticks = values.length ? yTicks(values) : [0, 1];
  const longPeriod = points.length > 0 && points.at(-1).time - points[0].time > DAY;
  const sources = [...new Set(points.map((p) => p.source))].filter((s) => s !== 'HARDWARE');

  return (
    <DataState state={state} empty={empty || 'No readings in this period.'}>
      <div className="d-flex flex-wrap justify-content-between align-items-start gap-2 mb-1">
        <div className="chart-legend">
          <span><i style={{ background: color }} />{name}</span>
          {showCooling && <span><i className="area" style={{ background: 'var(--chart-cooling)' }} />Cooling ON</span>}
          {lines.length > 0 && <span><i className="dash" />Allowed limits</span>}
          {sources.map((s) => <SourceTag key={s} source={s} />)}
        </div>
        <Button size="sm" variant="light" onClick={() => setAsTable(!asTable)}>{asTable ? 'Show graph' : 'Show table'}</Button>
      </div>

      {asTable ? (
        <div className="chart-table">
          <Table size="sm">
            <thead><tr><th>Time</th><th>{name} ({unit})</th>{showCooling && <th>Cooling</th>}</tr></thead>
            <tbody>
              {[...points].reverse().map((p, i) => (
                <tr key={`${p.time}-${i}`}>
                  <td>{formatDateTime(p.time)}</td><td>{p.value.toFixed(1)}</td>
                  {showCooling && <td>{p.coolingOn ? 'ON' : 'OFF'}</td>}
                </tr>
              ))}
            </tbody>
          </Table>
        </div>
      ) : (
        <div className="chart-box" role="img" aria-label={`${name} graph. Use "Show table" to read the values.`}>
          <ResponsiveContainer>
            <LineChart data={withGaps} margin={{ top: 14, right: 12, bottom: 0, left: 0 }}>
              {showCooling && coolingBands(withGaps).map(([from, to]) => (
                <ReferenceArea key={from} x1={from} x2={to} fill="var(--chart-cooling)" fillOpacity={0.55} ifOverflow="hidden" />
              ))}
              <CartesianGrid vertical={false} stroke="#e6edf5" />
              <XAxis dataKey="time" type="number" scale="time" domain={['dataMin', 'dataMax']} tickLine={false}
                axisLine={{ stroke: '#cfdae7' }} tick={{ fill: '#54667d', fontSize: 12 }} minTickGap={48}
                tickFormatter={(t) => (longPeriod ? dayMonth.format(t) : formatTime(t))} />
              <YAxis domain={[ticks[0], ticks.at(-1)]} ticks={ticks} width={44} tickLine={false} axisLine={false}
                tick={{ fill: '#54667d', fontSize: 12 }} />
              <Tooltip content={<Tip name={name} unit={unit} />} cursor={{ stroke: '#8a9bb0' }} isAnimationActive={false} />
              {lines.map((l) => (
                <ReferenceLine key={l.label} y={Number(l.value)} stroke="#54667d" strokeWidth={1.5} strokeDasharray="6 4"
                  label={{ value: `${l.label} ${Number(l.value)} ${unit}`, position: l.below ? 'insideBottomRight' : 'insideTopRight', fill: '#54667d', fontSize: 12 }} />
              ))}
              <Line dataKey="value" stroke={color} strokeWidth={2} strokeLinecap="round" strokeLinejoin="round"
                dot={points.length === 1 ? { r: 4 } : false} activeDot={{ r: 5, stroke: '#fff', strokeWidth: 2 }}
                connectNulls={false} isAnimationActive={false} />
            </LineChart>
          </ResponsiveContainer>
        </div>
      )}
    </DataState>
  );
}
