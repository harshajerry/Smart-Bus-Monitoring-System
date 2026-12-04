// REST client for the Spring Boot backend. Every function returns parsed JSON or throws ApiError.
const BASE = import.meta.env.VITE_API_URL || "";

export class ApiError extends Error {
  constructor(message, status) {
    super(message);
    this.status = status; // 0 = the backend could not be reached
  }
}

async function request(path, { token, method = "GET", body } = {}) {
  let res;
  try {
    res = await fetch(BASE + path, {
      method,
      headers: { ...(body !== undefined ? { "Content-Type": "application/json" } : {}), ...(token ? { Authorization: `Bearer ${token}` } : {}) },
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new ApiError("Cannot reach the backend. Is the Spring Boot server running on port 8000?", 0);
  }
  if (!res.ok) {
    let msg = `Request failed (${res.status})`;
    try {
      const j = await res.json();
      if (typeof j.detail === "string") msg = j.detail;
      else if (Array.isArray(j.detail)) msg = j.detail.map((d) => d.msg).join("; ");
    } catch { /* no JSON body */ }
    throw new ApiError(msg, res.status);
  }
  return res.json();
}

const q = (params) => {
  const s = Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== "").map(([k, v]) => `${k}=${encodeURIComponent(v)}`).join("&");
  return s ? `?${s}` : "";
};

export const login = (username, password) => request("/api/v1/auth/login", { method: "POST", body: { username, password } });

export const publicApi = {
  buses: (query = "") => request(`/api/v1/public/buses${q({ q: query })}`),
  config: (capacity = 0) => request(`/api/v1/public/occupancy-config${q({ capacity })}`),
  health: () => request("/health"),
};

export const adminApi = (token) => ({
  buses: () => request("/api/v1/buses", { token }),
  bus: (id) => request(`/api/v1/buses/${id}`, { token }),
  registerBus: (b) => request("/api/v1/buses", { token, method: "POST", body: b }),
  updateBus: (id, b) => request(`/api/v1/buses/${id}`, { token, method: "PATCH", body: b }),
  deleteBus: (id) => request(`/api/v1/buses/${id}`, { token, method: "DELETE" }),
  createDeviceKey: (id) => request(`/api/v1/buses/${id}/device-key`, { token, method: "POST", body: {} }),
  routes: () => request("/api/v1/routes", { token }),
  createRoute: (r) => request("/api/v1/routes", { token, method: "POST", body: r }),
  updateRoute: (id, r) => request(`/api/v1/routes/${id}`, { token, method: "PUT", body: r }),
  deleteRoute: (id) => request(`/api/v1/routes/${id}`, { token, method: "DELETE" }),
  passengerEvent: (id, e) => request(`/api/v1/buses/${id}/passenger-events`, { token, method: "POST", body: e }),
  adjustCount: (id, b) => request(`/api/v1/buses/${id}/count-adjustments`, { token, method: "POST", body: b }),
  passengerHistory: (id, from, to, limit = 2000) => request(`/api/v1/buses/${id}/passenger-events${q({ from, to, limit })}`, { token }),
  hourly: (hours, busId, routeId) => request(`/api/v1/analytics/hourly${q({ hours, bus_id: busId, route_id: routeId })}`, { token }),
  sendGps: (id, g) => request(`/api/v1/buses/${id}/gps`, { token, method: "POST", body: g }),
  routeHistory: (id, from, to, limit = 3000) => request(`/api/v1/buses/${id}/route-history${q({ from, to, limit })}`, { token }),
  clientEvent: (id, e) => request(`/api/v1/buses/${id}/events`, { token, method: "POST", body: e }),
  cameraStatus: (id, s) => request(`/api/v1/buses/${id}/camera-status`, { token, method: "POST", body: s }),
  alerts: (openOnly = false, limit = 50) => request(`/api/v1/alerts${q({ open_only: openOnly, limit })}`, { token }),
  activity: ({ busId, type, from, to, limit = 200 } = {}) => request(`/api/v1/activity${q({ bus_id: busId, type, from, to, limit })}`, { token }),
  journeys: (busId, limit = 100) => request(`/api/v1/journeys${q({ bus_id: busId, limit })}`, { token }),
  startJourney: (busId) => request(`/api/v1/buses/${busId}/journeys/start`, { token, method: "POST", body: {} }),
  endJourney: (journeyId) => request(`/api/v1/journeys/${journeyId}/end`, { token, method: "POST", body: {} }),
});
