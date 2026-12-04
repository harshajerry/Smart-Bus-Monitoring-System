// Live updates over WebSocket (STOMP). Reconnects by itself. Pages also poll the REST API as a safety net.
import { Client } from "@stomp/stompjs";

function wsUrl() {
  if (import.meta.env.VITE_WS_URL) return import.meta.env.VITE_WS_URL;
  const proto = window.location.protocol === "https:" ? "wss" : "ws";
  return `${proto}://${window.location.host}/ws`;
}

/**
 * subscriptions: [{ topic: "/topic/buses", onMessage: (object) => {} }]
 * token: JWT for the admin topics; leave empty for /topic/public/** (passenger page).
 * onState: "connecting" | "connected" | "disconnected"
 */
export function connectRealtime({ token, subscriptions, onState }) {
  const client = new Client({
    brokerURL: wsUrl(),
    connectHeaders: token ? { Authorization: `Bearer ${token}` } : {},
    reconnectDelay: 3000,
    heartbeatIncoming: 10000,
    heartbeatOutgoing: 10000,
  });
  client.onConnect = () => {
    onState?.("connected");
    for (const s of subscriptions) {
      client.subscribe(s.topic, (msg) => {
        try { s.onMessage(JSON.parse(msg.body)); } catch (e) { console.error("bad live message", e); }
      });
    }
  };
  client.onWebSocketClose = () => onState?.("disconnected");
  client.onWebSocketError = () => onState?.("disconnected");
  client.onStompError = (frame) => { console.error("STOMP error", frame.headers?.message); onState?.("disconnected"); };
  onState?.("connecting");
  client.activate();
  return () => { client.deactivate(); };
}
