import { fmtDateTime } from "../util";

export const KIND_TEXT = {
  ENTRY: "Entry", EXIT: "Exit", ENTRY_REJECTED: "Entry ignored", EXIT_REJECTED: "Exit ignored", COUNT_ADJUSTED: "Count corrected", STATUS_CHANGED: "Status changed",
  GPS_UPDATE: "GPS location", GPS_STARTED: "GPS on", GPS_STOPPED: "GPS off", GPS_ERROR: "GPS error", GPS_RECOVERED: "GPS recovered",
  CAMERA_STARTED: "Camera on", CAMERA_STOPPED: "Camera off", CAMERA_DISCONNECTED: "Camera lost", CAMERA_ERROR: "Camera error", CAMERA_RECONNECTED: "Camera back",
  ALERT: "Alert", ALERT_RESOLVED: "Recovered", BUS_ONLINE: "Bus online", BUS_OFFLINE: "Bus offline",
  BUS_REGISTERED: "Bus added", BUS_UPDATED: "Bus edited", BUS_DELETED: "Bus deleted", ROUTE_CHANGED: "Route changed", DEVICE_KEY_CREATED: "Device key",
  JOURNEY_STARTED: "Journey start", JOURNEY_ENDED: "Journey end", NOTE: "Note",
};
const tone = (k) => (/^(ENTRY|BUS_ONLINE|CAMERA_STARTED|CAMERA_RECONNECTED|GPS_STARTED|GPS_RECOVERED|ALERT_RESOLVED|JOURNEY_STARTED)$/.test(k) ? "good"
  : /^(EXIT|COUNT_ADJUSTED|STATUS_CHANGED|ENTRY_REJECTED|EXIT_REJECTED)$/.test(k) ? "warn"
  : /(ALERT|OFFLINE|ERROR|DISCONNECTED)/.test(k) ? "bad" : "info");

export default function ActivityFeed({ rows, buses = [], compact = false, onSelect }) {
  const name = (id) => buses.find((b) => b.bus_id === id)?.bus_number || id || "-";
  if (!rows.length) return <p className="muted">No activity yet. Passenger entries and exits, GPS updates, camera events, alerts and operator actions appear here.</p>;
  return (
    <div className={`tablewrap ${compact ? "" : "tall"}`}>
      <table>
        <thead><tr><th>Time</th><th>Bus</th><th>Event</th><th>Details</th>{!compact && <th>Inside</th>}</tr></thead>
        <tbody>{rows.map((r) => (
          <tr key={r.id} onClick={() => r.bus_id && onSelect && onSelect(r.bus_id)}>
            <td className="nowrap">{compact ? new Date(r.created_at).toLocaleTimeString() : fmtDateTime(r.created_at)}</td>
            <td>{name(r.bus_id)}</td>
            <td><span className={`acttag ${tone(r.kind)}`}>{KIND_TEXT[r.kind] || r.kind}</span></td>
            <td>{r.message}{r.actor ? <span className="muted"> ({r.actor})</span> : null}</td>
            {!compact && <td>{r.count_after ?? ""}</td>}
          </tr>))}</tbody>
      </table>
    </div>
  );
}
