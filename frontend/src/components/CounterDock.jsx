import { Link, useLocation } from "react-router-dom";
import { useCounter } from "../counter/CounterProvider";
import CanvasMount from "./CanvasMount";
import StatusPill from "./StatusPill";

// Small live view that stays on every page while the camera / GPS tracking is running.
export default function CounterDock() {
  const c = useCounter();
  const loc = useLocation();
  if (!c) return null;
  const running = c.cam.state === "running";
  const trouble = c.cam.state === "disconnected" || c.cam.state === "error";
  if ((!running && !trouble && c.gps.mode === "off") || ["/camera", "/login", "/passenger"].includes(loc.pathname)) return null;
  const o = c.bus?.occupancy;
  return (
    <aside className="dock" aria-label="Live tracking">
      <div className="dockhead"><span className={`rec ${running ? "" : "bad"}`} aria-hidden />
        {running ? "Tracking is ON" : trouble ? "Camera problem" : "GPS tracking"} - {c.bus ? c.bus.bus_number : "no bus selected"}</div>
      {running && <CanvasMount className="dockcanvas" />}
      {trouble && <p className="error small">{c.cam.error}</p>}
      {running && (
        <div className="dockstats">
          <span><b>{c.view.visible}</b> seen</span>
          <span><b>{o ? o.passengers : c.view.localCount}</b>/{o ? o.capacity : 50} inside</span>
          <span className="in">+{o ? o.entered : c.view.localEntered}</span><span className="out">-{o ? o.exited : c.view.localExited}</span>
          {o && <StatusPill status={o.status} label={o.status_label} />}
        </div>
      )}
      {running && <div className={`small ${c.send.error ? "error" : c.send.queued ? "warnc" : "okc"}`}>
        {c.send.error || (c.send.queued ? `${c.send.queued} event(s) waiting to be sent` : c.canSend ? "Counts are being saved" : "Not saved (no bus / viewer account)")}</div>}
      {c.gps.mode !== "off" && <div className="small">{c.gps.mode === "simulated" ? "TEST GPS (simulated)" : "GPS"}: {c.gps.fix ? `${c.gps.fix.lat.toFixed(5)}, ${c.gps.fix.lon.toFixed(5)}` : "waiting for a location..."}{c.gps.error ? ` - ${c.gps.error}` : ""}</div>}
      <div className="row"><Link className="btn" to="/camera">Open camera page</Link>{running && <button className="btn" onClick={c.stopCamera}>Stop</button>}</div>
    </aside>
  );
}
