import { statusColor } from "../occupancy";
import StatusPill from "./StatusPill";

// passengers / capacity, seats left, percent and status - the same block is used on the dashboard, camera page and passenger page
export default function OccupancyBar({ passengers, capacity, status, statusLabel, offline = false }) {
  const pct = capacity ? Math.min(100, Math.round((100 * passengers) / capacity)) : 0;
  const st = offline ? "offline" : status;
  return (
    <div>
      <div className="bar" role="img" aria-label={`${passengers} of ${capacity} seats taken`}><div style={{ width: `${pct}%`, background: statusColor(st) }} /></div>
      <div className="barlabel">
        <strong className="count">{passengers}/{capacity}</strong>
        <span>{Math.max(0, capacity - passengers)} seats free</span>
        <span>{capacity ? Math.round((1000 * passengers) / capacity) / 10 : 0}%</span>
        <StatusPill status={st} label={offline ? "Offline" : statusLabel} />
      </div>
    </div>
  );
}
