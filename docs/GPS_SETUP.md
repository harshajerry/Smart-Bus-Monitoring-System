# GPS: how the bus location gets into the system

Every location is stored with latitude, longitude, accuracy, speed, timestamp and a **source**: `BROWSER` (phone / computer GPS), `DEVICE` (GPS app or module with a device key)
or `SIMULATED` (test mode). Simulated points are labelled TEST everywhere (dashboard, map ring, route history, passenger page) and are never shown as a real position.

## What the app does with a location
Latest position is saved on the bus, route history points are stored (one every 5 s), the map moves the bus and draws the trail, and everything is pushed live over WebSocket.
Problems are handled: permission denied / no GPS hardware / timeout (event `GPS_ERROR` + alert), weak signal (accuracy over 100 m -> `gps_weak` alert), old data (shown "stale" after 30 s),
GPS silent for 60 s while the bus is still online (`gps_lost` alert). Each alert closes itself and writes a "recovered" log entry when the GPS works again.

## Option A - Android phone browser (real GPS, simplest)
1. Register the bus and assign a route (Manage fleet). Start the backend and the frontend (`npm run dev`).
2. The phone and the computer must be on the same Wi-Fi. Find the computer's address (macOS: `ipconfig getifaddr en0`).
3. **Browsers only allow GPS (and camera) on secure pages.** `http://192.168.x.x:5173` is NOT secure on a phone, so GPS is refused. Use one of:
   * an HTTPS tunnel to the dev server, e.g. `npx cloudflared tunnel --url http://localhost:5173` (or ngrok) and open the https address on the phone - (not tested by the author);
   * deploy the frontend and backend behind HTTPS;
   * for a quick test only: in Chrome on the phone open `chrome://flags`, search "Insecure origins treated as secure", add `http://192.168.x.x:5173`, relaunch.
4. On the phone log in as admin, open **Camera counter**, choose the bus, under **GPS location of this bus** pick **Real GPS of this phone / computer** and allow location access.
5. Keep the page open (screen on). Look at **Live fleet**: the bus moves, the trail is drawn, "Last location update" counts up. A laptop gives only a rough Wi-Fi position.

## Option B - GPS tracker app on Android (not using the browser)
1. Manage fleet -> **Create key** for the bus (shown once). The key belongs to this bus only and can only write this bus's location.
2. Apps that can call a web address (for example *GPSLogger for Android*, "Log to custom URL"; check the app's own help for its placeholder names) can use:
   `http://<computer-ip>:8000/api/v1/device/gps?lat=%LAT&lon=%LON&acc=%ACC&speed=%SPD&time=%TIMESTAMP&key=<device key>`  (speed in **m/s**, time in Unix seconds or ISO).
3. Apps that can send headers and a JSON body should POST to `/api/v1/device/gps` with `X-Device-Key` (see docs/API.md).
4. Test the key first with curl (docs/API.md). Use HTTPS outside your own network because the key travels in the request. (App configuration not tested by the author.)

## Option C - GPS module (u-blox NEO-6M and similar) on an ESP32 / Raspberry Pi / Arduino with Wi-Fi or 4G
The module prints NMEA sentences (`$GPRMC`). Your small program converts the `$GPRMC` fields to decimal degrees (and knots x 0.5144 = m/s), then every 2-5 s sends
`POST /api/v1/device/gps` with header `X-Device-Key` and body `{"lat":12.9649,"lon":77.6004,"accuracy":10,"speed_mps":8.3,"timestamp":"2026-10-24T10:15:30Z"}`.
Send nothing while there is no fix (never send 0,0). Hardware code is **not included and not tested**; the API it needs is implemented and tested with curl-style requests.

## Test mode (no hardware)
Camera counter page -> GPS -> **Test mode: simulated route**. The selected bus (it needs a route) moves along its route at 30 km/h with made-up coordinates marked SIMULATED.
