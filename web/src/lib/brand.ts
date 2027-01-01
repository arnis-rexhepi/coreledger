/**
 * The shape of the CoreLedger mark, a C drawn as a ring around a solid centre, in a 24 by 24 box.
 * The logo component and the generated app icons both draw from here, so they always match.
 * The browser-tab icon, app/icon.svg, is a static file and repeats these numbers by hand.
 */
export const MARK = {
  ring: "M16.4 8.3A5.6 5.6 0 1 0 16.4 15.7",
  ringWidth: 2.3,
  dotRadius: 1.8,
} as const;

/** Cobalt, for places that can't read the CSS tokens, such as generated PNG icons. */
export const BRAND_COBALT = "#2f5bea";

/** Where the public source code lives. */
export const SOURCE_URL = "https://github.com/arnis-rexhepi/coreledger";
