import { NavLink, useNavigate } from "react-router-dom";
import { useFleet } from "../fleet";
import { useSession } from "../session";

const LIVE_TEXT = { connected: "Live updates on", connecting: "Connecting...", disconnected: "Live updates off - refreshing every 3 s" };

export default function Shell({ children }) {
  const { username, isAdmin, logout } = useSession();
  const { live, error } = useFleet();
  const nav = useNavigate();
  return (
    <div className="shell">
      <header className="topbar">
        <div className="brand">Smart Bus Monitoring</div>
        <nav aria-label="Main">
          <NavLink to="/" end>Live fleet</NavLink>
          <NavLink to="/camera">Camera counter</NavLink>
          <NavLink to="/activity">Activity</NavLink>
          <NavLink to="/history">History</NavLink>
          {isAdmin && <NavLink to="/fleet">Manage fleet</NavLink>}
          <NavLink to="/passenger">Passenger page</NavLink>
        </nav>
        <div className="topright">
          <span className={`livebadge ${live}`} title={LIVE_TEXT[live]}><i />{LIVE_TEXT[live]}</span>
          <span className="who">{username} ({isAdmin ? "admin" : "viewer"})</span>
          <button className="btn ghost" onClick={() => { logout(); nav("/login"); }}>Log out</button>
        </div>
      </header>
      {error && <div className="banner err" role="alert">{error} - showing the last data received.</div>}
      {children}
    </div>
  );
}
