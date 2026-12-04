import { Navigate, Route, Routes } from "react-router-dom";
import CounterDock from "./components/CounterDock";
import Activity from "./pages/Activity";
import Camera from "./pages/Camera";
import Dashboard from "./pages/Dashboard";
import Fleet from "./pages/Fleet";
import History from "./pages/History";
import Login from "./pages/Login";
import PassengerView from "./pages/PassengerView";
import { useSession } from "./session";

function Protected({ children, admin = false }) {
  const { authed, isAdmin } = useSession();
  if (!authed) return <Navigate to="/login" replace />;
  if (admin && !isAdmin) return <Navigate to="/" replace />;
  return children;
}

export default function App() {
  const { authed } = useSession();
  return (
    <>
      <Routes>
        <Route path="/login" element={<Login />} />
        <Route path="/passenger" element={<PassengerView />} />
        <Route path="/" element={<Protected><Dashboard /></Protected>} />
        <Route path="/camera" element={<Protected><Camera /></Protected>} />
        <Route path="/activity" element={<Protected><Activity /></Protected>} />
        <Route path="/history" element={<Protected><History /></Protected>} />
        <Route path="/fleet" element={<Protected admin><Fleet /></Protected>} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
      {authed && <CounterDock />}
    </>
  );
}
