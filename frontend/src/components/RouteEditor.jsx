import { useState } from "react";
import L from "leaflet";
import { MapContainer, Marker, Polyline, TileLayer, useMapEvents } from "react-leaflet";

function ClickToAdd({ onAdd }) {
  useMapEvents({ click: (e) => onAdd(e.latlng) });
  return null;
}
const numIcon = (n) => L.divIcon({ className: "", html: `<div class="pin stop">${n}</div>`, iconSize: [30, 30], iconAnchor: [15, 15] });

export default function RouteEditor({ api, route, onDone, onCancel }) {
  const isNew = !route;
  const [id, setId] = useState(route?.route_id || "");
  const [name, setName] = useState(route?.name || "");
  const [stops, setStops] = useState(route?.stops?.length ? route.stops.map((s) => ({ ...s })) : []);
  const [err, setErr] = useState("");
  const [busy, setBusy] = useState(false);

  const add = (ll) => setStops((s) => [...s, { name: `Stop ${s.length + 1}`, lat: +ll.lat.toFixed(6), lon: +ll.lng.toFixed(6) }]);
  const patch = (i, p) => setStops((s) => s.map((x, k) => (k === i ? { ...x, ...p } : x)));
  const remove = (i) => setStops((s) => s.filter((_, k) => k !== i));
  const move = (i, d) => setStops((s) => { const a = [...s], j = i + d; if (j < 0 || j >= a.length) return a; [a[i], a[j]] = [a[j], a[i]]; return a; });

  async function save() {
    setErr("");
    if (isNew && !/^[A-Za-z0-9_-]+$/.test(id)) return setErr("Route ID: use letters, digits, - or _ only (for example R3).");
    if (!name.trim()) return setErr("Give the route a name.");
    if (stops.length < 2) return setErr("Click on the map to add at least 2 stops.");
    const body = { name: name.trim(), stops: stops.map((s) => ({ name: s.name.trim() || "Stop", lat: +s.lat, lon: +s.lon })) };
    setBusy(true);
    try { await (isNew ? api.createRoute({ route_id: id, ...body }) : api.updateRoute(route.route_id, body)); onDone(); }
    catch (e) { setErr(e.message); } finally { setBusy(false); }
  }

  const center = stops.length ? [stops[0].lat, stops[0].lon] : [12.92, 77.6];
  return (
    <section className="panel editor">
      <h2>{isNew ? "Add a new route" : `Edit route ${route.route_id}`}</h2>
      <div className="formrow">
        <label>Route ID<input value={id} onChange={(e) => setId(e.target.value)} disabled={!isNew} placeholder="R3" /></label>
        <label className="grow">Route name<input value={name} onChange={(e) => setName(e.target.value)} placeholder="Silk Board - Electronic City" /></label>
      </div>
      <p className="muted small">Click on the map to add stops in travel order. The route line is drawn through the stops.</p>
      <div className="mapbox editmap">
        <MapContainer center={center} zoom={12} style={{ height: "100%", width: "100%" }}>
          <TileLayer attribution='&copy; OpenStreetMap contributors' url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png" />
          <ClickToAdd onAdd={add} />
          {stops.length > 1 && <Polyline positions={stops.map((s) => [s.lat, s.lon])} pathOptions={{ color: "#0e7c86", weight: 4 }} />}
          {stops.map((s, i) => <Marker key={i} position={[s.lat, s.lon]} icon={numIcon(i + 1)} />)}
        </MapContainer>
      </div>
      <div className="tablewrap">
        <table>
          <thead><tr><th>#</th><th>Stop name</th><th>Latitude</th><th>Longitude</th><th /></tr></thead>
          <tbody>
            {stops.map((s, i) => (
              <tr key={i}>
                <td>{i + 1}</td>
                <td><input value={s.name} onChange={(e) => patch(i, { name: e.target.value })} aria-label={`Stop ${i + 1} name`} /></td>
                <td><input type="number" step="0.000001" value={s.lat} onChange={(e) => patch(i, { lat: e.target.value })} aria-label="Latitude" /></td>
                <td><input type="number" step="0.000001" value={s.lon} onChange={(e) => patch(i, { lon: e.target.value })} aria-label="Longitude" /></td>
                <td className="nowrap">
                  <button className="btn ghost" onClick={() => move(i, -1)} aria-label="Move up">Up</button>
                  <button className="btn ghost" onClick={() => move(i, 1)} aria-label="Move down">Down</button>
                  <button className="btn ghost" onClick={() => remove(i)} aria-label="Remove stop">Remove</button>
                </td>
              </tr>
            ))}
            {stops.length === 0 && <tr><td colSpan={5} className="muted">No stops yet. Click on the map.</td></tr>}
          </tbody>
        </table>
      </div>
      {err && <p className="error" role="alert">{err}</p>}
      <div className="row">
        <button className="btn primary" onClick={save} disabled={busy}>{busy ? "Saving..." : "Save route"}</button>
        <button className="btn" onClick={onCancel}>Cancel</button>
      </div>
    </section>
  );
}
