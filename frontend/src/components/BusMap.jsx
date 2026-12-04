import { useEffect } from "react";
import L from "leaflet";
import { MapContainer, Marker, Polyline, Popup, TileLayer, useMap } from "react-leaflet";

const CENTER = [12.92, 77.6];

function icon(m, selected) {
  return L.divIcon({
    className: "",
    html: `<div class="pin ${selected ? "sel" : ""} ${m.stale ? "off" : ""} ${m.simulated ? "sim" : ""}" style="background:${m.color}">${m.text ?? ""}</div>`,
    iconSize: [36, 36], iconAnchor: [18, 18],
  });
}

function FlyTo({ target, follow }) {
  const map = useMap();
  useEffect(() => {
    if (target) map.flyTo([target.lat, target.lon], Math.max(map.getZoom(), 14), { duration: 0.8 });
  }, [target?.id, follow ? target?.lat : 0, follow ? target?.lon : 0]); // eslint-disable-line
  return null;
}

/** markers: [{ id, lat, lon, color, text, simulated, stale, popup }]   routes: [{ route_id, path }]   trail: [[lat, lon], ...] */
export default function BusMap({ markers, routes = [], selectedId, onSelect, trail = [], follow = false, height = "100%" }) {
  const sel = markers.find((m) => m.id === selectedId);
  return (
    <MapContainer center={CENTER} zoom={12} style={{ height, width: "100%" }} scrollWheelZoom>
      <TileLayer attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors' url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png" />
      {routes.filter((r) => r.path?.length > 1).map((r) => <Polyline key={r.route_id} positions={r.path} pathOptions={{ color: "#0e7c86", weight: 3, opacity: 0.45, dashArray: "6 8" }} />)}
      {trail.length > 1 && <Polyline positions={trail} pathOptions={{ color: "#1b6fe0", weight: 5, opacity: 0.85 }} />}
      {markers.map((m) => (
        <Marker key={m.id} position={[m.lat, m.lon]} icon={icon(m, m.id === selectedId)} eventHandlers={{ click: () => onSelect && onSelect(m.id) }}>
          <Popup>{m.popup}</Popup>
        </Marker>
      ))}
      <FlyTo target={sel} follow={follow} />
    </MapContainer>
  );
}
