# SmartCold: Phase 2, Database

## Objective

Create the MySQL database, its 15 tables and sample data, and prove that an application can connect to it.

## Requirements

- MySQL Server 8.0.16 or newer, running (you have 8.0.44)
- Your MySQL **root** password
- Java 11 or newer and MySQL Connector/J (both already on your laptop)

Nothing needs to be installed.

## Folder structure

```
SmartCold/database/
├── schema.sql              creates the database and tables
├── sample_data.sql         loads made-up test data
├── verify.sql              shows what is in the database
├── run_all.sql             runs the three files above
├── setup_database.cmd      step 1: double-click this
├── app_user.sql            account for the application
├── create_app_user.cmd     step 2: creates that account
├── TestConnection.java     Java connection check
├── test_connection.cmd     step 3: runs the check
├── test_rules.sql          tries to save bad data
├── test_rules.cmd          optional: runs those tests
└── reset_database.sql      deletes everything (development only)
```

## The tables in simple words

![Table relationships](diagrams/database.svg)

| Table | What one row means |
|---|---|
| `users` | A person who can log in |
| `products` | A product type and its allowed temperature and humidity |
| `storage_units` | A cold room, truck or box, with its current cooling settings |
| `devices` | One ESP32 board (real or simulated) |
| `sensors` | One sensor on a device |
| `shipments` | A batch of a product in a storage unit |
| `user_assignments` | "This manager looks after this unit or shipment" |
| `temperature_readings` | One temperature measurement |
| `humidity_readings` | One humidity measurement |
| `gps_locations` | One position of a truck |
| `cooling_logs` | Cooling switched ON or OFF, and why |
| `alerts` | A problem, open or resolved |
| `device_status` | The latest state of a device |
| `spoilage_predictions` | A risk result for a shipment |
| `chat_history` | One chatbot message |

**Three words to know.** A *primary key* (PK) is the unique number of a row. A *foreign key* (FK) points to a row in another table, so a reading cannot belong to a shipment that does not exist. An *index* works like a book's index: it finds "readings of this unit for today" without reading every row.

### Rules the database enforces by itself

| Rule | Why it matters |
|---|---|
| Temperatures of -127 or 85 and above are rejected | These are DS18B20 error values, not real temperatures |
| The same message cannot be saved twice | Offline readings can be uploaded again safely |
| One active shipment per storage unit | Each reading belongs to exactly one shipment |
| One open alert per problem | No flood of repeated alerts and emails |
| Cooling ON/OFF points must be inside the limits, with a gap | Blocks unsafe control settings |
| An active user must have a role | New accounts wait for approval |

Times are stored in **UTC**. The website will convert them to your local time.

## Steps

Run these from the `database` folder. Each window waits for a key press before closing.

**Step 1: create the database.** Double-click `setup_database.cmd` and type your MySQL root password. Nothing appears while you type; that is normal.

**Step 2: create the application account.** Double-click `create_app_user.cmd`. Copy the **generated password** and keep it somewhere private. You need it in step 3 and in Phase 3.

**Step 3: test the connection.** Double-click `test_connection.cmd` and enter the password from step 2.

### Using MySQL Workbench instead

Open your local connection, then use **File → Open SQL Script** and the lightning button for `schema.sql`, `sample_data.sql`, `verify.sql` and `app_user.sql`, in that order. To draw a detailed diagram for your report, press `Ctrl+R` (Database → Reverse Engineer) and pick `smartcold`.

## Expected output

Step 1 ends like this (from a test run; `rows_found` should match exactly):

| Table | Rows | Table | Rows |
|---|---|---|---|
| users | 4 | temperature_readings | 292 |
| products | 5 | humidity_readings | 292 |
| storage_units | 5 | gps_locations | 73 |
| devices | 5 | cooling_logs | 69 |
| sensors | 16 | alerts | 3 |
| shipments | 5 | device_status | 5 |
| user_assignments | 5 | spoilage_predictions | 2 |
| | | chat_history | 2 |

```
B. Latest temperature in each unit
CR-VAC-01     4.50   NORMAL    cooling OFF
TRK-01        4.50   CRITICAL  cooling ON
RIPE-01      13.20   NORMAL    cooling OFF
FRZ-01      -23.00   NORMAL    cooling OFF

D. Open alerts
CRITICAL  HIGH_TEMPERATURE   TRK-01
WARNING   ABNORMAL_HUMIDITY  RIPE-01

Setup finished.
```

The truck is critical **on purpose**, so later screens have an alert to show.

Step 3 ends like this:

```
Connected to MySQL 8.0.44
Tables found: 15
Latest temperature per unit:
  ...
CONNECTION OK
```

## Testing procedure

| Test | What to do | Pass if |
|---|---|---|
| 1. Data loaded | Step 1 | Row counts match the table above |
| 2. Safe to repeat | Run step 1 again | "The database already has data. Nothing was changed." |
| 3. Bad data rejected | Double-click `test_rules.cmd` | All 7 tests show an ERROR, then "Finished" |
| 4. Application can connect | Step 3 | `CONNECTION OK` |

## If something goes wrong

| Message | Fix |
|---|---|
| `Access denied for user 'root'` | Wrong password; try again |
| `Can't connect to MySQL server` | Start the **MySQL80** service (Windows key → Services) |
| `'mysql' is not recognized` | Use the Workbench method above |
| `The database already has data` | Normal on a second run. To start over, see below |
| Lost the application password | Run in Workbench: `ALTER USER 'smartcold_app'@'localhost' IDENTIFIED BY RANDOM PASSWORD;` and copy the new one |

**Start over (permanently deletes all SmartCold data):** run `reset_database.sql` in Workbench, then do step 1 again. The application account and its password stay.

## About the sample data

- All readings are tagged `SAMPLE`. They cover the 6 hours before you ran step 1.
- The two predictions are placeholders, not model results.
- Sample users cannot log in yet; Phase 3 sets their passwords.
- Temperature limits are demonstration settings. Sources: [CDC vaccine storage](https://www.cdc.gov/vaccines/pubs/pinkbook/vac-storage.html), [UC Davis bananas](https://postharvest.ucdavis.edu/node/5201), Codex codes for frozen food (CXC 8-1976) and fish (CXC 52-2003). The milk value and all lower limits marked "demo choice" in `products.limit_source` need checking before any real use.

## Viva questions

1. **Why does a reading store both the unit and the shipment?** To show a shipment's history quickly, even after the unit holds something else.
2. **How do you avoid duplicate readings after an internet failure?** Each message has an ID, and the database accepts each ID once per sensor.
3. **Why a separate application account?** If the application is attacked, it still cannot delete tables.
4. **Why index unit and time together?** Graphs always ask for one unit over a time range.
