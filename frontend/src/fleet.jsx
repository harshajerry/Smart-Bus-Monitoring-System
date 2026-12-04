// One shared store for the whole dashboard: buses, routes, alerts and activity.
// Data comes from the REST API (initial load + safety refresh) and is updated live over WebSocket.
import { createContext, useCallback, useContext, useEffect, useState } from "react";
import { connectRealtime } from "./realtime";
import { useSession } from "./session";

const Ctx = createContext(null);
export const useFleet = () => useContext(Ctx);

const sortBuses = (l) => [...l].sort((a, b) => a.bus_number.localeCompare(b.bus_number));
const upsertBy = (list, item, key) => (list.some((x) => x[key] === item[key]) ? list.map((x) => (x[key] === item[key] ? item : x)) : [...list, item]);

export function FleetProvider({ children }) {
  const { api, token, authed, logout } = useSession();
  const [buses, setBuses] = useState([]);
  const [routes, setRoutes] = useState([]);
  const [alerts, setAlerts] = useState([]);
  const [activity, setActivity] = useState([]);
  const [live, setLive] = useState("connecting");
  const [error, setError] = useState(null);
  const [loaded, setLoaded] = useState(false);
  const [updatedAt, setUpdatedAt] = useState(null);

  const refresh = useCallback(async () => {
    if (!api) return;
    try {
      const [b, r, a, act] = await Promise.all([api.buses(), api.routes(), api.alerts(false, 60), api.activity({ limit: 40 })]);
      setBuses(sortBuses(b)); setRoutes(r); setAlerts(a); setActivity(act);
      setError(null); setLoaded(true); setUpdatedAt(new Date());
    } catch (e) {
      if (e.status === 401) logout();
      setError(e.message);
    }
  }, [api, logout]);

  // WebSocket: live changes
  useEffect(() => {
    if (!authed) { setBuses([]); setRoutes([]); setAlerts([]); setActivity([]); setLoaded(false); return undefined; }
    return connectRealtime({
      token,
      onState: setLive,
      subscriptions: [
        { topic: "/topic/buses", onMessage: (bus) => { setBuses((p) => sortBuses(upsertBy(p, bus, "bus_id"))); setUpdatedAt(new Date()); } },
        { topic: "/topic/activity", onMessage: (a) => setActivity((p) => [a, ...p.filter((x) => x.id !== a.id)].slice(0, 100)) },
        { topic: "/topic/alerts", onMessage: (al) => setAlerts((p) => upsertBy(p, al, "id").sort((x, y) => (y.created_at || "").localeCompare(x.created_at || "")).slice(0, 100)) },
      ],
    });
  }, [authed, token]);

  // REST: first load, then a safety refresh (every 15 s when the WebSocket works, every 3 s when it does not)
  useEffect(() => {
    if (!authed) return undefined;
    refresh();
    const t = setInterval(refresh, live === "connected" ? 15000 : 3000);
    return () => clearInterval(t);
  }, [authed, refresh, live]);

  return <Ctx.Provider value={{ buses, routes, alerts, activity, live, error, loaded, updatedAt, refresh }}>{children}</Ctx.Provider>;
}
