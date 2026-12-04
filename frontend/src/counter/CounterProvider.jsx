// ONE shared camera + people-tracking + GPS service for the whole app.
// It lives above all pages, so counting keeps running while you look at other pages (it stops only when the browser tab is closed,
// the camera is stopped, or you log out). Passenger crossings are sent to the backend as events; the backend owns the count.
import { createContext, useCallback, useContext, useEffect, useRef, useState } from "react";
import { useFleet } from "../fleet";
import { useSession } from "../session";
import { newEventId } from "../util";
import { detectPeople, loadModel } from "../vision/detector";
import { DoorCounter } from "../vision/doorCounter";
import { drawOverlay } from "../vision/overlay";
import { CentroidTracker, nms } from "../vision/tracker";
import { EventQueue } from "./eventQueue";
import { pointAlong } from "./simulate";

const Ctx = createContext(null);
export const useCounter = () => useContext(Ctx);

export const DEFAULTS = { refPoint: "head", mode: "single", orientation: "horizontal", enterIncreasing: true, swapDoors: false,
  linePos: 0.5, minScore: 0.5, mirror: true, modelBase: "lite_mobilenet_v2", sendEvery: 2000 };
const KEY = "smartbus.counter.v3";
const WANT_KEY = "smartbus.camera.want";
const loadSaved = () => { try { return JSON.parse(localStorage.getItem(KEY)) || {}; } catch { return {}; } };

// one video element and one canvas shared by all pages
let _video = null, _canvas = null;
export function getVideo() {
  if (!_video) {
    _video = document.createElement("video");
    _video.muted = true; _video.playsInline = true; _video.setAttribute("playsinline", "");
    Object.assign(_video.style, { position: "fixed", left: "0", top: "0", width: "2px", height: "2px", opacity: "0", pointerEvents: "none" });
    document.body.appendChild(_video);
  }
  return _video;
}
export function getCanvas() {
  if (!_canvas) { _canvas = document.createElement("canvas"); _canvas.width = 640; _canvas.height = 360; _canvas.className = "livecanvas"; }
  return _canvas;
}

function friendlyCameraError(e) {
  if (e?.name === "NotAllowedError") return "Camera permission is blocked. Click the camera icon in the browser address bar and allow it. On a Mac also check System Settings > Privacy & Security > Camera for your browser.";
  if (e?.name === "NotFoundError") return "No camera was found on this computer.";
  if (e?.name === "NotReadableError") return "The camera is being used by another app or tab (Zoom, FaceTime ...). Close it and press Start camera.";
  return e?.message || "Could not start the camera.";
}

/** Only ONE tab / window may run the camera counter (Web Locks API). Resolves to a release function, or null when another tab has it. */
function acquireCameraLock() {
  if (!navigator.locks) return Promise.resolve(() => {});
  return new Promise((resolve) => {
    navigator.locks.request("smartbus-camera-counter", { ifAvailable: true }, (lock) => {
      if (!lock) { resolve(null); return undefined; }
      return new Promise((release) => resolve(() => release()));
    });
  });
}

