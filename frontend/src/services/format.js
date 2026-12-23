// Turns raw values into text for people. Times are shown in the time zone of the computer.

const dateTime = new Intl.DateTimeFormat('en-IN', {
  day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit', hour12: true,
});
const timeOnly = new Intl.DateTimeFormat('en-IN', { hour: 'numeric', minute: '2-digit', hour12: true });

export const formatDateTime = (value) => (value ? dateTime.format(new Date(value)) : '–');
export const formatTime = (value) => (value ? timeOnly.format(new Date(value)) : '–');

export function timeAgo(value) {
  if (!value) return 'never';
  const seconds = Math.max(0, Math.round((Date.now() - new Date(value)) / 1000));
  if (seconds < 5) return 'just now';
  if (seconds < 60) return `${seconds} s ago`;
  if (seconds < 3600) return `${Math.floor(seconds / 60)} min ago`;
  if (seconds < 86400) return `${Math.floor(seconds / 3600)} h ago`;
  return `${Math.floor(seconds / 86400)} d ago`;
}

export function duration(seconds) {
  if (seconds < 60) return `${Math.round(seconds)} s`;
  const minutes = Math.round(seconds / 60);
  return minutes < 60 ? `${minutes} min` : `${Math.floor(minutes / 60)} h ${minutes % 60} min`;
}

const trim = (value, digits) => String(Number(Number(value).toFixed(digits)));
export const celsius = (value) => (value === null || value === undefined ? '–' : `${Number(value).toFixed(1)} °C`);
export const percent = (value) => (value === null || value === undefined ? '–' : `${Number(value).toFixed(0)}%`);
export const range = (min, max, unit = '°C') => {
  if (min == null && max == null) return 'Not checked';
  if (min == null) return `Up to ${trim(max, 2)} ${unit}`;
  if (max == null) return `From ${trim(min, 2)} ${unit}`;
  return `${trim(min, 2)} to ${trim(max, 2)} ${unit}`;
};

/** HIGH_TEMPERATURE becomes "High temperature". */
export function label(value) {
  if (!value) return '–';
  const text = String(value).replaceAll('_', ' ').toLowerCase();
  return text.charAt(0).toUpperCase() + text.slice(1);
}

/** Reasons that devices send for switching the cooling. */
const COOLING_REASONS = {
  ABOVE_ON_THRESHOLD: 'Too warm: reached the ON temperature', BELOW_OFF_THRESHOLD: 'Cold enough: reached the OFF temperature',
  TOO_COLD: 'Safety: reached the lowest limit',
  THERMOSTAT: 'Switched by the thermostat', MANUAL: 'Switched by hand', SENSOR_FAILURE_CYCLE: 'Safe mode: the temperature sensor failed',
};
export const coolingReason = (value) => COOLING_REASONS[value] || value || '–';

export const ROLE_NAMES = {
  ADMIN: 'Admin', WAREHOUSE_MANAGER: 'Warehouse Manager', TRANSPORT_MANAGER: 'Transport Manager',
};
export const CATEGORY_NAMES = {
  VACCINE_MEDICINE: 'Vaccines and medicines', DAIRY: 'Milk and dairy', FRUIT_VEGETABLE: 'Fruit and vegetables',
  FISH_MEAT: 'Fish and meat', FROZEN: 'Frozen food',
};
export const UNIT_TYPES = { COLD_ROOM: 'Cold room', VEHICLE: 'Vehicle', BOX: 'Box' };
