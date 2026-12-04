import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useSession } from "../session";

export default function Login() {
  const { login } = useSession();
  const nav = useNavigate();
  const [u, setU] = useState("");
  const [p, setP] = useState("");
  const [err, setErr] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(e) {
    e.preventDefault();
    setBusy(true); setErr("");
    try { await login(u, p); nav("/"); } catch (ex) { setErr(ex.message); } finally { setBusy(false); }
  }
  return (
    <main className="login">
      <div className="logincard">
        <h1>Smart Bus Monitoring</h1>
        <p className="muted">Operator sign-in for the fleet dashboard.</p>
        <form onSubmit={submit}>
          <label>Username<input value={u} onChange={(e) => setU(e.target.value)} autoComplete="username" required /></label>
          <label>Password<input type="password" value={p} onChange={(e) => setP(e.target.value)} autoComplete="current-password" required /></label>
          {err && <p className="error" role="alert">{err}</p>}
          <button className="btn primary" disabled={busy}>{busy ? "Signing in..." : "Sign in"}</button>
        </form>
        <hr />
        <p className="small"><Link to="/passenger">I am a passenger: check a bus</Link> (no sign-in needed)</p>
      </div>
    </main>
  );
}
