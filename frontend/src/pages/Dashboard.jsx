import { useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import ActivityFeed from "../components/ActivityFeed";
import AlertsPanel from "../components/AlertsPanel";
import BusDetails from "../components/BusDetails";
import BusMap from "../components/BusMap";
import Shell from "../components/Shell";
import StatusPill from "../components/StatusPill";
import { useFleet } from "../fleet";
import { useNow } from "../hooks/useNow";
import { adminMarkers } from "../markers";
import { statusColor } from "../occupancy";
import { useSession } from "../session";
import { timeAgo } from "../util";

export default function Dashboard() {
  const { api } = useSession();
  const { buses, routes, alerts, activity, loaded, refresh, updatedAt } = useFleet();
  const now = useNow(1000);
  const [sel, setSel] = useState(null);
  const [route, setRoute] = useState("");
  const [status, setStatus] = useState("");
  const [q, setQ] = useState("");
  const [follow, setFollow] = useState(true);
  const [showTrail, setShowTrail] = useState(true);
  const [trail, setTrail] = useState([]);

  useEffect(() => {
    if (!sel || !showTrail) { setTrail([]); return undefined; }
    let alive = true;
    const load = () => api.routeHistory(sel, new Date(Date.now() - 3600000).toISOString()).then((pts) => alive && setTrail(pts.map((p) => [p.lat, p.lon]))).catch(() => {});
    load();
    const t = setInterval(load, 5000);
    return () => { alive = false; clearInterval(t); };
  }, [api, sel, showTrail]);

  const shown = useMemo(() => buses.filter((b) => (!route || b.route_id === route) && (!status || (status === "offline" ? !b.online : b.online && b.occupancy.status === status))
    && (!q || `${b.bus_number} ${b.bus_id}`.toLowerCase().includes(q.toLowerCase()))), [buses, route, status, q]);
  const online = buses.filter((b) => b.online);
  const onBoard = online.reduce((a, b) => a + b.occupancy.passengers, 0);
  const full = online.filter((b) => b.occupancy.status === "full").length;
  const selected = buses.find((b) => b.bus_id === sel);

  return (
    <Shell>
      <main className="grid">
        <aside className="side">
          <section className="panel stats">
            <div><span className="big">{online.length}<small>/{buses.length}</small></span><span>buses online</span></div>
            <div><span className="big">{onBoard}</span><span>passengers on board</span></div>
            <div><span className="big" style={{ color: full ? statusColor("full") : "inherit" }}>{full}</span><span>buses full</span></div>
            <div><span className="big" style={{ color: alerts.some((a) => a.open) ? statusColor("full") : "inherit" }}>{alerts.filter((a) => a.open).length}</span><span>open alerts</span></div>
          </section>
          <section className="panel">
            <h2>Buses</h2>
            <div className="filters">
              <input type="search" placeholder="Search bus number" value={q} onChange={(e) => setQ(e.target.value)} aria-label="Search bus number" />
              <select value={route} onChange={(e) => setRoute(e.target.value)} aria-label="Route"><option value="">All routes</option>{routes.map((r) => <option key={r.route_id} value={r.route_id}>{r.route_id} - {r.name}</option>)}</select>
              <select value={status} onChange={(e) => setStatus(e.target.value)} aria-label="Occupancy"><option value="">Any occupancy</option><option value="free">Free</option><option value="less">Less Crowded</option><option value="medium">Medium</option><option value="full">Full</option><option value="offline">Offline</option></select>
              <label className="check"><input type="checkbox" checked={follow} onChange={(e) => setFollow(e.target.checked)} /> Follow the selected bus on the map</label>
              <label className="check"><input type="checkbox" checked={showTrail} onChange={(e) => setShowTrail(e.target.checked)} /> Show its route trail (last hour)</label>
            </div>
            {!loaded && <p className="muted">Loading buses...</p>}
            {loaded && shown.length === 0 && <p className="muted">{buses.length === 0 ? "No buses registered yet. Add one under Manage fleet." : "No bus matches the filters."}</p>}
            <ul className="buslist">{shown.map((b) => (
              <li key={b.bus_id}><button className={b.bus_id === sel ? "active" : ""} onClick={() => setSel(b.bus_id)}>
                <span className="dot" style={{ background: b.online ? statusColor(b.occupancy.status) : "#8a94a0" }} aria-hidden />
                <span className="grow"><strong>{b.bus_number}</strong><small>{b.route_name || "no route"} - {b.online ? timeAgo(b.last_seen_at, now) : "offline"}</small></span>
                <span className="num">{b.occupancy.passengers}/{b.occupancy.capacity}<StatusPill status={b.online ? b.occupancy.status : "offline"} label={b.online ? b.occupancy.status_label : "Offline"} /></span>
              </button></li>))}</ul>
          </section>
          <div className="muted small pad">{updatedAt ? `Data loaded ${updatedAt.toLocaleTimeString()}` : "Waiting for data"} <button className="btn ghost" onClick={refresh}>Refresh now</button>
            <p>Grey / faded markers: bus offline or old location. Dashed ring: simulated TEST location.</p></div>
        </aside>
        <div className="main">
          <section className="mapbox"><BusMap markers={adminMarkers(shown, now)} routes={routes} selectedId={sel} onSelect={setSel} trail={trail} follow={follow} /></section>
          <div className="lower">
            <BusDetails bus={selected} onClose={() => setSel(null)} refresh={refresh} />
            <AlertsPanel alerts={alerts} buses={buses} onSelect={setSel} />
          </div>
          <section className="panel">
            <div className="row between"><h2>Live activity</h2><Link className="btn ghost" to="/activity">Filter and see all</Link></div>
            <ActivityFeed rows={activity.slice(0, 15)} buses={buses} compact onSelect={setSel} />
          </section>
        </div>
      </main>
    </Shell>
  );
}
