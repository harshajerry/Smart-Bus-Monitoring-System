import { JSDOM } from "jsdom";
import { createServer } from "vite";
import React, { act } from "react";
import { createRoot } from "react-dom/client";
import { MemoryRouter } from "react-router-dom";

const dom = new JSDOM("<!doctype html><div id='root'></div>", { url: "http://localhost:5173/", pretendToBeVisual: true });
const g = globalThis;
for (const k of ["window", "document", "HTMLElement", "Node", "MutationObserver", "getComputedStyle", "requestAnimationFrame", "cancelAnimationFrame", "sessionStorage", "localStorage", "SVGElement", "Element", "Event", "KeyboardEvent", "MouseEvent", "WebSocket"]) {
  try { Object.defineProperty(g, k, { value: dom.window[k], configurable: true, writable: true }); } catch {}
}
Object.defineProperty(g, "navigator", { value: dom.window.navigator, configurable: true });
g.ResizeObserver = class { observe() {} unobserve() {} disconnect() {} }; dom.window.ResizeObserver = g.ResizeObserver;
dom.window.HTMLCanvasElement.prototype.getContext = () => null;
g.IS_REACT_ACT_ENVIRONMENT = true;
const errors = []; console.error = (...a) => { errors.push(a.map(String).join(" ").slice(0, 300)); };

const now = Date.now(), iso = (s) => new Date(now - s * 1000).toISOString();
const occ = (p, st, lbl) => ({ passengers: p, capacity: 50, available_seats: 50 - p, percent: p * 2, status: st, status_label: lbl, entered: 40, exited: 8 });
const BUSES = [
  { bus_id: "BUS001", bus_number: "KA-01-F-1001", route_id: "R1", route_name: "AMC - City", online: true, last_seen_at: iso(2), last_count_at: iso(3), last_gps_at: iso(4), occupancy: occ(32, "medium", "Medium"),
    location: { lat: 12.9, lon: 77.6, accuracy: 8, speed_kmh: 31, recorded_at: iso(4), source: "SIMULATED", simulated: true, state: "live", age_seconds: 4 },
    camera: { state: "RUNNING", detection_state: "DETECTING", fps: 11.5, avg_confidence: 0.82, people_visible: 2, error: null, last_heartbeat: iso(2), age_seconds: 2, health: "active" },
    active_journey: { id: 5, bus_id: "BUS001", started_at: iso(900), entries: 12, exits: 3, peak_passengers: 32, active: true }, has_device_key: true },
  { bus_id: "BUS002", bus_number: "KA-01-F-1002", route_id: "R1", route_name: "AMC - City", online: false, last_seen_at: null, last_count_at: null, last_gps_at: null, occupancy: occ(0, "free", "Free"),
    location: null, camera: { state: "NONE", health: "never" }, active_journey: null, has_device_key: false },
];
const PUB = BUSES.map((b) => ({ bus_id: b.bus_id, bus_number: b.bus_number, route_id: b.route_id, route_name: b.route_name, online: b.online, passengers: b.occupancy.passengers, capacity: 50,
  available_seats: b.occupancy.available_seats, percent: b.occupancy.percent, status: b.occupancy.status, status_label: b.occupancy.status_label,
  location: b.location && { lat: b.location.lat, lon: b.location.lon, recorded_at: b.location.recorded_at, simulated: b.location.simulated, state: "live" }, last_count_at: b.last_count_at, last_gps_at: b.last_gps_at, last_updated: b.last_count_at }));
const ROUTES = [{ route_id: "R1", name: "AMC - City", stops: [{ name: "A", lat: 12.86, lon: 77.59 }, { name: "B", lat: 12.96, lon: 77.6 }], path: [[12.86, 77.59], [12.96, 77.6]], buses: [{ bus_id: "BUS001", bus_number: "KA-01-F-1001", passengers: 32, status: "medium", online: true }] }];
const ACT = [{ id: 9, bus_id: "BUS001", kind: "ENTRY", message: "Person #7 (confidence 88%) entered - inside 32/50", count_after: 32, actor: "admin", created_at: iso(3) },
  { id: 8, bus_id: "BUS001", kind: "CAMERA_STARTED", message: "Camera started - people tracking is running", count_after: null, actor: "admin", created_at: iso(60) }];
const ALERTS = [{ id: 1, bus_id: "BUS001", kind: "bus_full", severity: "warning", message: "Bus KA-01-F-1001 is full: 38/50 passengers", created_at: iso(120), resolved_at: iso(30), open: false },
  { id: 2, bus_id: "BUS001", kind: "camera_lost", severity: "critical", message: "Camera lost on bus KA-01-F-1001 (no signal for 20 s)", created_at: iso(20), resolved_at: null, open: true }];
