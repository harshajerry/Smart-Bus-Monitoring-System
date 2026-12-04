import { useEffect, useState } from "react";
import ActivityFeed, { KIND_TEXT } from "../components/ActivityFeed";
import Shell from "../components/Shell";
import { useFleet } from "../fleet";
import { useSession } from "../session";

const toIso = (local) => (local ? new Date(local).toISOString() : undefined);

export default function Activity() {
  const { api } = useSession();
  const { buses, activity: liveRows } = useFleet();
  const [f, setF] = useState({ busId: "", type: "", from: "", to: "", limit: 200 });
  const [rows, setRows] = useState([]);
  const [err, setErr] = useState(null);
  const [loading, setLoading] = useState(true);
  const newest = liveRows[0]?.id; // a new live event arrives -> reload the filtered list

  useEffect(() => {
    let alive = true;
    const load = () => api.activity({ busId: f.busId, type: f.type, from: toIso(f.from), to: toIso(f.to), limit: f.limit })
      .then((r) => { if (alive) { setRows(r); setErr(null); setLoading(false); } }).catch((e) => alive && (setErr(e.message), setLoading(false)));
    load();
    const t = setInterval(load, 10000);
    return () => { alive = false; clearInterval(t); };
  }, [api, f, newest]);

  const set = (p) => setF((o) => ({ ...o, ...p }));
  return (
    <Shell>
      <main className="analytics">
        {err && <div className="banner err" role="alert">{err}</div>}
        <section className="panel">
          <h2>Activity log ({rows.length})</h2>
          <div className="formrow">
            <label>Bus<select value={f.busId} onChange={(e) => set({ busId: e.target.value })}><option value="">All buses</option>{buses.map((b) => <option key={b.bus_id} value={b.bus_id}>{b.bus_number}</option>)}</select></label>
            <label>Event type<select value={f.type} onChange={(e) => set({ type: e.target.value })}><option value="">All events</option>{Object.entries(KIND_TEXT).map(([k, v]) => <option key={k} value={k}>{v}</option>)}</select></label>
            <label>From<input type="datetime-local" value={f.from} onChange={(e) => set({ from: e.target.value })} /></label>
            <label>To<input type="datetime-local" value={f.to} onChange={(e) => set({ to: e.target.value })} /></label>
            <label>Show<select value={f.limit} onChange={(e) => set({ limit: +e.target.value })}><option value={100}>100</option><option value={200}>200</option><option value={500}>500</option><option value={1000}>1000</option></select></label>
            <button className="btn" onClick={() => setF({ busId: "", type: "", from: "", to: "", limit: 200 })}>Clear filters</button>
          </div>
          {loading ? <p className="muted">Loading...</p> : <ActivityFeed rows={rows} buses={buses} />}
        </section>
      </main>
    </Shell>
  );
}
