// The first mate's body: a liquid orb of three rippling rings, outermost first
// (docs/renderer.md, "The character"). The ripple settles to still circles
// while listening. The painter's 16 points rest on the rings, unseen, and show
// only while an emote takes the body apart (`orbLoose`).
//
// The phones draw the same rules from the same numbers
// (ios/Infinitary/InfinitaryApp/CharacterOrb.swift,
// android/app/src/main/kotlin/com/getinfinitary/app/scene/CharacterOrb.kt).

import { TAU } from "./face";

export const ORB = {
  /** Each ring's radius, in units of the body's R. */
  radius: [1.28, 1.11, 0.94],
  /** The ripple's depth at rest, as a share of the radius... */
  ripple: 0.06,
  /** ...and what a running turn adds to it. */
  heatRipple: 0.09,
  /** Segments in each ring's outline. */
  samples: 80,
  /**
   * How many times the ripple turns for each turn the body is given: a quarter
   * turn (the salute) must land the ripple back where it started.
   */
  turns: 4,
} as const;

/** The ripple as a frame has it: its two running phases, its depth and how far it is turned. */
export type OrbRipple = { phaseA: number; phaseB: number; depth: number; turn: number };

/** Ring `ri`'s radius at angle `t`, in units of R. */
export function orbRadius(ri: number, t: number, w: OrbRipple): number {
  const u = t - w.turn;
  const wave =
    Math.sin(3 * u + w.phaseA + ri * 2) * 0.6 + Math.sin(5 * u - w.phaseB + ri) * 0.4;
  return (ORB.radius[ri] as number) * (1 + w.depth * wave);
}

/** The point of ring `ri` at angle `t`, around the centre `c`. */
export function orbPoint(
  ri: number,
  t: number,
  c: number,
  R: number,
  w: OrbRipple,
): [number, number] {
  const r = R * orbRadius(ri, t, w);
  return [c + Math.cos(t) * r, c + Math.sin(t) * r];
}

/** Ring `ri`'s closed outline. */
export function orbRing(ri: number, c: number, R: number, w: OrbRipple): [number, number][] {
  return Array.from({ length: ORB.samples }, (_, i) =>
    orbPoint(ri, (i / ORB.samples) * TAU, c, R, w),
  );
}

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