const EVENTS = [1, 2, 3, 4].map((i) => ({ id: i, type: "ENTRY", applied: true, reject_reason: null, track_id: i, confidence: 0.8, count_after: i * 8, occurred_at: iso(3600 - i * 600), source: "BROWSER" }));
const CFG = { capacity: 50, categories: [{ status: "free", label: "Free", min: 0, max: 12 }, { status: "less", label: "Less Crowded", min: 13, max: 25 }, { status: "medium", label: "Medium", min: 26, max: 37 }, { status: "full", label: "Full", min: 38, max: 50 }] };
const route = (u) => {
  if (u.startsWith("/api/v1/buses/BUS001/passenger-events")) return EVENTS;
  if (u.startsWith("/api/v1/buses/BUS001/route-history")) return [{ lat: 12.9, lon: 77.6, recorded_at: iso(50), simulated: true }, { lat: 12.91, lon: 77.6, recorded_at: iso(20), simulated: true }];
  if (u.startsWith("/api/v1/buses")) return BUSES; if (u.startsWith("/api/v1/routes")) return ROUTES; if (u.startsWith("/api/v1/alerts")) return ALERTS;
  if (u.startsWith("/api/v1/activity")) return ACT; if (u.startsWith("/api/v1/journeys")) return [{ id: 5, bus_id: "BUS001", route_id: "R1", started_at: iso(900), ended_at: null, start_passengers: 20, end_passengers: null, entries: 12, exits: 3, peak_passengers: 32, active: true }];
  if (u.startsWith("/api/v1/analytics/hourly")) return { hours: 24, peak_hour: iso(3600), points: [{ hour: iso(3600), entries: 12, exits: 3, peak: 32, average: 20 }] };
  if (u.startsWith("/api/v1/public/occupancy-config")) return CFG; if (u.startsWith("/api/v1/public/buses")) return PUB;
  return {};
};
g.fetch = async (url) => ({ ok: true, status: 200, json: async () => route(String(url)) });
sessionStorage.setItem("smartbus.session", JSON.stringify({ token: "fake", role: "admin", username: "admin" }));

const vite = await createServer({ server: { middlewareMode: true }, appType: "custom", logLevel: "error" });
const { SessionProvider } = await vite.ssrLoadModule("/src/session.jsx");
const { FleetProvider } = await vite.ssrLoadModule("/src/fleet.jsx");
const { CounterProvider } = await vite.ssrLoadModule("/src/counter/CounterProvider.jsx");
const Dock = (await vite.ssrLoadModule("/src/components/CounterDock.jsx")).default;
const pages = { Dashboard: ["KA-01-F-1001", "32/50", "Medium", "18 seats free", "TEST MODE", "Camera lost", "Tracking active", "Person #7", "Last count update", "Last location update", "Entered", "Journey", "Alerts and system errors"], Camera: ["Passenger counting works only while", "Visible now", "Seats free", "Test mode: simulated route", "Correct the count"],
  Activity: ["Activity log", "Event type", "Person #7"], History: ["Passenger history", "Journeys", "in progress"], Fleet: ["Register a new bus", "KA-01-F-1002", "Create key", "New key"],
  PassengerView: ["Bus status", "KA-01-F-1001", "32/50", "18 seats free", "Medium", "Less Crowded", "13-25 people", "not a native Android app", "TEST location"], Login: ["Operator sign-in", "I am a passenger"] };
let failed = false;
for (const [name, expect] of Object.entries(pages)) {
  errors.length = 0;
  try {
    const Page = (await vite.ssrLoadModule(`/src/pages/${name}.jsx`)).default;
    const host = dom.window.document.createElement("div"); dom.window.document.body.appendChild(host);
    const root = createRoot(host);
    await act(async () => { root.render(React.createElement(MemoryRouter, null, React.createElement(SessionProvider, null, React.createElement(FleetProvider, null, React.createElement(CounterProvider, null, React.createElement(Page), React.createElement(Dock)))))); });
    await act(async () => { await new Promise((r) => setTimeout(r, 700)); });
    if (name === "Dashboard") {   // like a user: select the first bus in the list, then the details panel opens
      await act(async () => { host.querySelector(".buslist button").dispatchEvent(new dom.window.MouseEvent("click", { bubbles: true })); });
      await act(async () => { await new Promise((r) => setTimeout(r, 500)); });
    }
    const text = host.textContent.replace(/\s+/g, " ");
    const missing = expect.filter((e) => !text.includes(e));
    const real = errors.filter((e) => !/not wrapped in act|ResizeObserver|getContext|Not implemented|mediaDevices|Warning: An update|width\(0\)|WebSocket|webgl|WebGL|tfjs|Could not get context/i.test(e));
    const bad = missing.length || real.length;
    console.log(`${bad ? "FAIL" : "ok  "} ${name.padEnd(14)} ${bad ? "" : `shows ${expect.length} expected items`}${missing.length ? " MISSING: " + JSON.stringify(missing) : ""}${real.length ? "\n   console: " + real.join("\n   console: ") : ""}`);
    if (bad) failed = true;
    await act(async () => root.unmount());
  } catch (e) { failed = true; console.log("FAIL", name, e.stack?.split("\n").slice(0, 4).join(" | ")); }
}
await vite.close(); process.exit(failed ? 1 : 0);