export function CounterProvider({ children }) {
  const { api, isAdmin, authed } = useSession();
  const { buses, routes } = useFleet();
  const saved = useRef(loadSaved()).current;

  const [busId, setBusId] = useState(saved.busId || "");
  const [s, setS] = useState({ ...DEFAULTS, ...(saved.settings || {}) });
  const [cam, setCam] = useState({ state: "stopped", error: null });
  const [devices, setDevices] = useState([]);
  const [deviceId, setDeviceId] = useState("");
  const [model, setModel] = useState({ state: "idle", error: null });
  const [view, setView] = useState({ visible: 0, tracks: [], fps: 0, avgConfidence: null, localCount: 0, localEntered: 0, localExited: 0 });
  const [flash, setFlash] = useState(null);
  const [log, setLog] = useState([]);
  const [send, setSend] = useState({ queued: 0, okAt: null, error: null, notice: null });
  const [gps, setGps] = useState({ mode: "off", error: "", notice: "", fix: null, sentAt: null, sendError: null });
  const [tabHidden, setTabHidden] = useState(false);

  const bus = buses.find((b) => b.bus_id === busId) || null;
  const canSend = isAdmin && !!bus;

  // ---- refs (the loops below read the latest values from here)
  const apiRef = useRef(api), busIdRef = useRef(busId), canSendRef = useRef(canSend), sRef = useRef(s), routesRef = useRef(routes), busRef = useRef(bus);
  apiRef.current = api; busIdRef.current = busId; canSendRef.current = canSend; sRef.current = s; routesRef.current = routes; busRef.current = bus;
  const streamRef = useRef(null), startingRef = useRef(false), stoppingRef = useRef(false), modelRef = useRef(null), releaseRef = useRef(null);
  const counterRef = useRef(new DoorCounter({ capacity: 50, refPoint: s.refPoint, minGapMs: 600 }));
  const trackerRef = useRef(new CentroidTracker({ maxMissingMs: 2000 }));
  const tracksRef = useRef([]), fpsRef = useRef({ n: 0, t0: Date.now(), fps: 0 }), reconnectRef = useRef(null);
  const fixRef = useRef(null), postedRef = useRef(null), gpsErrRef = useRef(null), metersRef = useRef(0);
  const liveRef = useRef(view);
  liveRef.current = view;

  useEffect(() => { try { localStorage.setItem(KEY, JSON.stringify({ busId, settings: s })); } catch { /* ignore */ } }, [busId, s]);

  // ---------------------------------------------------------------- passenger events -> backend (retry-safe queue)
  const queueRef = useRef(null);
  if (!queueRef.current) {
    queueRef.current = new EventQueue({
      storage: typeof localStorage !== "undefined" ? localStorage : null,
      send: (id, e) => apiRef.current.passengerEvent(id, { event_id: e.eventId, type: e.type, track_id: e.trackId, confidence: e.confidence, occurred_at: e.occurredAt }),
      onResult: (id, e, result) => {
        const notice = result.accepted || result.duplicate ? null
          : result.reason === "BUS_FULL" ? "Entry ignored: the bus is already full." : result.reason === "BUS_EMPTY" ? "Exit ignored: the count is already 0." : null;
        setSend((x) => ({ ...x, queued: queueRef.current.size, okAt: new Date(), error: null, notice }));
        if (result.bus && busIdRef.current === id && queueRef.current.size === 0) counterRef.current.setInside(result.bus.occupancy.passengers);
      },
      onDropped: (id, e, err) => setSend((x) => ({ ...x, queued: queueRef.current.size, error: `The server refused one event: ${err.message}` })),
    });
  }
  const flushQueue = useCallback(async () => {
    if (!canSendRef.current) return;
    await queueRef.current.flush();
    setSend((x) => ({ ...x, queued: queueRef.current.size }));
  }, []);
  useEffect(() => {
    const t = setInterval(flushQueue, 3000);
    window.addEventListener("online", flushQueue);
    return () => { clearInterval(t); window.removeEventListener("online", flushQueue); };
  }, [flushQueue]);

  // the backend's count is the truth: follow it whenever nothing is waiting to be sent
  useEffect(() => {
    if (!bus) return;
    counterRef.current.configure({ capacity: bus.occupancy.capacity });
    if (queueRef.current.size === 0) counterRef.current.setInside(bus.occupancy.passengers);
  }, [bus?.occupancy?.passengers, bus?.occupancy?.capacity, busId]); // eslint-disable-line
  useEffect(() => { trackerRef.current.reset(); counterRef.current.reset(bus ? bus.occupancy.passengers : 0); }, [busId]); // eslint-disable-line
  useEffect(() => {
    counterRef.current.configure({ mode: s.mode, orientation: s.orientation, linePos: s.linePos, enterIncreasing: s.enterIncreasing, swapDoors: s.swapDoors, refPoint: s.refPoint });
  }, [s.mode, s.orientation, s.linePos, s.enterIncreasing, s.swapDoors, s.refPoint]);

  // ---------------------------------------------------------------- reporting camera status to the backend
  const report = useCallback((state, error) => {
    if (!canSendRef.current) return;
    const v = liveRef.current;
    apiRef.current.cameraStatus(busIdRef.current, {
      state, detection_state: modelRef.current ? (state === "RUNNING" ? "DETECTING" : "READY") : "LOADING_MODEL",
      fps: v.fps, avg_confidence: v.avgConfidence, people_visible: v.visible, error: error || null,
    }).catch(() => { /* the next heartbeat tries again */ });
  }, []);

  // ---------------------------------------------------------------- camera
  const dropStream = useCallback(() => {
    streamRef.current?.getTracks().forEach((t) => t.stop());
    streamRef.current = null;
    getVideo().srcObject = null;
    tracksRef.current = [];
  }, []);

  const openStream = useCallback(async (devId) => {
    if (!navigator.mediaDevices?.getUserMedia) throw new Error("This browser cannot open the camera here. Use http://localhost:5173 or an https:// address.");
    const size = { width: { ideal: 1280 }, height: { ideal: 720 } };
    const stream = await navigator.mediaDevices.getUserMedia({ audio: false, video: devId ? { deviceId: { exact: devId }, ...size } : size });
    streamRef.current = stream;
    const track = stream.getVideoTracks()[0];
    track.addEventListener("ended", () => {          // camera unplugged / taken by another app
      if (stoppingRef.current || streamRef.current !== stream) return;
      dropStream();
      setCam({ state: "disconnected", error: "The camera was disconnected. Trying to reconnect..." });
      report("DISCONNECTED", "Camera disconnected");
      scheduleReconnect();
    });
    const v = getVideo();
    v.srcObject = stream;
    await v.play();
    const list = await navigator.mediaDevices.enumerateDevices();
    setDevices(list.filter((d) => d.kind === "videoinput"));
  }, []); // eslint-disable-line

  const scheduleReconnect = useCallback(() => {
    clearTimeout(reconnectRef.current);
    reconnectRef.current = setTimeout(async () => {
      if (stoppingRef.current || streamRef.current || localStorage.getItem(WANT_KEY) !== "1") return;
      try {
        await openStream("");
        setCam({ state: "running", error: null });
        report("RUNNING", null);
      } catch { scheduleReconnect(); }
    }, 3000);
  }, [openStream, report]);

  const startCamera = useCallback(async (devId = "", force = false) => {
    if (!force && (startingRef.current || streamRef.current)) return;     // never two cameras at once
    startingRef.current = true;
    stoppingRef.current = false;
    clearTimeout(reconnectRef.current);
    dropStream();
    setCam({ state: "starting", error: null });
    try {
      if (releaseRef.current) { releaseRef.current(); releaseRef.current = null; }
      const release = await acquireCameraLock();
      if (!release) throw new Error("Camera counting is already running in another browser tab or window. Close that one first.");
      releaseRef.current = release;
      await openStream(devId);
      localStorage.setItem(WANT_KEY, "1");
      setCam({ state: "running", error: null });
      report("RUNNING", null);
    } catch (e) {
      dropStream();
      if (releaseRef.current) { releaseRef.current(); releaseRef.current = null; }
      const msg = e.message?.startsWith("Camera counting") ? e.message : friendlyCameraError(e);
      setCam({ state: "error", error: msg });
      report("ERROR", msg);
    } finally { startingRef.current = false; }
  }, [dropStream, openStream, report]);

  const stopCamera = useCallback(() => {
    stoppingRef.current = true;
    clearTimeout(reconnectRef.current);
    localStorage.removeItem(WANT_KEY);
    const was = !!streamRef.current;
    if (was) report("STOPPED", null);
    dropStream();
    if (releaseRef.current) { releaseRef.current(); releaseRef.current = null; }
    setCam({ state: "stopped", error: null });
    setView((v) => ({ ...v, visible: 0, tracks: [], fps: 0 }));
  }, [dropStream, report]);

  // after a browser refresh: start again by itself if the camera was running (the browser may ask for permission again)
  const resumed = useRef(false);
  useEffect(() => {
    if (authed && !resumed.current && localStorage.getItem(WANT_KEY) === "1") { resumed.current = true; startCamera("", false); }
    if (!authed) {
      resumed.current = false;
      stoppingRef.current = true; dropStream();
      if (releaseRef.current) { releaseRef.current(); releaseRef.current = null; }
      setCam({ state: "stopped", error: null }); setGps((g) => ({ ...g, mode: "off", fix: null }));
    }
  }, [authed]); // eslint-disable-line
  useEffect(() => () => { clearTimeout(reconnectRef.current); dropStream(); }, [dropStream]);

  useEffect(() => {
    const onVis = () => setTabHidden(document.hidden);
    document.addEventListener("visibilitychange", onVis);
    onVis();
    return () => document.removeEventListener("visibilitychange", onVis);
  }, []);

  // ---------------------------------------------------------------- AI person detector (runs inside the browser)
  const wanted = cam.state === "running" || cam.state === "starting";
  useEffect(() => {
    if (!wanted) return undefined;
    let alive = true;
    modelRef.current = null;
    setModel({ state: "loading", error: null });
    loadModel(s.modelBase).then((m) => { if (alive) { modelRef.current = m; setModel({ state: "ready", error: null }); } })
      .catch((e) => alive && setModel({ state: "error", error: e.message }));
    return () => { alive = false; };
  }, [wanted, s.modelBase]);

  // ---------------------------------------------------------------- draw + detect + count loop (a timer, so it also runs in a background tab, slower)
  useEffect(() => {
    if (cam.state !== "running") return undefined;
    const video = getVideo(), canvas = getCanvas(), ctx = canvas.getContext("2d");
    let busy = false, stopped = false;
    const tick = () => {
      if (stopped) return;
      const vw = video.videoWidth, vh = video.videoHeight;
      if (!vw || !vh) return;
      if (canvas.width !== vw || canvas.height !== vh) { canvas.width = vw; canvas.height = vh; }
      const cur = sRef.current;
      ctx.save();
      if (cur.mirror) { ctx.translate(vw, 0); ctx.scale(-1, 1); }
      ctx.drawImage(video, 0, 0, vw, vh);
      ctx.restore();
      drawOverlay(ctx, vw, vh, cur, tracksRef.current, counterRef.current);
      if (busy || !modelRef.current || video.readyState < 2) return;
      busy = true;
      detectPeople(modelRef.current, video, cur.minScore).then((dets) => {
        if (stopped) return;
        const now = Date.now();
        const flipped = cur.mirror ? dets.map((b) => ({ ...b, x1: vw - b.x2, x2: vw - b.x1 })) : dets;
        const tracks = trackerRef.current.update(nms(flipped), Math.max(60, vw * 0.15), now);
        tracksRef.current = tracks;
        const c = counterRef.current;
        c.update(tracks, vw, vh, now);
        for (const d of c.lastDetails) {                      // one tracked person crossed the line
          const tr = tracks.find((t) => t.id === d.id);
          const ev = { eventId: newEventId(), type: d.kind.toUpperCase(), trackId: d.id, confidence: tr ? Math.round(tr.score * 100) / 100 : null, occurredAt: new Date(now).toISOString() };
          if (canSendRef.current) { queueRef.current.add(busIdRef.current, ev); flushQueue(); }
          setLog((l) => [{ at: new Date(now), kind: d.kind, id: d.id, confidence: ev.confidence, inside: c.count, sent: canSendRef.current }, ...l].slice(0, 40));
          setFlash({ kind: d.kind, at: now });
        }
        const f = fpsRef.current;
        f.n += 1;
        if (now - f.t0 >= 2000) { f.fps = Math.round((f.n * 10000) / (now - f.t0)) / 10; f.n = 0; f.t0 = now; }
        const conf = tracks.length ? Math.round((tracks.reduce((a, t) => a + t.score, 0) / tracks.length) * 100) / 100 : null;
        setView({ visible: tracks.length, fps: f.fps, avgConfidence: conf, localCount: c.count, localEntered: c.entries, localExited: c.exits,
          tracks: tracks.map((t) => { const sd = c.side.get(t.id); return { id: t.id, score: Math.round(t.score * 100), where: sd === undefined ? "at the line" : sd === (c.enterIncreasing ? 1 : -1) ? "inside side" : "outside side" }; }) });
      }).catch((e) => console.error("detect failed", e)).finally(() => { busy = false; });
    };
    const id = setInterval(tick, 70);
    return () => { stopped = true; clearInterval(id); };
  }, [cam.state, flushQueue]);

  useEffect(() => { if (!flash) return undefined; const t = setTimeout(() => setFlash(null), 1400); return () => clearTimeout(t); }, [flash]);

  // heartbeat: tells the backend the camera is alive (no heartbeat for 15 s = "camera lost")
  useEffect(() => {
    if (cam.state !== "running" || !canSend) return undefined;
    const t = setInterval(() => report("RUNNING", null), s.sendEvery);
    return () => clearInterval(t);
  }, [cam.state, canSend, s.sendEvery, report]);

  // ---------------------------------------------------------------- GPS (real device GPS, or clearly labelled TEST mode)
  const gpsEvent = useCallback((type, message) => {
    if (canSendRef.current) apiRef.current.clientEvent(busIdRef.current, { type, message }).catch(() => {});
  }, []);

  const setGpsMode = useCallback((mode) => {
    fixRef.current = null; postedRef.current = null; gpsErrRef.current = null; metersRef.current = 0;
    setGps({ mode, error: "", notice: "", fix: null, sentAt: null, sendError: null });
    if (mode === "real") gpsEvent("GPS_STARTED", "GPS tracking started (device GPS)");
    else if (mode === "simulated") gpsEvent("GPS_STARTED", "TEST MODE: simulated GPS started - these are NOT real bus positions");
    else gpsEvent("GPS_STOPPED", "GPS tracking stopped");
  }, [gpsEvent]);

  useEffect(() => {
    if (gps.mode === "real") {
      if (!navigator.geolocation) { setGps((g) => ({ ...g, error: "This device or browser has no GPS / location support." })); return undefined; }
      const id = navigator.geolocation.watchPosition(
        (p) => {
          const fix = { lat: p.coords.latitude, lon: p.coords.longitude, accuracy: Math.round(p.coords.accuracy || 0),
            speedKmh: p.coords.speed != null ? Math.round(p.coords.speed * 36) / 10 : null, at: Date.now(), simulated: false };
          fixRef.current = fix;
          setGps((g) => ({ ...g, fix, error: "", notice: fix.accuracy > 100 ? `Weak GPS signal: accuracy is only about ${fix.accuracy} m` : "" }));
          if (gpsErrRef.current) { gpsErrRef.current = null; gpsEvent("GPS_RECOVERED", "GPS is working again"); }
        },
        (e) => {
          const msg = e.code === 1 ? "Location permission denied. Allow location for this site in the browser settings."
            : e.code === 2 ? "No location available (no GPS hardware, or no signal)." : "GPS timeout: the signal is too weak.";
          setGps((g) => ({ ...g, error: msg }));
          if (gpsErrRef.current !== msg) { gpsErrRef.current = msg; gpsEvent("GPS_ERROR", msg); }
        },
        { enableHighAccuracy: true, maximumAge: 2000, timeout: 20000 });
      return () => navigator.geolocation.clearWatch(id);
    }
    if (gps.mode === "simulated") {
      const route = routesRef.current.find((r) => r.route_id === busRef.current?.route_id);
      if (!route || route.path.length < 2) { setGps((g) => ({ ...g, error: "Test mode needs a bus that is assigned to a route (Manage fleet)." })); return undefined; }
      const step = () => {
        metersRef.current += (30 / 3.6) * 2;                     // 30 km/h, one step every 2 s
        const p = pointAlong(route.path, metersRef.current);
        const fix = { lat: p.lat, lon: p.lon, accuracy: 5, speedKmh: 30, at: Date.now(), simulated: true };
        fixRef.current = fix;
        setGps((g) => ({ ...g, fix, error: "", notice: "TEST MODE: simulated coordinates, not a real bus position" }));
      };
      step();
      const t = setInterval(step, 2000);
      return () => clearInterval(t);
    }
    return undefined;
  }, [gps.mode, busId, gpsEvent]);

  useEffect(() => {
    if (gps.mode === "off" || !canSend) return undefined;
    const t = setInterval(async () => {
      const fix = fixRef.current;
      if (!fix || fix.at === postedRef.current) return;
      postedRef.current = fix.at;
      try {
        await apiRef.current.sendGps(busIdRef.current, { lat: fix.lat, lon: fix.lon, accuracy: fix.accuracy, speed_kmh: fix.speedKmh, timestamp: new Date(fix.at).toISOString(), simulated: fix.simulated });
        setGps((g) => ({ ...g, sentAt: new Date(), sendError: null }));
      } catch (e) { postedRef.current = null; setGps((g) => ({ ...g, sendError: e.message })); }
    }, s.sendEvery);
    return () => clearInterval(t);
  }, [gps.mode, canSend, s.sendEvery, busId]);

  // ---------------------------------------------------------------- actions
  const update = useCallback((p) => setS((o) => ({ ...o, ...p })), []);
  const resetLocal = useCallback(() => { trackerRef.current.reset(); counterRef.current.reset(0); setLog([]); setView((v) => ({ ...v, localCount: 0, localEntered: 0, localExited: 0 })); }, []);

  return (
    <Ctx.Provider value={{ busId, setBusId, bus, canSend, s, update, cam, devices, deviceId, setDeviceId, model, view, flash, log, send, gps, setGpsMode,
      tabHidden, startCamera, stopCamera, resetLocal, flushQueue }}>
      {children}
    </Ctx.Provider>
  );
}
