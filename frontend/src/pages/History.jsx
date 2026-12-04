import { useEffect, useMemo, useState } from "react";
import { Bar, BarChart, CartesianGrid, Legend, Line, LineChart, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import BusMap from "../components/BusMap";
import Shell from "../components/Shell";
import { useFleet } from "../fleet";
import { publicApi } from "../api";
import { useSession } from "../session";
import { fmtDateTime, fmtHour } from "../util";

const RANGES = { 1: "Last hour", 6: "Last 6 hours", 24: "Last 24 hours", 168: "Last 7 days" };

export default function History() {
  const { api, isAdmin } = useSession();
  const { buses, routes, refresh } = useFleet();
  const [busId, setBusId] = useState("");
  const [hours, setHours] = useState(24);
  const [data, setData] = useState({ events: [], hourly: { points: [] }, journeys: [], trail: [] });
  const [limits, setLimits] = useState(null);
  const [err, setErr] = useState(null);
  const [tick, setTick] = useState(0);
  const bus = buses.find((b) => b.bus_id === busId);

  useEffect(() => { if (!busId && buses.length) setBusId(buses[0].bus_id); }, [buses, busId]);
  useEffect(() => { if (bus) publicApi.config(bus.occupancy.capacity).then(setLimits).catch(() => {}); }, [bus?.occupancy?.capacity]); // eslint-disable-line

  useEffect(() => {
    if (!busId) return undefined;
    let alive = true;
    const from = new Date(Date.now() - hours * 3600000).toISOString();
    Promise.all([api.passengerHistory(busId, from, undefined, 5000), api.hourly(hours, busId), api.journeys(busId, 50), api.routeHistory(busId, from)])
      .then(([events, hourly, journeys, trail]) => alive && (setData({ events, hourly, journeys, trail }), setErr(null))).catch((e) => alive && setErr(e.message));
    return () => { alive = false; };
  }, [api, busId, hours, tick]);

  const counts = useMemo(() => data.events.filter((e) => e.applied).map((e) => ({ t: new Date(e.occurred_at).getTime(), n: e.count_after })), [data.events]);
  const hourly = data.hourly.points.map((p) => ({ t: fmtHour(p.hour), Entries: p.entries, Exits: p.exits }));
  const cap = bus?.occupancy.capacity || 50;
  const bounds = limits ? limits.categories.slice(0, 3).map((c) => c.max) : [];
  const trail = data.trail.map((p) => [p.lat, p.lon]);
  const simulatedPoints = data.trail.filter((p) => p.simulated).length;
  const act = async (fn) => { try { await fn(); setTick((x) => x + 1); refresh(); } catch (e) { setErr(e.message); } };

  return (
    <Shell>
      <main className="analytics">
        {err && <div className="banner err" role="alert">{err}</div>}
        <section className="panel">
          <div className="row between wrap">
            <h2>Passenger history</h2>
            <div className="formrow">
              <label>Bus<select value={busId} onChange={(e) => setBusId(e.target.value)}>{buses.map((b) => <option key={b.bus_id} value={b.bus_id}>{b.bus_number}</option>)}</select></label>
              <label>Period<select value={hours} onChange={(e) => setHours(+e.target.value)}>{Object.entries(RANGES).map(([h, l]) => <option key={h} value={h}>{l}</option>)}</select></label>
              <button className="btn" onClick={() => setTick((x) => x + 1)}>Reload</button>
            </div>
          </div>
          {counts.length < 2 ? <p className="muted">No passenger changes recorded in this period yet.</p> : (
            <div className="chart"><ResponsiveContainer>
              <LineChart data={counts}><CartesianGrid strokeDasharray="3 3" stroke="#d9dee3" />
                <XAxis dataKey="t" type="number" scale="time" domain={["dataMin", "dataMax"]} tickFormatter={(t) => new Date(t).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })} />
                <YAxis domain={[0, cap]} /><Tooltip labelFormatter={(t) => new Date(t).toLocaleString()} formatter={(v) => [v, "Passengers inside"]} />
                {bounds.map((b, i) => <ReferenceLine key={i} y={b} stroke={["#1e9e5a", "#7cb518", "#e3a008"][i]} strokeDasharray="4 4" label={{ value: ["Free", "Less", "Medium"][i] + " up to " + b, fontSize: 11, position: "insideTopRight" }} />)}
                <Line type="stepAfter" dataKey="n" stroke="#0e7c86" strokeWidth={2} dot={false} isAnimationActive={false} /></LineChart></ResponsiveContainer></div>)}
        </section>

        <section className="panel">
          <h2>Entries and exits per hour</h2>
          {hourly.length === 0 ? <p className="muted">Nothing counted in this period.</p> : (
            <div className="chart"><ResponsiveContainer><BarChart data={hourly}><CartesianGrid strokeDasharray="3 3" stroke="#d9dee3" /><XAxis dataKey="t" /><YAxis allowDecimals={false} /><Tooltip /><Legend />
              <Bar dataKey="Entries" fill="#1e9e5a" /><Bar dataKey="Exits" fill="#e3a008" /></BarChart></ResponsiveContainer></div>)}
        </section>

        <section className="panel">
          <div className="row between wrap"><h2>Journeys</h2>
            {isAdmin && bus && (bus.active_journey ? <button className="btn" onClick={() => act(() => api.endJourney(bus.active_journey.id))}>End current journey</button> : <button className="btn primary" onClick={() => act(() => api.startJourney(bus.bus_id))}>Start a journey</button>)}</div>
          {data.journeys.length === 0 ? <p className="muted">No journeys yet. A journey records entries, exits and the peak load of one trip.</p> : (
            <div className="tablewrap"><table><thead><tr><th>Started</th><th>Ended</th><th>Route</th><th>Start</th><th>Entered</th><th>Left</th><th>Peak</th><th>End</th></tr></thead>
              <tbody>{data.journeys.map((j) => (
                <tr key={j.id}><td className="nowrap">{fmtDateTime(j.started_at)}</td><td className="nowrap">{j.active ? <b className="okc">in progress</b> : fmtDateTime(j.ended_at)}</td>
                  <td>{routes.find((r) => r.route_id === j.route_id)?.name || j.route_id || "-"}</td><td>{j.start_passengers}</td><td>{j.entries}</td><td>{j.exits}</td><td><b>{j.peak_passengers}</b></td><td>{j.end_passengers ?? "-"}</td></tr>))}</tbody></table></div>)}
        </section>

        <section className="panel">
          <h2>Route travelled</h2>
          {trail.length < 2 ? <p className="muted">No GPS positions stored for this period.</p> : (
            <>
              {simulatedPoints > 0 && <p className="simwarn">{simulatedPoints} of {data.trail.length} points were SIMULATED test coordinates, not a real bus route.</p>}
              <div className="mapbox"><BusMap markers={[]} routes={routes} trail={trail} /></div>
              <p className="muted small">{data.trail.length} stored GPS points from {fmtDateTime(data.trail[0].recorded_at)} to {fmtDateTime(data.trail[data.trail.length - 1].recorded_at)}.</p>
            </>)}
        </section>
      </main>
    </Shell>
  );
}
