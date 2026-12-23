import FormDialog from './FormDialog.jsx';
import { UNIT_TYPES } from '../services/format.js';

const number = (name, label, unit, extra) => ({ name, label, unit, type: 'number', ...extra });
const seconds = (name, label, help) => number(name, label, 'seconds', { step: 1, min: 0, required: true, help });

const FIELDS = [
  { name: 'code', label: 'Code', required: true, maxLength: 30, help: 'Short and unique, for example CR-VAC-02' },
  { name: 'name', label: 'Name', required: true, maxLength: 100 },
  { name: 'unitType', label: 'Type', required: true, options: Object.entries(UNIT_TYPES).map(([value, label]) => ({ value, label })) },
  { name: 'locationText', label: 'Location', maxLength: 200 },
  number('minTempC', 'Lowest allowed temperature', '°C', { required: true }),
  number('maxTempC', 'Highest allowed temperature', '°C', { required: true }),
  number('targetTempC', 'Target temperature', '°C', { required: true }),
  number('warningMarginC', 'Warning margin', '°C', { required: true, min: 0, help: 'Orange when the reading is this close to a limit' }),
  number('coolOnTempC', 'Cooling switches ON at', '°C', { required: true }),
  number('coolOffTempC', 'Cooling switches OFF at', '°C', { required: true }),
  number('minHumidityPct', 'Lowest humidity', '%', { min: 0, max: 100, help: 'Leave empty if it does not matter' }),
  number('maxHumidityPct', 'Highest humidity', '%', { min: 0, max: 100, help: 'Leave empty if it does not matter' }),
  seconds('minOnSeconds', 'Shortest ON time', 'Protects the compressor'),
  seconds('minOffSeconds', 'Shortest OFF time', 'Protects the compressor'),
  seconds('recoveryTimeoutSeconds', 'Cooling failure alert after', 'When cooling is ON but the temperature does not recover'),
  seconds('doorOpenAlertSeconds', 'Door alert after', 'How long the door may stay open'),
  { name: 'active', label: 'In use', type: 'checkbox', wide: true },
];

const NEW_UNIT = { warningMarginC: 0.5, minOnSeconds: 60, minOffSeconds: 180, recoveryTimeoutSeconds: 900, doorOpenAlertSeconds: 120, active: true };

/** Settings of one storage unit. Without `unit` it creates a new one. The backend checks every number. */
export default function UnitForm({ show, unit, onSave, onClose }) {
  return (
    <FormDialog show={show} size="lg" title={unit ? `Settings: ${unit.name}` : 'Add storage unit'} action="Save"
      fields={FIELDS} initial={unit || NEW_UNIT} onSubmit={onSave} onClose={onClose}>
      {!unit && <p className="text-secondary">Enter the temperature limits from the product label or your quality team. The timing values are starting points.</p>}
    </FormDialog>
  );
}
