# REST and WebSocket API

Base URL `http://localhost:8000`. JSON uses snake_case. Errors are `{"detail": "message"}` (HTTP 401/403/404/409/422/429).
Auth: **Bearer** = `Authorization: Bearer <token>` from `/auth/login` (ADMIN may change things, VIEWER may only read). **Device** = `X-Device-Key: <key of one bus>`.

| Method and path | Auth | Purpose |
|---|---|---|
| `POST /api/v1/auth/login` | none | `{username,password}` -> `{access_token, role, expires_in}` (5 wrong passwords lock the user for 5 minutes) |
| `GET /health` | none | server and database status |
| `GET /api/v1/public/buses?q=` | none | passenger app: bus number, route, passengers/capacity, seats, status, location, last update |
| `GET /api/v1/public/buses/{busId or number}` | none | one bus |
| `GET /api/v1/public/occupancy-config?capacity=50` | none | the Free / Less / Medium / Full ranges |
| `GET /api/v1/buses` , `GET /buses/{id}` | Bearer | full bus data (count, camera, GPS, journey, last updates) |
| `POST /api/v1/buses` | ADMIN | register `{bus_id, bus_number, route_id, capacity}` (default capacity 50) |
| `PATCH /api/v1/buses/{id}` | ADMIN | edit `bus_number`, `route_id` (null = remove), `capacity` |
| `DELETE /api/v1/buses/{id}` | ADMIN | delete the bus and its history |
| `POST /api/v1/buses/{id}/device-key` | ADMIN | create a key for a GPS device (shown once) |
| `GET/POST /api/v1/routes`, `GET/PUT/DELETE /routes/{id}` | Bearer / ADMIN | routes with ordered stops |
| `POST /api/v1/buses/{id}/passenger-events` | ADMIN | one crossing `{event_id, type: ENTRY\|EXIT, track_id, confidence 0..1, occurred_at}` |
| `POST /api/v1/buses/{id}/count-adjustments` | ADMIN | `{passengers, reset_totals, reason}` operator correction |
| `GET /api/v1/buses/{id}/passenger-events?from&to&limit` | Bearer | passenger count history |
| `GET /api/v1/analytics/hourly?hours&bus_id&route_id` | Bearer | entries, exits, peak per hour |
| `POST /api/v1/buses/{id}/gps` | ADMIN | `{lat, lon, accuracy, speed_kmh \| speed_mps, timestamp, simulated}` from the browser |
| `GET /api/v1/buses/{id}/route-history?from&to&limit` | Bearer | stored GPS points (route trail) |
| `POST /api/v1/buses/{id}/camera-status` | ADMIN | heartbeat `{state: RUNNING\|STOPPED\|ERROR\|DISCONNECTED\|STARTING, detection_state, fps, avg_confidence, people_visible, error}` |
| `POST /api/v1/buses/{id}/events` | ADMIN | browser GPS events `{type: GPS_STARTED\|GPS_STOPPED\|GPS_ERROR\|GPS_RECOVERED\|NOTE, message}` |
| `POST /api/v1/buses/{id}/journeys/start`, `POST /journeys/{id}/end`, `GET /journeys?bus_id=` | ADMIN / Bearer | journeys |
| `GET /api/v1/alerts?open_only=&bus_id=` | Bearer | alerts (open until the problem is fixed) |
| `GET /api/v1/activity?bus_id=&type=&from=&to=&limit=` | Bearer | activity log with filters (`from`/`to`: ISO date-time or Unix seconds) |
| `POST /api/v1/device/gps` or `GET ...?lat=&lon=&acc=&speed=&time=&key=` | Device | location from a GPS app / module (speed in m/s) |
| `POST /api/v1/device/passenger-events` | Device | same body as the browser event endpoint |

**Counting rules (server side):** `ENTRY` adds 1 (refused with `BUS_FULL` at capacity), `EXIT` removes 1 (refused with `BUS_EMPTY` at 0); the same `event_id` is stored once
(second call returns `{accepted:false, duplicate:true}`); refused events are kept in the history and logged (`ENTRY_REJECTED` / `EXIT_REJECTED`).
**Occupancy status** (capacity 50): free 0-12, less 13-25, medium 26-37, full 38-50. Limits are `app.free-max-percent=24`, `app.less-max-percent=50`, `app.medium-max-percent=74` in `application.properties`.

## Sample requests
The examples use `jq` to read JSON (`brew install jq`).
```bash
TOKEN=$(curl -s -X POST localhost:8000/api/v1/auth/login -H 'Content-Type: application/json' -d '{"username":"admin","password":"YOUR_PASSWORD"}' | jq -r .access_token)
H="Authorization: Bearer $TOKEN"; J='Content-Type: application/json'

curl -s -X POST localhost:8000/api/v1/buses -H "$H" -H "$J" -d '{"bus_id":"BUS004","bus_number":"KA-01-F-1234","route_id":"R1","capacity":50}'
curl -s -X POST localhost:8000/api/v1/buses/BUS004/passenger-events -H "$H" -H "$J" -d '{"event_id":"11111111-aaaa","type":"ENTRY","track_id":7,"confidence":0.88}'
#  -> {"accepted":true,"duplicate":false,"reason":null,"bus":{"bus_id":"BUS004", ... "occupancy":{"passengers":1,"capacity":50,"available_seats":49,"status":"free",...}}}
curl -s -X POST localhost:8000/api/v1/buses/BUS004/passenger-events -H "$H" -H "$J" -d '{"event_id":"11111111-aaaa","type":"ENTRY"}'
#  -> {"accepted":false,"duplicate":true,"reason":"DUPLICATE", ...}     (same crossing sent again: not counted twice)
curl -s -X POST localhost:8000/api/v1/buses/BUS004/gps -H "$H" -H "$J" -d '{"lat":12.9649,"lon":77.6004,"accuracy":8,"speed_kmh":30,"simulated":true}'
curl -s "localhost:8000/api/v1/activity?bus_id=BUS004&type=ENTRY" -H "$H"
curl -s localhost:8000/api/v1/public/buses?q=1234
KEY=$(curl -s -X POST localhost:8000/api/v1/buses/BUS004/device-key -H "$H" | jq -r .device_key)
curl -s -X POST localhost:8000/api/v1/device/gps -H "X-Device-Key: $KEY" -H "$J" -d '{"lat":12.97,"lon":77.60,"accuracy":6,"speed_mps":8.3}'
```

## WebSocket (STOMP)
Connect to `ws://localhost:8000/ws`. Send the STOMP CONNECT header `Authorization: Bearer <token>` for the admin topics.
`/topic/buses` (BusView on every count / GPS / camera / status change), `/topic/activity`, `/topic/alerts` need the token; `/topic/public/buses` (PublicBus) is open to everyone.
Clients cannot send messages: all changes go through the REST API above, and the backend publishes after the database commit.
