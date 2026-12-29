// The first mate is a liquid orb: soft rippling rings that settle to listen
// (docs/renderer.md, "The character").
import { describe, expect, test } from "vitest";
import { ORB, orbLoose, orbRing } from "./orb";

const radii = (ring: [number, number][]) => ring.map(([x, y]) => Math.hypot(x, y));
const still = { phaseA: 1.3, phaseB: 2.1, depth: 0, turn: 0 };

describe("the liquid orb", () => {
  test("settles to three circles, one inside the next, when the ripple stops", () => {
    for (const [ring, radius] of [128, 111, 94].entries())
      for (const at of radii(orbRing(ring, 0, 100, still))) expect(at).toBeCloseTo(radius, 9);
  });

  test("ripples no further than its depth, and unevenly round the ring", () => {
    const at = radii(orbRing(0, 0, 100, { ...still, depth: 0.1 }));
    expect(Math.max(...at)).toBeLessThanOrEqual(128 * 1.1);
    expect(Math.min(...at)).toBeGreaterThanOrEqual(128 * 0.9);
    expect(Math.max(...at) - Math.min(...at)).toBeGreaterThan(5);
  });

  test("a salute's quarter turn lands the ripple back where it started", () => {
    const rippling = { ...still, depth: 0.1 };
    const turned = orbRing(1, 0, 100, { ...rippling, turn: (Math.PI / 2) * ORB.turns });
    for (const [i, [x, y]] of orbRing(1, 0, 100, rippling).entries()) {
      expect(turned[i]?.[0]).toBeCloseTo(x, 9);
      expect(turned[i]?.[1]).toBeCloseTo(y, 9);
    }
  });

  test("comes apart as far as the point an emote has taken farthest", () => {
    expect(orbLoose([0, 0], [0, 0])).toBe(0);
    expect(orbLoose([0.2, 0], [0, 0.7])).toBe(0.7);
    expect(orbLoose([0], [1.6])).toBe(1);
  });
});
