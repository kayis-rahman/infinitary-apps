// The first mate's body: a liquid orb of three rippling rings, outermost first
// (docs/renderer.md, "The character"). The ripple settles to still circles
// while listening. The painter's 16 points rest on the rings, unseen, and show
// only while an emote takes the body apart (`orbLoose`).

import { ORB, type OrbRipple, orbPoint, orbRadius, orbRing } from "../../../shared/orb";

export { ORB, type OrbRipple, orbPoint, orbRadius, orbRing };

/**
 * How far the body has come apart into its points, 0..1: as far as the point
 * an emote has taken farthest. The rings give up exactly this much light and
 * the points and their strands take it, so neither side ever cuts.
 */
export function orbLoose(...shares: ArrayLike<number>[]): number {
  let most = 0;
  for (const share of shares)
    for (let i = 0; i < share.length; i++) most = Math.max(most, share[i] as number);
  return Math.min(1, most);
}

/** How a frame lights the rings. */
export type OrbLight = {
  /** The rings' colour, as `rgb(...)`. */
  color: string;
  /** Each ring's strength, outermost first; 0 draws nothing. */
  alpha: readonly number[];
  /** The fill's share of the outline's strength. */
  fill: number;
  width: number;
};

/**
 * Draw the rings. With no `color` set on the light, the caller has already
 * tinted the context (the glow mask), and only the strengths apply.
 */
export function drawOrb(
  ctx: CanvasRenderingContext2D,
  rings: readonly (readonly (readonly number[])[])[],
  light: Omit<OrbLight, "color"> & { color: string | null },
): void {
  rings.forEach((ring, ri) => {
    const alpha = Math.min(1, light.alpha[ri] as number);
    if (alpha <= 0.01) return;
    ctx.beginPath();
    ring.forEach((p, i) => {
      if (i === 0) ctx.moveTo(p[0] as number, p[1] as number);
      else ctx.lineTo(p[0] as number, p[1] as number);
    });
    ctx.closePath();
    if (light.color) {
      ctx.fillStyle = light.color;
      ctx.strokeStyle = light.color;
    }
    ctx.globalAlpha = alpha * light.fill;
    ctx.fill();
    ctx.globalAlpha = alpha;
    ctx.lineWidth = light.width;
    ctx.stroke();
  });
  ctx.globalAlpha = 1;
}
