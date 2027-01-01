import "server-only";
import { ImageResponse } from "next/og";
import { BRAND_COBALT, MARK } from "@/lib/brand";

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
        background: BRAND_COBALT,
        borderRadius: fullBleed ? 0 : size * 0.22,
      }}
    >
      <svg width={size * mark} height={size * mark} viewBox="4.4 4.4 15.2 15.2">
        <path d={MARK.ring} fill="none" stroke="#ffffff" strokeWidth={MARK.ringWidth} strokeLinecap="round" />
        <circle cx="12" cy="12" r={MARK.dotRadius} fill="#ffffff" />
      </svg>
    </div>,
    { width: size, height: size },
  );
}
