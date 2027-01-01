/** Theme (the layout) and accent (the colors) of a TV. No page in here, so it can be tested. */
import { isOlder } from "./device-health.js";

/** Same ids as GlzLayout.kt; `accent` is the one that comes with the theme. */
export const TV_THEMES = [
  { id: "caribe", name: "Caribe", accent: "caribe" },
  { id: "flamboyan", name: "Flamboyan", accent: "coral" },
  { id: "coqui", name: "Coqui", accent: "aqua" },
  { id: "ceiba", name: "Ceiba", accent: "aqua" },
  { id: "tide", name: "Tide (heavy for weak boxes)", accent: "deep" },
  { id: "malecon", name: "Malecón", accent: "cafe" },
  { id: "paseo", name: "Paseo", accent: "flor" }
];
/** Same ids as GlzLook.kt. */
export const TV_ACCENTS = [
  { id: "caribe", name: "Teal" }, { id: "coral", name: "Coral" }, { id: "aqua", name: "Aqua" }, { id: "deep", name: "Deep" },
  { id: "flor", name: "Flor" }, { id: "cafe", name: "Café" },
  { id: "night", name: "Night" }, { id: "oled", name: "OLED" }, { id: "light", name: "Light" }, { id: "arena", name: "Arena (light)" }
];
/** The first app that takes its look from the Hub and says which one it has. */
export const LOOK_SINCE = "1.53.8.20";

/** What a TV shows, or will show once it has picked up the last choice made here (`waiting`). Empty when it hasn't said. */
export function lookOf(device) {
  const health = device.app_health || {};
  const chosen = device.schedule_rules?.look;
  const waiting = Boolean(chosen?.at) && chosen.at !== health.lookAt;
  return {
    theme: (waiting && chosen.theme) || health.theme || "",
    accent: (waiting && chosen.accent) || health.accent || "",
    waiting
  };
}

/** A new theme brings its own accent, unless another one was picked. Same rule as `accentAfter` on the TV. */
export function accentWith(fromTheme, toTheme, accent) {
  const own = (id) => TV_THEMES.find((theme) => theme.id === id)?.accent || "";
  return !accent || accent === own(fromTheme) ? own(toTheme) || accent : accent;
}

/** What to send, or null when nothing was changed: a save must not undo what someone picked at the TV. */
export function lookChange(device, theme, accent) {
  const now = lookOf(device);
  if (theme === now.theme && accent === now.accent) return null;
  return { ...(theme && { theme }), ...(accent && { accent }) };
}

export function lookNote(device) {
  if (isOlder(device.app_version, LOOK_SINCE)) return `This app is older than ${LOOK_SINCE}. It gets the look once it has updated.`;
  return lookOf(device).waiting ? "The TV gets this when it next checks in." : "";
}
