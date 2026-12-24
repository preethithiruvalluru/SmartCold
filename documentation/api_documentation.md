# SmartCold API

Base address: `http://127.0.0.1:8081`. Data is JSON, and times are UTC, such as `2026-12-23T16:30:00Z`.

Every request except the three marked "no login" needs the header `Authorization: Bearer <token>`.

**Assigned** means Admins see everything, and managers see only the units and shipments assigned to them.

## Login

| Method and address | Who | Purpose |
|---|---|---|
| GET `/api/live` | no login | Only says that the server runs. Render uses it |
| GET `/api/health` | no login | Do the server, the database, MQTT and the prediction service work? `mqtt` is `OFF`, `CONNECTED` or `DISCONNECTED`. `predictions` is `UP`, `DOWN` or `UNKNOWN`. Status 503 when the database is down |
| POST `/api/auth/register` | no login | Create a PENDING account: `fullName`, `email`, `password` |
| POST `/api/auth/login` | no login | Send `email`, `password`; receive `token`. After 10 wrong passwords: 429 for 15 minutes |
| GET `/api/auth/me` | any role | Who am I? |
| PUT `/api/auth/password` | any role | Change my password: `currentPassword`, `newPassword` |

## Users (Admin)

| Method and address | Purpose |
|---|---|
| GET `/api/users`, GET `/api/users/{id}` | List, or one user with assignments |
| PUT `/api/users/{id}` | Approve, change role or disable: `fullName`, `role`, `status` |
| PUT `/api/users/{id}/assignments` | Replace assignments: `storageUnitIds`, `shipmentIds` |
| PUT `/api/users/{id}/password` | Reset a password: `newPassword` |

## Products

| Method and address | Who | Purpose |
|---|---|---|
| GET `/api/products`, GET `/api/products/{id}` | any role | Products and their limits |
| POST `/api/products`, PUT `/api/products/{id}` | Admin | Add or change. `limitSource` is required |
| DELETE `/api/products/{id}` | Admin | Switch off (old shipments still need the record) |

## Storage units, temperature, humidity and cooling

| Method and address | Who | Purpose |
|---|---|---|
| GET `/api/storage-units`, GET `/api/storage-units/{id}` | assigned | Live status: `level`, `reasons`, temperature, humidity, cooling, door, power |
| POST `/api/storage-units`, PUT `/api/storage-units/{id}` | Admin | Add or change limits and control settings |
| PUT `/api/storage-units/{id}/control-mode` | Admin, assigned Warehouse Manager | `mode`: `AUTO` or `MANUAL` |
| POST `/api/storage-units/{id}/cooling-command` | Admin, assigned Warehouse Manager | `action`: `ON` or `OFF`. Works in manual mode only. The device decides and answers: `accepted` and `message` |
| GET `/api/storage-units/{id}/temperature` | assigned | History for graphs |
| GET `/api/storage-units/{id}/humidity` | assigned | History |
| GET `/api/storage-units/{id}/cooling-logs` | assigned | Cooling ON/OFF history |
| GET `/api/storage-units/maintenance` | assigned | Health of the cooling units: `state` (`LEARNING`, `GOOD`, `CHECK`) and `findings` |

History addresses accept `from`, `to` (default: last 24 hours) and `limit`. For long periods, temperature and humidity also accept `points` (50 to 2000): the answer then holds about that many real readings, with the lowest and highest of each time slice.

`level` is `NORMAL` (green), `WARNING` (orange), `CRITICAL` (red) or `NO_DATA`. Always show `connectivity` and `lastReadingAt` next to it, because the colour describes the **last** reading.

## Shipments, GPS and predictions

| Method and address | Who | Purpose |
|---|---|---|
| GET `/api/shipments`, GET `/api/shipments/{id}` | assigned | List (filter with `?status=`) or one |
| POST `/api/shipments`, PUT `/api/shipments/{id}` | Admin, Warehouse Manager for assigned units | Add or change |
| PUT `/api/shipments/{id}/status` | assigned | `IN_TRANSIT`, `IN_STORAGE`, `DELIVERED` or `CANCELLED` |
| GET `/api/shipments/{id}/temperature` | assigned | Temperature during this shipment |
| GET `/api/shipments/{id}/gps` | assigned | Route, the newest 1000 positions (change with `limit`) |
| GET `/api/shipments/locations` | assigned | Latest position of each active shipment, and `temperatureViolation` |
| GET `/api/shipments/{id}/predictions` | assigned | The newest 50 spoilage risks, with `demo`, `disclaimer` and `details` (reasons) |
| POST `/api/shipments/{id}/predictions` | assigned | Calculate the risk now. 409: not active or no readings. 503: prediction service is stopped |
| GET `/api/predictions/model` | any role | How the model was trained and tested |

A shipment cannot start if its unit already holds one, or if the unit's cooling settings do not suit the product.

## Devices

| Method and address | Who | Purpose |
|---|---|---|
| GET `/api/devices` | assigned | Devices, sensors, connectivity |
| POST `/api/devices`, PUT `/api/devices/{id}` | Admin | Register or change |
| PUT `/api/sensors/{id}/status` | Admin | `OK`, `FAULT` or `DISABLED` |
| POST `/api/telemetry` | Admin | Test message without hardware. Always stored as `SIMULATED` |

## Alerts, dashboard and reports

| Method and address | Who | Purpose |
|---|---|---|
| GET `/api/alerts` | assigned | Filter with `status`, `severity`, `limit` |
| PUT `/api/alerts/{id}/resolve` | assigned | Mark as resolved |
| GET `/api/dashboard` | assigned | All dashboard numbers in one answer |
| GET `/api/reports/{type}` | assigned | `daily`, `weekly`, `shipment`, `violations`, `cooling`, `humidity`, `ai-risk` |

Reports accept `format=json`, `csv` or `pdf`, dates such as `from=2026-12-01&to=2026-12-07`, and `shipmentId` for `shipment`.

## Errors

```json
{ "timestamp": "...", "status": 400, "message": "Please check the values sent",
  "fieldErrors": { "email": "must be a well-formed email address" } }
```

| Status | Meaning |
|---|---|
| 400 | Wrong input |
| 401 | Not logged in, or the login expired |
| 403 | Logged in, but not allowed |
| 404 | Not found |
| 409 | Conflicts with existing data |
| 429 | Too many wrong passwords or too many chatbot questions |
| 503 | The database or the prediction service does not answer |
| 500 | Unexpected error; see the backend window |

## Chatbot

| Method and address | Who | Purpose |
|---|---|---|
| GET `/api/chat/status` | any role | `state`: `READY`, `NO_KEY` or `UNKNOWN`, and the `model` |
| GET `/api/chat` | any role | My last conversation |
| POST `/api/chat` | any role | Ask: `message` (up to 1000 characters), `mode` (`GENERAL`, `MONITORING`, `EMERGENCY`), optional `conversationId` |
| DELETE `/api/chat/{conversationId}` | any role | Delete my conversation |

The answer has `reply`, `conversationId` and `fromAi`. When `fromAi` is `false`, `notice` gives the reason and `reply` is a plain list of live values.

The chatbot has only read-only access. No address of the chatbot changes a setting or switches the cooling.
