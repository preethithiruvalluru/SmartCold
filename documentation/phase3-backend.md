# Phase 3: Backend (Spring Boot)

## 1. Objective

Build the server in the middle of the project. It logs users in, checks what each role may see, reads and writes MySQL, opens alerts and makes reports. The website, the ESP32 and the chatbot will all talk to it.

## 2. Requirements

| Needed | Status |
|---|---|
| Phase 2 database with sample data | Done |
| Password of the `smartcold_app` database account | You saved it in Phase 2 |
| Java 21 or newer, Maven | Already installed |
| Internet for the first build | Libraries go to your `.m2` folder |
| Postman desktop app and free account | Install from <https://www.postman.com/downloads/> |

Main libraries: Spring Boot 4.2.1 (web, JPA, security, validation), MySQL driver, OpenPDF 3.0.8, Lombok.

## 3. Folder structure

```
backend/
  pom.xml                      libraries and build settings
  run_backend.cmd              builds and starts the server
  postman/                     API tests for Postman
  src/main/resources/application.properties    settings
  src/main/java/com/smartcold/
    SmartColdApplication.java  starting point
    config/                    security setup, settings, demo passwords
    security/                  login token, "who may see what"
    entity/                    one class per database table
    repository/                database queries
    dto/                       data sent to and from the website
    service/                   the rules of the project
    controller/                the web addresses (REST APIs)
    exception/                 clean error messages
  src/test/java/...            unit tests
```

## 4. What each part does

A request passes through these parts in order:

**Security → Controller → DTO validation → Service → Repository → Entity → MySQL**, and the answer comes back the same way.

| Part | Purpose | Example |
|---|---|---|
| Entity | A Java class that matches one table | `Shipment` |
| Repository | Asks the database questions. Spring writes most of the SQL. | `AlertRepository` |
| DTO | The exact data sent or received. Keeps private fields, such as the password hash, inside the server. | `UserResponse` |
| Validation | Refuses wrong input before it is used | `@NotBlank`, `@DecimalMax("100")` |
| Service | The real work and rules | `AlertEngine` decides when to open an alert |
| Controller | Connects a web address to a service | `GET /api/shipments` |
| Exception handling | Turns every error into the same simple JSON | `GlobalExceptionHandler` |
| Security | Checks the login token and the role | `SecurityConfig`, `AccessService` |
| Database connection | Settings only. The password is never in a file. | `application.properties` |
| MQTT integration | Added in Phase 5: see `phase5-iot.md` | |

### Login

1. A new user registers. The account is **PENDING** and cannot log in.
2. An Admin gives it a role and makes it **ACTIVE**.
3. At login the server compares the password with its BCrypt hash and returns a signed **token** (JWT), valid for 2 hours.
4. Every later request carries the token. The role is read from the database each time, so disabling a user works immediately.

### Alert rules

| Alert | Opens when | Closes |
|---|---|---|
| HIGH / LOW_TEMPERATURE | Outside the unit's limits | By itself, when back inside |
| SHIPMENT_VIOLATION | Outside the **product's** limits | Only when a person resolves it, because the goods must be checked |
| ABNORMAL_HUMIDITY | Outside the unit's humidity range | By itself |
| DOOR_OPEN | Open longer than the unit's limit (default 120 s) | By itself |
| COOLING_FAILURE | Cooling ON and still too warm after the recovery time (default 600 s) | By itself |
| SENSOR_FAILURE | No value, or the DS18B20 error values -127 and 85 | By itself |
| POWER_FAILURE | Device reports no mains power | By itself |
| DEVICE_OFFLINE | No message for 60 s | At the next message |

There is one open alert per problem. New readings update it and keep the worst value.

## 5. Complete code

All files are in the `backend` folder. Read them in this order: `entity/Shipment` → `repository/ShipmentRepository` → `dto/ShipmentDtos` → `service/ShipmentService` → `controller/ShipmentController`. The other topics follow the same pattern.

## 6. Installation

Install Postman and sign in with a free account (needed to import a collection). Nothing else is needed.

## 7. Run it

1. Double-click `backend\run_backend.cmd`.
2. Type the `smartcold_app` database password. Nothing appears while you type; that is normal.
3. The first time, choose a password for the four demo users and type it twice. Do not reuse a password from another website.
4. Leave the window open. Stop the server with **Ctrl+C**.

