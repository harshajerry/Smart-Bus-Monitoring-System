# Smart Bus Monitoring System - passenger counting and live tracking
**Java full stack:** React.js + Spring Boot (Java 17) REST API + MySQL (Flyway migrations) + WebSocket (STOMP), Maven and npm.

```
├── backend-java/   Spring Boot backend (controllers, services, JPA, security, WebSocket) + src/main/resources/db/migration (MySQL schema)
├── frontend/       React app: admin dashboard, camera counter, activity log, history, fleet management, passenger page (/passenger)
└── docs/           API.md, GPS_SETUP.md, TESTING.md (manual hardware tests), ARCHITECTURE.md, mysql-setup.sql
```
No Python is used anywhere. The earlier Python backend and Python edge app were removed, and so was the browser "demo mode" with made-up data: every number on screen comes from the backend and MySQL.

## 1. Status - read this first
**Implemented** (details in section 6): camera counting with tracking IDs and a visible green line, server-side passenger count (never below 0, never above capacity 50, duplicate-proof),
one shared camera service that keeps counting while you move between pages, camera status / reconnection, admin dashboard, Free / Less Crowded / Medium / Full status (0-12 / 13-25 / 26-37 / 38-50),
GPS from a phone / computer / device key / labelled test mode with route trail and follow mode, passenger page `/passenger`, activity log with filters (bus, type, date), alerts with recovery, journeys and history,
fleet and route management, JWT login with roles, WebSocket live updates, MySQL schema with constraints.

**What was actually executed by the author (and what was not)** - nothing below is claimed without having been run:
| Check | Result |
|---|---|
| Java unit and service tests (`LogicTest`, `PassengerServiceTest`, `GpsAndCameraServiceTest`, `FleetAndAuthTest`): 53 JUnit 5 tests on the real JUnit engine, run against in-memory fake repositories | **53 passed, 0 failed** |
| MySQL schema `V1__create_schema.sql` applied to a real server (**MariaDB 10.11**, MySQL-compatible, not MySQL 8 itself); 18 constraint tests (capacity 50, negative count, duplicate event id, foreign keys, cascade, coordinates, roles) | **all passed** |
| Every JPA entity field has a matching column in that schema | **checked, all match** |
| Frontend logic tests (`npm test`: tracking, line crossing, duplicate crossing, direction, retry queue, occupancy categories, GPS simulator): 28 tests | **28 passed** |
| Frontend production build (`npm run build`) | **succeeded** |
| Page render check: all 7 pages rendered with data from a fake backend and the expected numbers/labels were present (`frontend/tests/render-smoke.mjs`) | **7 of 7 ok** |
| **Maven build, Spring Boot start-up, security rules, JPA against MySQL, controllers** | **NOT run**: the build environment could not download Spring Boot from Maven Central. The code was syntax-checked and all unresolved names were confirmed to be library classes, but it has never been compiled against Spring. **Your first `mvn` run is the real test; send me the first error if there is one.** |
| `ApiIntegrationTest` and `WebSocketIntegrationTest` (Spring, MockMvc, STOMP client) | **written, NOT run** (they run with `mvn test`) |
| Real camera + browser detector, real GPS (phone or module), Android phone, MySQL 8, WebSocket in a real browser | **NOT tested**: no hardware / browser was available. Use docs/TESTING.md. |
| Counting accuracy | **No accuracy figure is claimed.** Measure it on your own tests. |

## 2. Prerequisites (macOS)
```bash
/bin/bash -c "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)"   # skip if `brew --version` works
brew install --cask temurin@17        # Java 17 JDK
brew install maven node mysql
java -version      # 17 or newer
mvn -version
node --version     # 20 or newer
brew services start mysql
```
VS Code extensions: *Extension Pack for Java*, *Spring Boot Extension Pack*. Keep the project in a short path such as `~/Projects/`.

