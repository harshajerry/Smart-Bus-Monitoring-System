import { useEffect, useState } from "react";
import { CartesianGrid, Line, LineChart, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { useNow } from "../hooks/useNow";
import { useSession } from "../session";
import { CAMERA_TEXT, GPS_TEXT, fmtDateTime, fmtHour, timeAgo } from "../util";
import { gpsState } from "../markers";
import OccupancyBar from "./OccupancyBar";

const SOURCE = { BROWSER: "Phone / computer GPS", DEVICE: "GPS device", SIMULATED: "SIMULATED TEST" };

export default function BusDetails({ bus, onClose, refresh }) {
  const { api, isAdmin } = useSession();
  const now = useNow(1000);
  const [hist, setHist] = useState([]);
  const [err, setErr] = useState(null);
  const id = bus?.bus_id;

  useEffect(() => {
    if (!id) return undefined;
    let alive = true;
    const load = () => api.passengerHistory(id, new Date(Date.now() - 3600000).toISOString(), undefined, 1000)
      .then((h) => alive && (setHist(h.filter((e) => e.applied)), setErr(null))).catch((e) => alive && setErr(e.message));
    load();
    const t = setInterval(load, 10000);
    return () => { alive = false; clearInterval(t); };
  }, [id, api]);

  if (!bus) return <section className="panel details"><p className="muted">Select a bus on the map or in the list to see its details.</p></section>;
  const o = bus.occupancy, loc = bus.location, cam = bus.camera, st = gpsState(loc, now);
  const act = async (fn) => { try { await fn(); refresh?.(); } catch (e) { setErr(e.message); } };

  return (
    <section className="panel details" aria-live="polite">
      <div className="row between">
        <h2>{bus.bus_number} <span className="muted small">({bus.bus_id})</span></h2>
        <button className="btn ghost" onClick={onClose} aria-label="Close details">Close</button>
      </div>
      <p className="muted">{bus.route_name ? `Route: ${bus.route_name}` : "No route assigned"} - <b className={bus.online ? "okc" : ""}>{bus.online ? "Online" : "Offline"}</b></p>
      <OccupancyBar passengers={o.passengers} capacity={o.capacity} status={o.status} statusLabel={o.status_label} offline={!bus.online} />
      <div className="tiles">
        <div><b>{o.entered}</b><span>Entered</span></div><div><b>{o.exited}</b><span>Exited</span></div>
        <div><b>{o.available_seats}</b><span>Seats free</span></div>
      </div>

      <h3>Camera and passenger counting</h3>
      <dl className="kv">
        <dt>Camera</dt><dd className={cam.health === "active" ? "okc" : cam.health === "never" ? "" : "error"}>{CAMERA_TEXT[cam.health] || cam.health}{cam.state && cam.state !== "NONE" ? ` (${cam.state.toLowerCase()})` : ""}</dd>
        <dt>Detection</dt><dd>{cam.detection_state ? cam.detection_state.toLowerCase().replace("_", " ") : "-"}{cam.fps != null ? ` - ${cam.fps} frames/s` : ""}</dd>
        <dt>People in view</dt><dd>{cam.people_visible ?? "-"}{cam.avg_confidence != null ? ` (confidence ${Math.round(cam.avg_confidence * 100)}%)` : ""}</dd>
        <dt>Camera signal</dt><dd>{cam.last_heartbeat ? timeAgo(cam.last_heartbeat, now) : "never"}</dd>
        {cam.error && <><dt>Error</dt><dd className="error">{cam.error}</dd></>}
        <dt>Last count update</dt><dd>{bus.last_count_at ? `${timeAgo(bus.last_count_at, now)} (${fmtDateTime(bus.last_count_at)})` : "never"}</dd>
      </dl>

      <h3>GPS location</h3>
      {loc?.simulated && <p className="simwarn">TEST MODE: these coordinates are simulated. This is NOT the real position of the bus.</p>}
      <dl className="kv">
        <dt>GPS status</dt><dd className={st === "live" ? "okc" : st === "none" ? "" : "warnc"}>{GPS_TEXT[st] || st}</dd>
        {loc ? <>
          <dt>Position</dt><dd>{loc.lat.toFixed(5)}, {loc.lon.toFixed(5)}</dd>
          <dt>Source</dt><dd>{SOURCE[loc.source] || loc.source}</dd>
          <dt>Accuracy / speed</dt><dd>{loc.accuracy != null ? `${Math.round(loc.accuracy)} m` : "-"} / {loc.speed_kmh != null ? `${Math.round(loc.speed_kmh)} km/h` : "-"}</dd>
          <dt>Last location update</dt><dd>{timeAgo(loc.recorded_at, now)} ({fmtDateTime(loc.recorded_at)})</dd>
        </> : <><dt>Position</dt><dd className="muted">No location received yet</dd></>}
        <dt>Last signal from bus</dt><dd>{bus.last_seen_at ? timeAgo(bus.last_seen_at, now) : "never"}</dd>
      </dl>

      <h3>Journey</h3>
      {bus.active_journey ? (
        <p>Started {fmtDateTime(bus.active_journey.started_at)}: <b>{bus.active_journey.entries}</b> entered, <b>{bus.active_journey.exits}</b> left, peak <b>{bus.active_journey.peak_passengers}</b>.{" "}
          {isAdmin && <button className="btn" onClick={() => act(() => api.endJourney(bus.active_journey.id))}>End journey</button>}</p>
      ) : (
        <p className="muted">No journey in progress. {isAdmin && <button className="btn" onClick={() => act(() => api.startJourney(bus.bus_id))}>Start journey</button>}</p>
      )}

      <h3>Passengers, last 60 minutes</h3>
      {err && <p className="error">{err}</p>}
      {hist.length < 2 ? <p className="muted">Not enough counted passengers in the last hour yet.</p> : (
        <div className="chart small">
          <ResponsiveContainer>
            <LineChart data={hist.map((h) => ({ t: fmtHour(h.occurred_at), n: h.count_after }))} margin={{ left: -16, right: 8, top: 8 }}>
              <CartesianGrid strokeDasharray="3 3" stroke="#d9dee3" /><XAxis dataKey="t" minTickGap={40} fontSize={11} />
              <YAxis domain={[0, o.capacity]} fontSize={11} /><Tooltip formatter={(v) => [v, "Passengers"]} />
              <ReferenceLine y={Math.floor(o.capacity * 0.74)} stroke="#d64545" strokeDasharray="4 4" />
              <Line type="stepAfter" dataKey="n" stroke="#0e7c86" strokeWidth={2} dot={false} isAnimationActive={false} />
            </LineChart>
          </ResponsiveContainer>
        </div>
      )}
    </section>
  );
}
