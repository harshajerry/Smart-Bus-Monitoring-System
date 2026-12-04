import { useEffect, useRef } from "react";
import { getCanvas } from "../counter/CounterProvider";

// Shows the shared live camera picture inside a page. Only one place shows it at a time.
export default function CanvasMount({ className = "" }) {
  const host = useRef(null);
  useEffect(() => {
    const el = host.current, canvas = getCanvas();
    el.appendChild(canvas);
    return () => { if (canvas.parentNode === el) el.removeChild(canvas); };
  }, []);
  return <div ref={host} className={className} />;
}
