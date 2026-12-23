import { useEffect } from 'react';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import { MapContainer, Marker, Polyline, Popup, TileLayer, useMap } from 'react-leaflet';
import { SourceTag } from './ui.jsx';
import { timeAgo } from '../services/format.js';

const svg = (path) => `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="${path}"/></svg>`;
const TRUCK = svg('M3 6h11v10H3zM14 10h4l3 3v3h-7M7.5 19a1.8 1.8 0 1 0 0-3.6 1.8 1.8 0 0 0 0 3.6zM17 19a1.8 1.8 0 1 0 0-3.6 1.8 1.8 0 0 0 0 3.6z');
const WARNING = svg('M12 4 2.5 20h19zM12 10v4.5M12 17.5h.01');
const FLAG = svg('M6 21V4h12l-3 4 3 4H6');
const icon = (html, className, size) =>
  L.divIcon({ html: `<div class="pin ${className}">${html}</div>`, className: '', iconSize: [size, size], iconAnchor: [size / 2, size / 2] });
const ICONS = {
  normal: icon(TRUCK, '', 34), violation: icon(WARNING, 'violation', 34), goal: icon(FLAG, 'goal', 26),
};

const INDIA = [20.6, 79];

/** Moves the map to show everything, but only when the shown shipments change. The user can then zoom freely. */
function FitTo({ points, watch }) {
  const map = useMap();
  useEffect(() => {
    if (points.length === 1) map.setView(points[0], 12);
    else if (points.length > 1) map.fitBounds(points, { padding: [40, 40], maxZoom: 13 });
    // `points` changes on every refresh, so only `watch` decides when to move
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [map, watch]);
  return null;
}

/**
 * - locations: result of GET /api/shipments/locations
 * - route: GPS points of one shipment, oldest first (optional)
 */
export default function ShipmentMap({ locations, route = [], small }) {
  const placed = locations.filter((s) => s.latitude !== null);
  const line = route.map((p) => [Number(p.latitude), Number(p.longitude)]);
  const goals = placed.filter((s) => s.destinationLat !== null && s.destinationLng !== null);
  const points = [
    ...placed.map((s) => [Number(s.latitude), Number(s.longitude)]),
    ...goals.map((s) => [Number(s.destinationLat), Number(s.destinationLng)]),
    ...line,
  ];
  const watch = `${placed.map((s) => s.shipmentId).join()}|${line.length > 0}`;

  return (
    <MapContainer center={INDIA} zoom={5} className={`map ${small ? 'small' : ''}`} scrollWheelZoom={!small}>
      <TileLayer url="https://tile.openstreetmap.org/{z}/{x}/{y}.png" maxZoom={19}
        attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors' />
      <FitTo points={points} watch={watch} />
      {line.length > 1 && <Polyline positions={line} pathOptions={{ color: '#1862b5', weight: 4 }} />}
      {goals.map((s) => (
        <Marker key={`goal-${s.shipmentId}`} position={[Number(s.destinationLat), Number(s.destinationLng)]} icon={ICONS.goal}
          title={`Destination of ${s.shipmentCode}`}>
          <Popup>Destination of {s.shipmentCode}: {s.destination}</Popup>
        </Marker>
      ))}
      {placed.map((s) => (
        <Marker key={s.shipmentId} position={[Number(s.latitude), Number(s.longitude)]} zIndexOffset={1000}
          icon={s.temperatureViolation ? ICONS.violation : ICONS.normal} title={s.shipmentCode}>
          <Popup>
            <strong>{s.shipmentCode}</strong> ({s.productName})<br />
            {s.temperatureViolation ? 'Temperature violation' : 'No temperature violation'}<br />
            {s.speedKmph !== null && <>{Number(s.speedKmph).toFixed(0)} km/h, </>}{timeAgo(s.recordedAt)}<br />
            <SourceTag source={s.source} />
          </Popup>
        </Marker>
      ))}
    </MapContainer>
  );
}
