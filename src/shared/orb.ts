// The first mate's body as numbers: three rippling rings, outermost first
// (docs/renderer.md, "The character"). Shared so the welcome picture draws the
// window's own shape; the phones draw the same rules from the same numbers
// (ios/Infinitary/InfinitaryKit/Sources/InfinitaryKit/CharacterOrb.swift,
// android/app/src/main/kotlin/com/getinfinitary/app/scene/CharacterOrb.kt).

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
  const wave = Math.sin(3 * u + w.phaseA + ri * 2) * 0.6 + Math.sin(5 * u - w.phaseB + ri) * 0.4;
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
    orbPoint(ri, (i / ORB.samples) * Math.PI * 2, c, R, w),
  );
}

/** The settled pose a still is drawn in: the machine's first turn, at time zero. */
export const ORB_STILL: OrbRipple = { phaseA: 0.96, phaseB: 2.7, depth: ORB.ripple, turn: 0 };
