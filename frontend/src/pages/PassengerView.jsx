import { useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { publicApi } from "../api";
import BusMap from "../components/BusMap";
import OccupancyBar from "../components/OccupancyBar";
import { useNow } from "../hooks/useNow";
import { gpsState, publicMarkers } from "../markers";
import { connectRealtime } from "../realtime";
import { STATUS, statusColor } from "../occupancy";
import { timeAgo } from "../util";

const ORDER = { free: 0, less: 1, medium: 2, full: 3, offline: 4 };

/** Passenger app (no login, read only): find a bus by its number, see where it is and how full it is. Updates live. */
export default function PassengerView() {
  const now = useNow(1000);
  const [buses, setBuses] = useState([]);
  const [config, setConfig] = useState(null);
  const [live, setLive] = useState("connecting");
  const [err, setErr] = useState(null);
  const [loaded, setLoaded] = useState(false);
  const [q, setQ] = useState("");
  const [sel, setSel] = useState(null);
  const [showMap, setShowMap] = useState(true);

  const load = () => publicApi.buses().then((b) => { setBuses(b); setErr(null); setLoaded(true); }).catch((e) => setErr(e.message));
  useEffect(() => { publicApi.config().then(setConfig).catch(() => {}); }, []);
  useEffect(() => connectRealtime({ token: null, onState: setLive,
    subscriptions: [{ topic: "/topic/public/buses", onMessage: (b) => setBuses((p) => (p.some((x) => x.bus_id === b.bus_id) ? p.map((x) => (x.bus_id === b.bus_id ? b : x)) : [...p, b])) }] }), []);
  useEffect(() => { load(); const t = setInterval(load, live === "connected" ? 15000 : 4000); return () => clearInterval(t); }, [live]);

  const shown = useMemo(() => buses
    .filter((b) => !q || `${b.bus_number} ${b.bus_id}`.toLowerCase().includes(q.trim().toLowerCase()))
    .sort((a, b) => (ORDER[a.online ? a.status : "offline"] ?? 9) - (ORDER[b.online ? b.status : "offline"] ?? 9) || a.bus_number.localeCompare(b.bus_number)), [buses, q]);
  const selected = buses.find((b) => b.bus_id === sel);

  return (
    <div className="pax">
      <header className="paxhead">
        <h1>Bus status</h1>
        <p>Find your bus number and see where it is and how full it is.</p>
        <Link className="paxlink" to="/login">Operator login</Link>
        <span className={`livebadge ${live} paxlive`}><i />{live === "connected" ? "Live" : live === "connecting" ? "Connecting..." : "Refreshing every few seconds"}</span>
      </header>
      {err && <div className="banner err" role="alert">{err}</div>}

      <div className="paxlegend" aria-label="What the labels mean">
        {(config?.categories || []).map((c) => <span key={c.status}><i style={{ background: statusColor(c.status) }} />{c.label} <small>({c.min}-{c.max} people)</small></span>)}
      </div>
      <div className="paxtools">
        <input type="search" inputMode="search" placeholder="Search bus number, e.g. KA-01" value={q} onChange={(e) => setQ(e.target.value)} aria-label="Search bus number" />
        <button className="btn" onClick={() => setShowMap((v) => !v)}>{showMap ? "Hide map" : "Show map"}</button>
      </div>
      {showMap && <div className="mapbox paxmap"><BusMap markers={publicMarkers(shown, now)} selectedId={sel} onSelect={setSel} follow /></div>}
      {selected && !selected.location && <p className="muted pad">No location has been received for {selected.bus_number} yet.</p>}

      {!loaded && <p className="muted pad">Loading buses...</p>}
      {loaded && shown.length === 0 && <p className="muted pad">{buses.length ? "No bus with that number." : "No buses are registered yet."}</p>}
      <ul className="paxlist">{shown.map((b) => {
        const st = b.online ? b.status : "offline";
        const gs = gpsState(b.location, now);
        return (
          <li key={b.bus_id} className={`paxcard ${b.bus_id === sel ? "picked" : ""}`} style={{ borderLeftColor: statusColor(st) }}>
            <button className="paxbtn" onClick={() => setSel(b.bus_id)} aria-label={`Show ${b.bus_number} on the map`}>
              <div className="paxtop"><div><strong className="paxnum">{b.bus_number}</strong><span className="muted"> {b.route_name || "No route"}</span></div></div>
              {b.online ? <OccupancyBar passengers={b.passengers} capacity={b.capacity} status={b.status} statusLabel={b.status_label} /> : <p className="muted">This bus is not sending data right now (not in service).</p>}
              <div className="paxmeta small muted">
                <span>Count updated {b.last_count_at ? timeAgo(b.last_count_at, now) : "never"}</span>
                <span>{b.location ? <>Location {timeAgo(b.location.recorded_at, now)}{gs === "stale" ? " (old)" : ""}{b.location.simulated ? " - TEST location (simulated)" : ""}</> : "No location yet"}</span>
              </div>
            </button>
          </li>);
      })}</ul>
      <footer className="paxfoot">
        {STATUS.free && null}
        This is a responsive web app for phones and computers (not a native Android app). On Android, open the browser menu and choose "Add to Home screen".
      </footer>
    </div>
  );
}
