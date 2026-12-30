/** The colour theme: follow the device, or always light or dark. */
export type Theme = "system" | "light" | "dark";

/** Remembered for a year. Not a secret, so the browser may read and write it. */
export const THEME_COOKIE = "cl_theme";

export function parseTheme(value: string | undefined): Theme {
  return value === "light" || value === "dark" ? value : "system";
}
