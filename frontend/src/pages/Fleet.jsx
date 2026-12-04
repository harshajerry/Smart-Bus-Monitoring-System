import { useState } from "react";
import RouteEditor from "../components/RouteEditor";
import Shell from "../components/Shell";
import StatusPill from "../components/StatusPill";
import { useFleet } from "../fleet";
import { useSession } from "../session";
import { timeAgo } from "../util";

export default function Fleet() {
  const { api, isAdmin } = useSession();
  const { buses, routes, refresh } = useFleet();
  const [msg, setMsg] = useState({ ok: "", err: "" });
  const [nb, setNb] = useState({ bus_id: "", bus_number: "", route_id: "", capacity: 50 });
  const [editId, setEditId] = useState(null);
  const [draft, setDraft] = useState({});
  const [editor, setEditor] = useState(null); // null | "new" | route
  const [key, setKey] = useState(null);       // a freshly created device key (shown once)

  const run = async (fn, ok) => {
    setMsg({ ok: "", err: "" });
    try { const r = await fn(); setMsg({ ok, err: "" }); refresh(); return r; } catch (e) { setMsg({ ok: "", err: e.message }); return null; }
  };
  const addBus = async (e) => {
    e.preventDefault();
    const r = await run(() => api.registerBus({ bus_id: nb.bus_id.trim(), bus_number: nb.bus_number.trim() || null, route_id: nb.route_id || null, capacity: +nb.capacity }), `Bus ${nb.bus_id} registered.`);
    if (r) setNb({ bus_id: "", bus_number: "", route_id: "", capacity: 50 });
  };
  const saveBus = async (id) => { if (await run(() => api.updateBus(id, { bus_number: draft.bus_number, route_id: draft.route_id || null, capacity: +draft.capacity }), `Bus ${id} updated.`)) setEditId(null); };
  const delBus = (b) => window.confirm(`Delete bus ${b.bus_number} (${b.bus_id}) and ALL its history?`) && run(() => api.deleteBus(b.bus_id), `Bus ${b.bus_id} deleted.`);
  const delRoute = (r) => window.confirm(`Delete route ${r.route_id} - ${r.name}?`) && run(() => api.deleteRoute(r.route_id), `Route ${r.route_id} deleted.`);
  const makeKey = async (b) => {
    if (b.has_device_key && !window.confirm("This bus already has a device key. Creating a new one stops the old key from working. Continue?")) return;
    const r = await run(() => api.createDeviceKey(b.bus_id), `Device key created for ${b.bus_number}.`);
    if (r) setKey({ bus: b, key: r.device_key });
  };
  const host = `http://${window.location.hostname}:8000`;

  return (
    <Shell>
      <main className="analytics">
        {!isAdmin && <div className="banner">You are a read-only viewer. Sign in as admin to add or change buses and routes.</div>}
        {msg.ok && <div className="banner ok" role="status">{msg.ok}</div>}
        {msg.err && <div className="banner err" role="alert">{msg.err}</div>}

        {key && (
          <section className="panel keybox">
            <h2>Device key for {key.bus.bus_number}</h2>
            <p><b>Copy it now: it is shown only once.</b> Only a scrambled (hashed) copy is stored.</p>
            <code className="bigcode">{key.key}</code>
            <p className="small">A GPS tracker app or module sends the bus location to <code>{host}/api/v1/device/gps</code> with the header <code>X-Device-Key: {key.key}</code>. For apps that can only call a link: <code>{host}/api/v1/device/gps?lat=%LAT&amp;lon=%LON&amp;acc=%ACC&amp;speed=%SPD&amp;time=%TIMESTAMP&amp;key={key.key}</code> (see the README, speed in m/s). Keep the key secret; use https outside your own Wi-Fi.</p>
            <button className="btn" onClick={() => setKey(null)}>I have copied it</button>
          </section>
        )}

        {isAdmin && (
          <section className="panel">
            <h2>Register a new bus</h2>
            <form className="formrow" onSubmit={addBus}>
              <label>Bus ID (system)<input value={nb.bus_id} onChange={(e) => setNb({ ...nb, bus_id: e.target.value })} placeholder="BUS004" required pattern="[A-Za-z0-9_\-]+" title="Letters, digits, - and _" /></label>
              <label className="grow">Bus number<input value={nb.bus_number} onChange={(e) => setNb({ ...nb, bus_number: e.target.value })} placeholder="KA-01-F-1234" /></label>
              <label>Route<select value={nb.route_id} onChange={(e) => setNb({ ...nb, route_id: e.target.value })}><option value="">No route yet</option>{routes.map((r) => <option key={r.route_id} value={r.route_id}>{r.route_id} - {r.name}</option>)}</select></label>
              <label>Capacity<input type="number" min="1" max="500" value={nb.capacity} onChange={(e) => setNb({ ...nb, capacity: e.target.value })} /></label>
              <button className="btn primary">Register bus</button>
            </form>
            <p className="muted small">The Bus ID is permanent. The bus number (shown to passengers) and the route can be edited at any time.</p>
          </section>
        )}

        <section className="panel">
          <h2>Buses ({buses.length})</h2>
          <div className="tablewrap tall"><table>
            <thead><tr><th>Bus ID</th><th>Bus number</th><th>Route</th><th>Capacity</th><th>Now</th><th>GPS device key</th>{isAdmin && <th />}</tr></thead>
            <tbody>{buses.map((b) => editId === b.bus_id ? (
              <tr key={b.bus_id}>
                <td>{b.bus_id}</td>
                <td><input value={draft.bus_number} onChange={(e) => setDraft({ ...draft, bus_number: e.target.value })} aria-label="Bus number" /></td>
                <td><select value={draft.route_id} onChange={(e) => setDraft({ ...draft, route_id: e.target.value })}><option value="">No route</option>{routes.map((r) => <option key={r.route_id} value={r.route_id}>{r.route_id} - {r.name}</option>)}</select></td>
                <td><input type="number" min="1" max="500" value={draft.capacity} onChange={(e) => setDraft({ ...draft, capacity: e.target.value })} aria-label="Capacity" /></td>
                <td /><td />
                <td className="nowrap"><button className="btn primary" onClick={() => saveBus(b.bus_id)}>Save</button> <button className="btn" onClick={() => setEditId(null)}>Cancel</button></td>
              </tr>
            ) : (
              <tr key={b.bus_id}>
                <td>{b.bus_id}</td><td><strong>{b.bus_number}</strong></td>
                <td>{b.route_id ? `${b.route_id} - ${b.route_name || "?"}` : <span className="muted">none</span>}</td>
                <td>{b.occupancy.capacity}</td>
                <td>{b.online ? <><b>{b.occupancy.passengers}/{b.occupancy.capacity}</b> <StatusPill status={b.occupancy.status} label={b.occupancy.status_label} /></> : <span className="muted">offline{b.last_seen_at ? ` (${timeAgo(b.last_seen_at)})` : ""}</span>}</td>
                <td>{b.has_device_key ? "created" : <span className="muted">none</span>}</td>
                {isAdmin && <td className="nowrap">
                  <button className="btn" onClick={() => { setEditId(b.bus_id); setDraft({ bus_number: b.bus_number, route_id: b.route_id || "", capacity: b.occupancy.capacity }); }}>Edit</button>{" "}
                  <button className="btn" onClick={() => makeKey(b)}>{b.has_device_key ? "New key" : "Create key"}</button>{" "}
                  <button className="btn ghost" onClick={() => delBus(b)}>Delete</button></td>}
              </tr>))}
              {buses.length === 0 && <tr><td colSpan={7} className="muted">No buses yet.</td></tr>}</tbody>
          </table></div>
        </section>

        {editor ? (
          <RouteEditor api={api} route={editor === "new" ? null : editor} onCancel={() => setEditor(null)} onDone={() => { setEditor(null); setMsg({ ok: "Route saved.", err: "" }); refresh(); }} />
        ) : (
          <section className="panel">
            <div className="row between wrap"><h2>Routes ({routes.length})</h2>{isAdmin && <button className="btn primary" onClick={() => setEditor("new")}>Add route</button>}</div>
            <div className="tablewrap"><table>
              <thead><tr><th>Route</th><th>Stops</th><th>Buses on this route</th>{isAdmin && <th />}</tr></thead>
              <tbody>{routes.map((r) => (
                <tr key={r.route_id}>
                  <td><strong>{r.route_id}</strong> - {r.name}</td>
                  <td>{r.stops.map((s) => s.name).join(" > ")}</td>
                  <td>{r.buses.map((b) => b.bus_number).join(", ") || <span className="muted">none</span>}</td>
                  {isAdmin && <td className="nowrap"><button className="btn" onClick={() => setEditor(r)}>Edit</button> <button className="btn ghost" onClick={() => delRoute(r)}>Delete</button></td>}
                </tr>))}
                {routes.length === 0 && <tr><td colSpan={4} className="muted">No routes yet. Add one, then assign buses to it.</td></tr>}</tbody>
            </table></div>
          </section>
        )}
      </main>
    </Shell>
  );
}
