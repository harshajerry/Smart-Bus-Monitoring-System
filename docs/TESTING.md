# Manual test plan (physical camera and real GPS)

Do the automatic tests first (README, "Tests"). Then check the hardware parts below. Tick each line when it behaved as described.

## A. Camera counting (laptop webcam or phone camera)
1. Register a bus (Manage fleet). Open **Camera counter**, choose the bus, allow the camera. Expect: picture, green line, "Camera: running", "Detector: ready".
2. Stand about 2 m away, above the green line. Walk down across the line. Expect: green flash **ENTRY +1**, *Inside* 1, *Seats free* 49, the crossing log shows "Person N", the same number on **Live fleet** within 2-3 s, and an **Entry** row in **Activity**.
3. Walk back up across the line. Expect **EXIT -1**, inside 0. Repeat 3 times: counts stay correct, never negative.
4. Stand still on the line, or step to the line and step back without crossing. Expect no count.
5. Wave your hand / shake near the line. Expect at most one count per real crossing.
6. Set the passenger count to 49 (Correct the count) then walk in twice: the 50th entry works, the 51st shows "Entry ignored: the bus is already full", count stays 50, an alert "At capacity" opens; one exit closes it.
7. Set the count to 12, 13, 25, 26, 37, 38: status must read Free, Less Crowded, Less Crowded, Medium, Medium, Full on the dashboard AND on `/passenger`.
8. Go to Live fleet, Activity, History and back: the small live view stays on every page and counting continues. 
9. Cover or unplug the camera: within a few seconds "Camera disconnected", an alert and a "Camera lost" log entry; plug it back: "Camera back", alert closes.
10. Reload the browser page: the camera restarts by itself (the browser may ask again). Open a second tab with the Camera counter: it must refuse ("already running in another tab").
11. Stop the backend for 20 s while crossing the line 3 times, start it again: the status shows waiting events, then they are saved and the count is right (no duplicates).
12. Close the browser tab: after about 15 s the dashboard shows "Camera lost" (counting stops when the browser is closed).
13. Note what failed: bright window behind people, people carrying large bags, two people side by side, camera pointing from the side. Accuracy is not claimed; measure it with your own counts.

## B. Passenger page
1. Open `/passenger` (also on an Android phone through your computer's address). Search a bus number. Expect bus number, route, e.g. `32/50`, seats free, status, last update times, location on the map.
2. Change the count on the camera page: the passenger page updates within seconds (Live badge). Stop the backend: the page keeps the last data and shows a connection notice.
3. There is no button to change a count or a location on that page. `POST /api/v1/buses/BUS001/passenger-events` without a token must answer 401.

## C. GPS
1. Test mode: pick a bus with a route, choose "Test mode". Expect a moving marker with a dashed ring, "TEST MODE" labels, a trail, history points marked simulated.
2. Real GPS (phone with HTTPS, docs/GPS_SETUP.md): walk outside; the marker follows you, accuracy shows in metres. Deny the permission: "Location permission denied", alert `gps_error`, log entry; allow again: recovered.
3. Turn the phone to flight mode for 40 s: the location becomes "stale"; after 60 s with the camera still running an alert "GPS lost" opens; it closes with the next position.
4. Device key: create a key, send a position with curl (docs/API.md); wrong key must answer 401 and the key must not work on `/api/v1/buses`.
5. Two buses with two phones: each shows its own position.

## D. Security
Viewer login: can read, cannot register buses or change counts (403). Five wrong passwords: the account is locked for 5 minutes (429).
