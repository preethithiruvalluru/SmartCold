# Phase 4: Frontend (React)

## 1. Objective

Build the website. Every page reads and saves real rows in your MySQL database through the Spring Boot backend from Phase 3.

## 2. Requirements

| Needed | Status |
|---|---|
| Phase 3 backend | Done. It was changed in this phase, so stop it and start it again (section 7) |
| Node.js 22.12 or newer | Already installed (24.14) |
| React libraries | Already downloaded into `frontend\node_modules` |
| Internet | Only for the map pictures from OpenStreetMap |

Main libraries: React 19, Vite 8, React Router 8, React-Bootstrap 2 with Bootstrap 5, Recharts 3 (graphs), Leaflet 1.9 (map).

## 3. Folder structure

```
frontend/
  run_frontend.cmd          starts the website
  package.json              list of libraries
  vite.config.js            port 5173, and passes /api to the backend
  index.html                the single HTML page
  src/
    main.jsx                starting point
    App.jsx                 which address shows which page
    styles.css              colours and layout
    services/               no pictures, only work
      api.js                every request to the backend
      auth.jsx              who is logged in
      usePolling.js         loads data again every few seconds
      format.js             dates, units and names as text
    components/             parts used on several pages
      Layout.jsx            sidebar and header
      ui.jsx                cards, status labels, loading and error messages
      HistoryChart.jsx      temperature and humidity graph
      ShipmentMap.jsx       GPS map
      FormDialog.jsx        every pop-up form
      ...
    pages/                  one file for each page
```

## 4. How it works

**Page → `usePolling` or `api` → Vite (port 5173) → Spring Boot (port 8081) → MySQL**, and the answer comes back the same way.

| Idea | Meaning | Look at |
|---|---|---|
| Component | A function that returns HTML. Small ones are combined into pages. | `UnitCard.jsx` |
| Props | Values given to a component | `<UnitCard status={u} />` |
| State | Values a page remembers. When state changes, React draws the page again. | `useState` in `Alerts.jsx` |
| Effect | Work outside drawing, such as loading data | `useEffect` in `usePolling.js` |
| Route | Connects an address such as `/alerts` to a page | `App.jsx` |

### Pages

| Page | What it does | Who can change things |
|---|---|---|
| Login, Register | New accounts wait for an Admin | Everyone |
| Dashboard | Totals, graph, alerts, map and risk summary | Read only |
| Live monitoring | Every unit with its limits, and temperature and humidity graphs | Read only |
| Temperature control | Cooling status, mode, settings, recovery graph and cooling history | Admin; Warehouse Manager changes the mode |
| Shipments | List, add, edit, status, temperature of one shipment | Admin, Warehouse Manager; Transport Manager changes the status |
| GPS tracking | Latest positions and the route | Read only |
| Spoilage risk | Predictions with reasons (Phase 6) | Everyone can start a new check |
| Alerts | Filter and mark as resolved | Everyone, for their own units |
| Reports | Seven reports, with PDF and CSV download | Everyone, for their own data |
| Devices | Online or offline, sensors, test reading | Admin |
| Product limits, Users | Limits; approve users and choose what they see | Admin only |
| AI chatbot | Questions and answers with live data (Phase 7) | Everyone, for their own data |

### Login and safety

- After login the token is kept in `sessionStorage`. It is forgotten when you close the browser tab.
- The menu hides pages you may not use. That is only for convenience: **the backend checks the role on every request.**
- Colours always come with an icon and a word. Green is normal, orange is a warning, red is critical.
- Data that is not from real hardware is marked **Sample data** or **Simulated data**.

### Changes in the backend

| Change | Why |
|---|---|
| New `GET /api/shipments/locations` | The map gets all positions in one request |
| Warehouse Managers can add and edit shipments in their own units | Your project description says they manage shipments |
| `points` on history addresses | A 30-day graph gets about 400 real readings, including every peak, and not hundreds of thousands |
| `limit` on the GPS address | Long routes stay fast |

The database tables did not change.

## 5. Complete code

All files are in the `frontend\src` folder. Read them in this order: `main.jsx` → `App.jsx` → `services/api.js` → `services/usePolling.js` → `pages/Alerts.jsx` → `components/AlertItem.jsx`. The other pages follow the same pattern.

