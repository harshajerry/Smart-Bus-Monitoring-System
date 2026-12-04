import { statusColor, statusLabel } from "../occupancy";

export default function StatusPill({ status, label }) {
  return <span className="pill" style={{ background: statusColor(status) }}>{label || statusLabel(status)}</span>;
}