## 3. Database (MySQL)
```bash
mysql -u root -p < docs/mysql-setup.sql      # creates database "smartbus" and user "smartbus" (edit the password inside the file first)
```
The tables are created automatically by **Flyway** from `backend-java/src/main/resources/db/migration/V1__create_schema.sql` when the backend starts.
Nothing else needs to be created by hand.

## 4. Run the backend (Spring Boot)
```bash
cd backend-java
cp .env.example .env          # edit: DB_PASSWORD, ADMIN_PASSWORD, VIEWER_PASSWORD, JWT_SECRET (>= 32 characters: `openssl rand -base64 48`)
./run.sh                      # loads .env and runs: mvn spring-boot:run
```
First run downloads libraries (a few minutes). Wait for `Started SmartBusApplication`, then open http://localhost:8000/health -> `"status":"healthy","database_type":"mysql"`.
On the first start it creates the admin and viewer users (BCrypt hashes) and 2 sample routes + 3 sample buses **without any passenger or GPS data** (`app.seed-on-start=false` turns that off).
No `.env`? It still starts with the demo passwords `admin / admin123` and `viewer / viewer123` and warns; do not use that outside your own computer. `SPRING_PROFILES_ACTIVE=prod` makes it refuse default secrets.

## 5. Run the frontend
```bash
cd frontend
npm install
npm run dev          # http://localhost:5173  (also reachable from a phone on the same Wi-Fi)
```
Sign in as admin. **Passenger page (no login):** http://localhost:5173/passenger. On a phone on the same Wi-Fi open `http://<your-computer-ip>:5173/passenger` (find the address with `ipconfig getifaddr en0`); live updates work for private network addresses, for any other address add it to `CORS_ORIGINS`. The dev server forwards `/api` and `/ws` to port 8000.

## 6. Using it
* **Manage fleet**: register buses (capacity 50 default), edit the bus number / route / capacity, create routes by clicking stops on the map, create a **device key** for a GPS phone/module.
* **Camera counter**: opens the camera, shows the green counting line, tracked people with ID and confidence, camera / detector status, FPS and the crossing log.
  Person crosses the line moving **down = entry (+1)**, **up = exit (-1)** (direction, line position, vertical line, head / body / feet point and two-door mode are adjustable).
  Each crossing is sent to the backend as an event with a unique `event_id`; the **backend owns the count** (0..capacity), refuses an entry at 50/50 or an exit at 0 (logged and shown), and counts a repeated request only once.
  A person who stops or turns around before crossing is not counted; crossing back counts as an exit; tracking IDs survive about 2 s outside the picture.
  The same page also has GPS (real device GPS or a clearly labelled **test mode**) and "Correct the count".
* **Camera keeps running between pages**: one shared service and a small live view on every page. It stops when you press Stop, log out, close the tab/window, unplug the camera or the computer sleeps.
  **Counting needs the camera and the app open in the browser. Nothing is counted after the browser is closed** (there is no server-side camera or always-on device in this project).
  Only one tab can run the camera (Web Locks); after a refresh it restarts by itself; a lost camera is retried every 3 s; missing heartbeats raise a "camera lost" alert after 15 s.
* **Live fleet (dashboard)**: bus number, route, count out of 50, seats free, percent, status, entered/exited, map with route trail and follow mode, camera and GPS status, last count / last location update,
  open alerts and system errors, live activity, active journey, last-hour chart. **History**: passenger count chart, entries/exits per hour, journeys, route travelled. **Activity**: filter by bus, type and date.
* **Passenger page `/passenger`**: search by bus number, location on a map, `32/50`, seats free, Free / Less Crowded / Medium / Full, last update, live via WebSocket (falls back to refresh). Read only, no admin controls.
  It is a **responsive web app** for an Android phone browser ("Add to Home screen"); it is **not a native Android app**.
* **Occupancy limits** are percentages of capacity in `application.properties` (`app.free-max-percent=24`, `less=50`, `medium=74`): with capacity 50 that is 0-12 / 13-25 / 26-37 / 38-50. Change them there; every screen follows.
* **GPS**: see docs/GPS_SETUP.md (Android phone browser, GPS tracker app with a device key, GPS module). Simulated positions are always labelled SIMULATED / TEST.

