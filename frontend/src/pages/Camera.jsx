import { useEffect, useState } from "react";
import CanvasMount from "../components/CanvasMount";
import OccupancyBar from "../components/OccupancyBar";
import Shell from "../components/Shell";
import { useCounter } from "../counter/CounterProvider";
import { useFleet } from "../fleet";
import { useNow } from "../hooks/useNow";
import { classify, statusLabel } from "../occupancy";
import { useSession } from "../session";

export default function Camera() {
  const { api, isAdmin } = useSession();
  const c = useCounter();
  const { buses } = useFleet();
  const now = useNow(1000);
  const { s, update, cam, model, view, send, gps, bus } = c;
  const [manual, setManual] = useState("");
  const [msg, setMsg] = useState(null);

  // the camera starts when this page opens and KEEPS RUNNING when you go to another page
  useEffect(() => { if (c.cam.state === "stopped") c.startCamera(c.deviceId); }, []); // eslint-disable-line

  const horiz = s.orientation === "horizontal";
  const dirs = horiz ? ["down", "up"] : ["right", "left"];
  const o = bus?.occupancy;
  const capacity = o ? o.capacity : 50;
  const passengers = o ? o.passengers : view.localCount;
  const status = o ? o.status : classify(passengers, capacity);
  const gpsAge = gps.fix ? Math.round((now - gps.fix.at) / 1000) : null;

  async function adjust(reset) {
    setMsg(null);
    try {
      await api.adjustCount(c.busId, { passengers: reset ? 0 : +manual, reset_totals: reset, reason: reset ? "counter reset by operator" : "manual correction" });
      setManual(""); setMsg({ ok: reset ? "Count and totals reset to 0." : "Count corrected." });
    } catch (e) { setMsg({ err: e.message }); }
  }

  return (
    <Shell>
      <div className="banner">Passenger counting works only while the camera is running and this app stays open in the browser. Navigating between pages is fine; closing the browser tab or window, putting the computer to sleep, or unplugging the camera stops the counting.</div>
      {c.tabHidden && cam.state === "running" && <div className="banner err" role="alert">This browser tab is hidden. Browsers slow down hidden tabs, so counting can miss people. Keep this tab visible (or use the small live view on another page).</div>}
      {!isAdmin && <div className="banner err">You are a read-only viewer: the camera can be tested, but counts are not saved. Sign in as admin to save them.</div>}
      <main className="camlayout">
        <section className="camstage">
          <div className="stage">
            <CanvasMount />
            {cam.state !== "running" && (
              <div className="overlaymsg">
                {cam.state === "starting" && <p>Starting camera... allow camera access when the browser asks.</p>}
                {cam.state === "stopped" && <><p>The camera is stopped. Passengers are NOT being counted.</p><button className="btn primary" onClick={() => c.startCamera(c.deviceId, true)}>Start camera</button></>}
                {cam.state === "disconnected" && <p className="error">{cam.error}</p>}
                {cam.state === "error" && <><p className="error">{cam.error}</p><button className="btn primary" onClick={() => c.startCamera(c.deviceId, true)}>Try again</button></>}
              </div>
            )}
            {c.flash && <div className={`flash ${c.flash.kind}`}>{c.flash.kind === "entry" ? "ENTRY  +1" : "EXIT  -1"}</div>}
          </div>
          <div className="statusline" aria-live="polite">
            <span className={`dotl ${cam.state === "running" ? "ok" : "bad"}`} />Camera: <b>{{ running: "running", starting: "starting", stopped: "stopped", disconnected: "disconnected - reconnecting", error: "problem" }[cam.state]}</b>
            <span className="sep" />Detector: <b>{model.state === "ready" ? `ready, ${view.fps} frames/s` : model.state === "loading" ? "loading (internet needed the first time)" : model.state === "error" ? "failed" : "idle"}</b>
            <span className="sep" />In view: <b>{view.visible}</b>{view.avgConfidence != null && <> (average confidence <b>{Math.round(view.avgConfidence * 100)}%</b>)</>}
          </div>
          {model.state === "error" && <p className="error" role="alert">Could not load the person detector: {model.error}. Check your internet connection and reload the page.</p>}
          <p className="muted small">Walk across the green line: {horiz ? "top to bottom" : "left to right"} = entry, the other way = exit. The red dot is the point that must cross the line. Green box = person on the inside, blue = outside. The video stays in this browser; only crossing events are sent.</p>

          <div className="panel">
            <h2>People being tracked now ({view.tracks.length})</h2>
            {view.tracks.length === 0 ? <p className="muted">Nobody in view.</p> : (
              <div className="tablewrap"><table><thead><tr><th>Person</th><th>Position</th><th>Detection confidence</th></tr></thead>
                <tbody>{view.tracks.map((t) => <tr key={t.id}><td><strong>Person {t.id}</strong></td><td>{t.where}</td><td>{t.score}%</td></tr>)}</tbody></table></div>)}
          </div>
          <div className="panel">
            <h2>Crossing log</h2>
            {c.log.length === 0 ? <p className="muted">Each person who crosses the line appears here with the tracking number.</p> : (
              <ul className="evlist">{c.log.map((e, i) => (
                <li key={i} className={e.kind}><span className="tag">{e.kind === "entry" ? "ENTRY +1" : "EXIT -1"}</span> Person {e.id}{e.confidence != null ? ` (${Math.round(e.confidence * 100)}%)` : ""} - {e.sent ? "sent to the server" : "not saved (test only)"}<time>{e.at.toLocaleTimeString()}</time></li>))}</ul>)}
          </div>
        </section>

        <aside className="side">
          <section className="panel">
            <div className="tiles four">
              <div><b>{view.visible}</b><span>Visible now</span></div>
              <div><b>{o ? o.entered : view.localEntered}</b><span>Entered</span></div>
              <div><b>{o ? o.exited : view.localExited}</b><span>Exited</span></div>
              <div className="hl"><b>{Math.max(0, capacity - passengers)}</b><span>Seats free</span></div>
            </div>
            <OccupancyBar passengers={passengers} capacity={capacity} status={status} statusLabel={o ? o.status_label : statusLabel(status)} />
            {!bus && <p className="muted small">No bus selected: this is a local test counter, nothing is saved.</p>}
            <p className={send.error ? "error small" : send.queued ? "warnc small" : "okc small"} aria-live="polite">
              {send.error || (send.queued ? `${send.queued} event(s) waiting for the server (they will be sent again automatically)` : send.okAt ? `Saved on the server at ${send.okAt.toLocaleTimeString()}` : c.canSend ? "Waiting for the first crossing." : "")}</p>
            {send.notice && <p className="warnc small">{send.notice}</p>}
          </section>

          <section className="panel">
            <h2>Bus and camera</h2>
            <div className="filters">
              <label>Counting for bus
                <select value={c.busId} onChange={(e) => c.setBusId(e.target.value)}>
                  <option value="">None (local test only)</option>
                  {buses.map((b) => <option key={b.bus_id} value={b.bus_id}>{b.bus_number} ({b.bus_id}){b.route_id ? ` - ${b.route_id}` : ""}</option>)}
                </select></label>
              <label>Camera
                <select value={c.deviceId} onChange={(e) => { c.setDeviceId(e.target.value); c.startCamera(e.target.value, true); }}>
                  <option value="">Default camera</option>{c.devices.map((d, i) => <option key={d.deviceId || i} value={d.deviceId}>{d.label || `Camera ${i + 1}`}</option>)}</select></label>
              <div className="row">
                {cam.state === "running" ? <button className="btn" onClick={c.stopCamera}>Stop camera</button> : <button className="btn primary" onClick={() => c.startCamera(c.deviceId, true)}>Start camera</button>}
                <label className="check"><input type="checkbox" checked={s.mirror} onChange={(e) => update({ mirror: e.target.checked })} /> Mirror view</label>
              </div>
              <label>Send status to the dashboard every
                <select value={s.sendEvery} onChange={(e) => update({ sendEvery: +e.target.value })}><option value={2000}>2 seconds</option><option value={5000}>5 seconds</option></select></label>
            </div>
          </section>

          <section className="panel">
            <h2>GPS location of this bus</h2>
            <div className="radios">
              <label><input type="radio" name="gps" checked={gps.mode === "off"} onChange={() => c.setGpsMode("off")} /> Off</label>
              <label><input type="radio" name="gps" checked={gps.mode === "real"} disabled={!c.canSend} onChange={() => c.setGpsMode("real")} /> Real GPS of this phone / computer</label>
              <label><input type="radio" name="gps" checked={gps.mode === "simulated"} disabled={!c.canSend} onChange={() => c.setGpsMode("simulated")} /> Test mode: simulated route (fake positions)</label>
            </div>
            {!c.canSend && <p className="muted small">Select a bus and sign in as admin to send its location.</p>}
            {gps.mode === "simulated" && <p className="simwarn">TEST MODE: the bus moves along its route with made-up coordinates. They are labelled SIMULATED everywhere and are NOT the real position of the bus.</p>}
            {gps.mode !== "off" && (
              <div className="small">
                {gps.fix ? <p>{gps.fix.lat.toFixed(5)}, {gps.fix.lon.toFixed(5)} - accuracy {gps.fix.accuracy ?? "?"} m{gps.fix.speedKmh != null ? ` - ${Math.round(gps.fix.speedKmh)} km/h` : ""} - updated {gpsAge} s ago</p> : <p className="muted">Waiting for a location... allow location access when the browser asks.</p>}
                {gps.mode === "real" && gpsAge > 15 && <p className="warnc">No new GPS position for {gpsAge} s: the signal may be weak.</p>}
                {gps.notice && <p className="warnc">{gps.notice}</p>}
                {gps.sentAt && <p className="okc">Location saved on the server at {gps.sentAt.toLocaleTimeString()}</p>}
                {gps.sendError && <p className="error">{gps.sendError}</p>}
              </div>)}
            {gps.error && <p className="error small" role="alert">{gps.error}</p>}
            <p className="muted small">A laptop only knows its place roughly (Wi-Fi). For a real moving bus, open this page on an Android phone kept in the bus (https needed), or send the location from a GPS app / module (see the README).</p>
          </section>

          <section className="panel">
            <h2>Door setup</h2>
            <div className="filters">
              <label>Doors in the picture
                <select value={s.mode} onChange={(e) => update({ mode: e.target.value })}>
                  <option value="single">One door (people walk in and out through the same line)</option><option value="two">Two doors (separate entry and exit door)</option></select></label>
              {s.mode === "two" && <label className="check"><input type="checkbox" checked={s.swapDoors} onChange={(e) => update({ swapDoors: e.target.checked })} /> Swap: {horiz ? "left half = EXIT door, right half = ENTRY door" : "top half = EXIT door, bottom half = ENTRY door"}</label>}
              <label>Line direction
                <select value={s.orientation} onChange={(e) => update({ orientation: e.target.value })}><option value="horizontal">Horizontal line (people walk up / down in the picture)</option><option value="vertical">Vertical line (people walk left / right)</option></select></label>
              <label>People ENTER when moving
                <select value={s.enterIncreasing ? "a" : "b"} onChange={(e) => update({ enterIncreasing: e.target.value === "a" })}><option value="a">{dirs[0]}</option><option value="b">{dirs[1]}</option></select></label>
              {horiz && <label>Point that must cross the line (red dot)
                <select value={s.refPoint} onChange={(e) => update({ refPoint: e.target.value })}><option value="head">Head: top of the box (best near the camera)</option><option value="center">Centre of the body</option><option value="feet">Feet: bottom of the box (whole body visible)</option></select></label>}
              <label>Line position ({Math.round(s.linePos * 100)}%)<input type="range" min="15" max="85" value={s.linePos * 100} onChange={(e) => update({ linePos: +e.target.value / 100 })} /></label>
              <label>Detection confidence limit ({Math.round(s.minScore * 100)}%)<input type="range" min="30" max="90" value={s.minScore * 100} onChange={(e) => update({ minScore: +e.target.value / 100 })} /></label>
              <label>Detector<select value={s.modelBase} onChange={(e) => update({ modelBase: e.target.value })}><option value="lite_mobilenet_v2">Fast (recommended)</option><option value="mobilenet_v2">More accurate, slower</option></select></label>
            </div>
          </section>

          <section className="panel">
            <h2>Correct the count</h2>
            {isAdmin && bus ? (
              <>
                <div className="row wrap">
                  <label className="inline2">Passengers inside<input type="number" min="0" max={capacity} value={manual} onChange={(e) => setManual(e.target.value)} placeholder={String(passengers)} /></label>
                  <button className="btn" disabled={manual === ""} onClick={() => adjust(false)}>Set</button>
                  <button className="btn ghost" onClick={() => window.confirm("Set passengers, entered and exited back to 0?") && adjust(true)}>Reset to 0</button>
                </div>
                {msg?.ok && <p className="okc small">{msg.ok}</p>}{msg?.err && <p className="error small">{msg.err}</p>}
                <p className="muted small">Use this when the camera missed someone or to start a bus that already has passengers. The change is logged with your name.</p>
              </>
            ) : <><button className="btn" onClick={c.resetLocal}>Reset local test counter</button><p className="muted small">Select a bus (admin) to correct a real count.</p></>}
          </section>
        </aside>
      </main>
    </Shell>
  );
}
