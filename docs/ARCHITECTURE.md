# Architecture

```
 Browser (React)                                 Spring Boot backend (Java 17)                 MySQL
 ┌──────────────────────────────┐   REST/JSON    ┌──────────────────────────────────┐        ┌──────────┐
 │ Camera counter (TensorFlow.js│ ─────────────> │ controllers -> services -> JPA   │ <────> │ schema by│
 │ person detection + tracking  │  passenger     │  PassengerService  (count rules) │        │ Flyway   │
 │ + line crossing)             │  events, GPS,  │  GpsService / CameraService      │        └──────────┘
 │ GPS (device or TEST mode)    │  camera status │  AlertService / ActivityService  │
 │ Dashboard / History / Fleet  │ <───────────── │  JWT security, device keys       │
 │ Passenger page /passenger    │   WebSocket    │  STOMP WebSocket broadcaster     │
 └──────────────────────────────┘   (STOMP)      └──────────────────────────────────┘
        GPS phone app / module ──── X-Device-Key ────────────^   (one key per bus)
```
* The **backend owns the passenger count**. The browser only reports "person 7 crossed the line, entering" with a unique `event_id`.
  The backend applies the capacity rules (0..capacity), stores every event once, logs it and pushes the result over WebSocket.
* Live topics: `/topic/buses`, `/topic/activity`, `/topic/alerts` (JWT required) and `/topic/public/buses` (everyone, passenger data only).
* The video never leaves the browser. Only crossing events, camera status and GPS fixes are sent.
* Packages: `config` (settings, security, WebSocket, seed, schedulers), `security` (JWT, device key filter, STOMP auth), `domain` (JPA entities),
  `repo` (Spring Data), `logic` (pure rules: occupancy, GPS, validation), `service` (business logic), `live` (WebSocket broadcaster),
  `web` (REST controllers), `dto` (request/response records), `error`.
* Tables: `app_users`, `routes`, `route_stops`, `buses`, `passenger_events`, `gps_locations`, `camera_status`, `activity_logs`, `alerts`, `journeys`
  (foreign keys with cascade for per-bus data, CHECK constraints for capacity / coordinates, unique `(bus_id, event_uuid)` against double counting).