## 7. Tests
```bash
cd backend-java && mvn test        # Java unit + service tests, and the Spring integration tests (REST security, validation, WebSocket) on an in-memory H2 database
cd frontend && npm test            # logic tests (tracking, counting, queue, occupancy, GPS simulator)
cd frontend && npm i --no-save jsdom && node tests/render-smoke.mjs     # renders every page with fake data
```
Integration tests use H2 only for tests; the real app uses MySQL with the Flyway schema. For hardware, follow docs/TESTING.md.

## 8. API and docs
docs/API.md (all endpoints, roles, sample requests, WebSocket topics) - docs/GPS_SETUP.md - docs/TESTING.md - docs/ARCHITECTURE.md.

## 9. Completed / incomplete
**Completed (code written; see section 1 for what was executed):** items listed under "Implemented", plus journeys, device keys, login throttling, retention job (30 days), offline / camera-lost / GPS-lost detection.
**Incomplete or limited (be honest in your viva):**
* The Maven build and Spring wiring have not been run by the author (section 1).
* The person detector is TensorFlow.js COCO-SSD in the browser (not YOLO); accuracy is unmeasured, and crowded doors, occlusion, bright backlight and side views reduce it.
* Counting depends on a browser tab staying open and visible (browsers slow hidden tabs). An always-on edge device or server-side camera processing is not implemented.
* GPS: a laptop gives only a rough Wi-Fi position; phone GPS needs an https address; the GPS-app and GPS-module routes are documented but not tested on hardware.
* No native Android/iOS app, no MQTT, no reports export, no UI to edit the occupancy limits (they are in `application.properties`), a single administrator role (no per-user management screen).
* H2 is used in tests, MySQL in production; the schema was verified on MariaDB 10.11, not MySQL 8.

## 10. Troubleshooting
| Problem | Fix |
|---|---|
| `mvn: command not found` / wrong Java | `brew install maven`, `brew install --cask temurin@17`; `java -version` must say 17+ |
| `Access denied for user 'smartbus'` / `Communications link failure` | MySQL not running (`brew services start mysql`) or wrong `DB_PASSWORD` / `DB_USER` |
| Flyway error about checksum / existing tables | Use an empty database: `DROP DATABASE smartbus;` then run docs/mysql-setup.sql again |
| `APPLICATION FAILED TO START` / compile error | Copy the first error lines and send them (Spring wiring is untested) |
| `app.jwt-secret must be at least 32 characters` | Set `JWT_SECRET` in `.env` |
| Port 8000 in use | `lsof -i :8000` then `kill <PID>` |
| Dashboard: "Cannot reach the backend" | Backend not running on port 8000 |
| Login incorrect / "Too many wrong passwords" | Use the passwords from `.env`; wait 5 minutes after 5 wrong tries |
| "Live updates off" badge | WebSocket cannot connect: backend down, or a proxy blocks `/ws`. The pages refresh every 3 s meanwhile |
| Camera permission blocked | Allow the camera in the address bar and in macOS Privacy settings; close Zoom/FaceTime |
| "already running in another browser tab" | Close the other tab / window that runs the camera counter |
| Detector cannot load | Needs internet the first time (model download) |
| Counts reversed | Change "People ENTER when moving" |
| GPS permission denied / no location | Allow location for the site; phones need https; indoors there may be no fix |
| Passenger page shows "TEST location" | The bus is sending simulated test coordinates, turn test mode off |

## 11. Security notes
Passwords, the JWT secret and DB credentials come from environment variables (`.env` is git-ignored). Users are stored with BCrypt. Dashboard calls need a JWT; changes need the ADMIN role; GPS devices use a per-bus key (only a SHA-256 hash is stored) that can only write that bus's location.
The WebSocket accepts clients only for subscribing; admin topics need the JWT; passengers get a separate public topic without camera or admin data. Use HTTPS in any real deployment.