## 6. Installation

Nothing to install on this laptop. On another computer, `run_frontend.cmd` downloads the libraries the first time.

## 7. Run it

You need two windows, and both must stay open.

1. If the backend is running, stop it with **Ctrl+C**. Then double-click `backend\run_backend.cmd`. It builds the changed backend. Type the database password as before.
2. Double-click `frontend\run_frontend.cmd`. Your browser opens <http://localhost:5173>.
3. Log in as `admin@smartcold.example` with the demo password you chose in Phase 3.

## 8. Expected output

The second window shows:

```
VITE v8.4.5  ready in ... ms
Local:   http://localhost:5173/
```

The dashboard shows 5 shipments and 5 storage units, or more if you ran the Postman tests. **All devices are offline at first. This is correct:** the sample data is old and nothing is sending new readings yet.

If a graph is empty, the sample readings are older than 24 hours. Choose **Last 7 days** or **Last 30 days**.

## 9. Test it

**A. Live data (Admin)**

1. Open **Devices**. In the row SIM-001 click **Send test reading**.
2. Type temperature `9.4`, humidity `47`, tick **Cooling is ON**, and click **Send**.
3. Open **Live monitoring**. The vaccine cold room is red with "Temperature above the limit", and its device is online.
4. Open **Alerts**. There are two new alerts: high temperature and shipment violation.
5. Send another reading with temperature `5`. Within 5 seconds the high temperature alert closes by itself. The shipment violation stays until you click **Mark as resolved**, because a person must check the goods.
6. Wait about a minute. The device goes offline and a warning opens.

**B. Roles**

1. Log out, then register a new person. Try to log in: the account must wait for approval.
2. Log in as Admin and open **Users**. Click **Review**, choose Warehouse Manager and Active.
3. Click **Units and shipments** and tick one unit.
4. Log in as the new person. Only that unit is visible, and Users and Product limits are not in the menu.
5. Log in as `transport@smartcold.example`. Only the truck and its shipments are visible. On **GPS tracking**, click **Show route**.

**C. Other checks**

| Do this | Expected |
|---|---|
| Add a shipment with the ID `SHP-1001` | "A shipment with this code already exists" |
| Reports: One shipment, SHP-1002, then PDF | A PDF is downloaded |
| Stop the backend with Ctrl+C while the dashboard is open | A message says the backend cannot be reached, and the last data stays |
| Make the browser window narrow | The menu becomes a button |

## 10. If something goes wrong

| Problem | What to do |
|---|---|
| "Cannot reach the backend" | Start `backend\run_backend.cmd` and wait for "Started SmartColdApplication" |
| "Not found" on the map, or managers cannot add shipments | The old backend is still running. Stop it and start `run_backend.cmd` again |
| Port 5173 is already in use | The website is already running in another window |
| "Your login has ended" | Normal after 2 hours or after a backend restart. Log in again |
| The map is grey | No internet. The rest of the website still works |
| A page is empty or shows old code after you edit a file | Stop the website with Ctrl+C and start it again |
| Any other problem | Press **F12**, open **Console**, and read the red message |

## 11. Added in later phases

| Feature | Guide |
|---|---|
| Sensor data, simulator, manual cooling ON/OFF, email alerts | [phase5-iot.md](phase5-iot.md) |
| Spoilage predictions | [phase6-ml.md](phase6-ml.md) |
| Chatbot | [phase7-chatbot.md](phase7-chatbot.md) |
| Website online, HTTPS | [phase8-deployment.md](phase8-deployment.md) |

## 12. Viva questions

- **Why React?** The page is built from reusable components, and only the parts that changed are drawn again.
- **How is the page live without refreshing?** `usePolling` asks the backend again every 5 seconds. It is simple and enough here, because devices report every few seconds.
- **Why is the token not in the address?** Addresses are saved in history and logs. The token is sent in the `Authorization` header.
- **Can a user open an Admin page by typing its address?** No. The route does not exist for them, and the backend would answer 403 anyway.
- **Why does the line in a graph break?** No readings arrived at that time. Joining the points would show measurements that do not exist.
- **What is Vite?** The tool that runs the website while you develop and builds the final files for Phase 8.
- **How do you prevent script attacks (XSS)?** React shows text as text, never as HTML.