Optional settings, as environment variables:

| Name | Purpose |
|---|---|
| `SMARTCOLD_DB_PASSWORD` | Skips the database password question |
| `SMARTCOLD_JWT_SECRET` | 32 or more characters. Without it, everyone must log in again after a restart |
| `SMARTCOLD_PORT` | Default 8081. Port 8080 is used by Oracle on this laptop |
| `SMARTCOLD_TIME_ZONE` | Time zone for reports, default `Asia/Kolkata` |

## 8. Expected output

Near the end of the text in the window:

```
Tomcat started on port 8081 (http) with context path '/'
Started SmartColdApplication in 10 seconds
Password set for 4 demo users
```

Harmless while developing: the warning `SMARTCOLD_JWT_SECRET is not set`, and the `sun.misc.Unsafe` warnings during the build.

Open <http://127.0.0.1:8081/api/health> in a browser. You should see `"database":"UP"`.

## 9. Test with Postman

1. In Postman choose **Import** and select `backend\postman\SmartCold.postman_collection.json`.
2. Open the **SmartCold API** collection, then its **Variables** tab. Type your demo password as `demoPassword` and save.
3. Select the collection, click **Run**, then **Start run**.

Expected: 48 requests and **73 passed, 0 failed**. (Folder 7 belongs to Phases 6 and 7 and needs `ml-model\run_ml.cmd`.) You can also open one request, click **Send** and read the answer.

Folder 5 imitates a device: normal → too hot (alert opens) → cool again (alert closes) → sensor broken → repaired. This data is stored as `SIMULATED`.

The run adds a few test rows (one product, one pending user, some readings). To remove them, stop the backend and rebuild the database with the reset steps in [phase2-database.md](phase2-database.md). The backend then asks for a new demo password.

**Demo logins** (all use the password you chose):

| Email | Role |
|---|---|
| admin@smartcold.example | Admin |
| warehouse@smartcold.example | Warehouse Manager |
| transport@smartcold.example | Transport Manager |
| newuser@smartcold.example | Pending, cannot log in yet |

Unit tests, without a database: run `mvn test` in the `backend` folder. Expected: 43 tests, 0 failures.

All addresses are listed in [api_documentation.md](api_documentation.md).

## 10. If something goes wrong

| Message | What to do |
|---|---|
| `Access denied for user 'smartcold_app'` | Wrong database password. If it is lost, see the table in phase2-database.md |
| `Communications link failure` | MySQL is not running. Start **MySQL80** in Windows Services |
| `Port 8081 was already in use` | The backend is already running in another window. Stop it with Ctrl+C |
| `Unknown database 'smartcold'` or `Schema validation` | Finish Phase 2 first |
| `Demo users still have no password` | Restart and choose one with 8 or more characters |
| Postman shows 401 | Run folder 1 again. The token has expired or the server restarted |
| Forgot the demo password | An Admin can reset others (`PUT /api/users/{id}/password`). If the Admin password is lost, run in Workbench: `UPDATE smartcold.users SET password_hash='NOT_SET' WHERE id=1;` and restart |
| An editor cannot open some Java files | Windows limits file paths to 260 characters and this workspace folder is very deep. Building and running still work |

## 11. Not included yet

| Feature | Phase |
|---|---|
| Sending settings and manual ON/OFF to the ESP32, MQTT, email for alerts | 5 |
| Real spoilage predictions and predictive maintenance (current predictions are sample rows) | 6 |
| Chatbot API | 7 |
| Limit on repeated wrong logins, HTTPS | 8 |

Since Phase 5, the device receives a change of AUTO/MANUAL at once.

## 12. Viva questions

- **Why a DTO and not the entity?** To control what leaves the server and to validate what enters.
- **Why JWT?** The server does not need to remember sessions. The signature shows the token was not changed.
- **Why BCrypt?** It is slow and salted, so stolen hashes are hard to guess.
- **How do you stop a manager seeing other units?** Every service asks `AccessService` which units the user is assigned to. Hiding buttons in the website would not be enough.
- **What if a device sends the same message twice?** The message ID is checked, so the second copy is ignored.
- **What if the device was offline?** Late readings are saved with their original time. They can record a shipment violation but do not change the live status.
- **Why does a shipment violation stay open?** The temperature recovered, but the goods may already be damaged.
