import { statusColor } from "./occupancy";
import { timeAgo } from "./util";

const GRAY = "#8a94a0";
const STALE_AFTER_MS = 30000;

/** gps state, re-checked on the screen so an old position is marked "stale" even if nothing new was pushed */
export function gpsState(loc, now) {
  if (!loc) return "none";
  if (loc.recorded_at && now - new Date(loc.recorded_at).getTime() > STALE_AFTER_MS) return "stale";
  return loc.state;
}

export function adminMarkers(buses, now) {
  return buses.filter((b) => b.location).map((b) => {
    const st = gpsState(b.location, now);
    const faded = !b.online || st === "stale";
    return {
      id: b.bus_id, lat: b.location.lat, lon: b.location.lon, text: b.occupancy.passengers, simulated: b.location.simulated, stale: faded,
      color: b.online ? statusColor(b.occupancy.status) : GRAY,
      popup: (
        <div>
          <strong>{b.bus_number}</strong><br />{b.route_name || "No route"}<br />
          {b.occupancy.passengers}/{b.occupancy.capacity} - {b.occupancy.status_label}<br />
          {b.location.simulated && <><b>TEST location (simulated)</b><br /></>}
          Location updated {timeAgo(b.location.recorded_at, now)}{st === "stale" ? " (old)" : ""}
        </div>
      ),
    };
  });
}

export function publicMarkers(buses, now) {
  return buses.filter((b) => b.location).map((b) => {
    const st = gpsState(b.location, now);
    return {
      id: b.bus_id, lat: b.location.lat, lon: b.location.lon, text: b.online ? b.passengers : "?", simulated: b.location.simulated, stale: !b.online || st === "stale",
      color: b.online ? statusColor(b.status) : GRAY,
      popup: (
        <div>
          <strong>{b.bus_number}</strong><br />{b.route_name || "No route"}<br />
          {b.online ? <>{b.passengers}/{b.capacity} people - {b.status_label}<br /></> : <>Not in service<br /></>}
          {b.location.simulated && <><b>Test location (simulated)</b><br /></>}
          Location updated {timeAgo(b.location.recorded_at, now)}{st === "stale" ? " (old)" : ""}
        </div>
      ),
    };
  });
}
