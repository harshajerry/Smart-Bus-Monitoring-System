export function timeAgo(iso, now = Date.now()) {
  if (!iso) return "never";
  const s = Math.max(0, Math.round((now - new Date(iso).getTime()) / 1000));
  if (s < 5) return "just now";
  if (s < 60) return `${s} s ago`;
  if (s < 3600) return `${Math.floor(s / 60)} min ago`;
  if (s < 86400) return `${Math.floor(s / 3600)} h ago`;
  return `${Math.floor(s / 86400)} d ago`;
}
export const fmtTime = (iso) => (iso ? new Date(iso).toLocaleTimeString() : "-");
export const fmtDateTime = (iso) => (iso ? new Date(iso).toLocaleString() : "-");
export const fmtHour = (iso) => new Date(iso).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
export const newEventId = () => (globalThis.crypto?.randomUUID ? globalThis.crypto.randomUUID() : `e-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`);

export const GPS_TEXT = { live: "Live", weak: "Weak signal", stale: "Stale (old)", none: "No GPS yet" };
export const CAMERA_TEXT = { active: "Tracking active", lost: "Camera lost", stopped: "Stopped", error: "Camera problem", never: "Not started" };
