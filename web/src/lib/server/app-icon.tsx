import "server-only";
import { ImageResponse } from "next/og";

const BRAND = "#0f5f4c";

/**
 * The CoreLedger mark as a PNG, for phone home screens and app launchers. "Full bleed" icons fill
 * the whole square, because phones cut their own shape (circle, squircle) out of it and anything
 * important must sit inside the middle part.
 */
export function appIcon(size: number, { fullBleed = false }: { fullBleed?: boolean } = {}) {
  // How much of the square the ring takes up. Full-bleed icons keep it inside the safe zone.
  const mark = fullBleed ? 0.56 : 0.66;
  return new ImageResponse(
    <div
      style={{
        width: "100%",
        height: "100%",
        display: "flex",
        alignItems: "center",
        justifyContent: "center",
        background: BRAND,
        borderRadius: fullBleed ? 0 : size * 0.22,
      }}
    >
      <svg width={size * mark} height={size * mark} viewBox="4.4 4.4 15.2 15.2">
        <path
          d="M16.6 8.15A6 6 0 1 0 16.6 15.85"
          fill="none"
          stroke="#ffffff"
          strokeWidth="2.4"
          strokeLinecap="round"
        />
        <circle cx="12" cy="12" r="1.9" fill="#ffffff" />
      </svg>
    </div>,
    { width: size, height: size },
  );
}
