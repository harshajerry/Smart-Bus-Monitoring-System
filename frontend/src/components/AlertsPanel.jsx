import { fmtDateTime } from "../util";

const KIND = {
  bus_full: "Bus full", capacity_reached: "At capacity", camera_lost: "Camera", gps_lost: "GPS lost", gps_weak: "GPS weak", gps_error: "GPS error", bus_offline: "Bus offline",
};

/** Open alerts first (red), then recently solved ones (grey). Includes system errors such as camera or GPS problems. */
export default function AlertsPanel({ alerts, buses, onSelect, limit = 12 }) {
  const name = (id) => buses.find((b) => b.bus_id === id)?.bus_number || id || "-";
  const rows = [...alerts].sort((a, b) => Number(b.open) - Number(a.open) || (b.created_at || "").localeCompare(a.created_at || "")).slice(0, limit);
  return (
    <section className="panel alerts">
      <h2>Alerts and system errors <span className="muted small">({alerts.filter((a) => a.open).length} open)</span></h2>
      {rows.length === 0 ? <p className="muted">No alerts. Full buses, camera or GPS problems and offline buses appear here.</p> : (
        <div className="tablewrap"><table>
          <thead><tr><th>State</th><th>Bus</th><th>Problem</th><th>Since</th></tr></thead>
          <tbody>{rows.map((a) => (
            <tr key={a.id} className={a.open ? `sev-${a.severity}` : "solved"} onClick={() => a.bus_id && onSelect && onSelect(a.bus_id)} tabIndex={0}>
              <td><span className={`tag ${a.open ? a.severity : "ok"}`}>{a.open ? "OPEN" : "solved"}</span></td>
              <td>{name(a.bus_id)}</td>
              <td><strong>{KIND[a.kind] || a.kind}</strong> - {a.message}</td>
              <td className="nowrap">{fmtDateTime(a.created_at)}{a.resolved_at ? <div className="muted small">solved {fmtDateTime(a.resolved_at)}</div> : null}</td>
            </tr>))}</tbody>
        </table></div>
      )}
    </section>
  );
}
