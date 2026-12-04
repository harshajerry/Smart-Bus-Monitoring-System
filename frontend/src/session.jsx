import { createContext, useCallback, useContext, useMemo, useState } from "react";
import { adminApi, login as apiLogin } from "./api";

const Ctx = createContext(null);
export const useSession = () => useContext(Ctx);
const KEY = "smartbus.session";
const read = () => { try { return JSON.parse(sessionStorage.getItem(KEY)) || {}; } catch { return {}; } };

export function SessionProvider({ children }) {
  const [s, setS] = useState(read); // { token, role: "admin"|"viewer", username }
  const login = useCallback(async (username, password) => {
    const r = await apiLogin(username, password);
    const v = { token: r.access_token, role: r.role, username };
    sessionStorage.setItem(KEY, JSON.stringify(v));
    setS(v);
  }, []);
  const logout = useCallback(() => { sessionStorage.removeItem(KEY); setS({}); }, []);
  const api = useMemo(() => (s.token ? adminApi(s.token) : null), [s.token]);
  return <Ctx.Provider value={{ ...s, api, login, logout, authed: !!s.token, isAdmin: s.role === "admin" }}>{children}</Ctx.Provider>;
}
