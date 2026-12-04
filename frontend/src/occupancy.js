// Same rule as the backend (OccupancyPolicy.java): limits are % of capacity, integer arithmetic.
// With the defaults and capacity 50: Free 0-12, Less Crowded 13-25, Medium 26-37, Full 38-50.
export const DEFAULT_LIMITS = { free: 24, less: 50, medium: 74 };

export function classify(passengers, capacity, limits = DEFAULT_LIMITS) {
  if (!capacity || capacity <= 0) return "unknown";
  const scaled = passengers * 100;
  if (scaled <= limits.free * capacity) return "free";
  if (scaled <= limits.less * capacity) return "less";
  if (scaled <= limits.medium * capacity) return "medium";
  return "full";
}

export const STATUS = {
  free: { label: "Free", color: "#1e9e5a" },
  less: { label: "Less Crowded", color: "#7cb518" },
  medium: { label: "Medium", color: "#e3a008" },
  full: { label: "Full", color: "#d64545" },
  offline: { label: "Not in service", color: "#8a94a0" },
  unknown: { label: "Unknown", color: "#8a94a0" },
};
export const statusLabel = (s) => (STATUS[s] || STATUS.unknown).label;
export const statusColor = (s) => (STATUS[s] || STATUS.unknown).color;
