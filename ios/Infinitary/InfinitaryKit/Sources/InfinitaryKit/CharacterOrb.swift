import Foundation

/// The first mate's body, a liquid orb of three rippling rings, outermost first: the desktop's orb.ts with its numbers.
public enum CharacterOrb {
    public static let radius = [1.28, 1.11, 0.94]
    public static let ripple = 0.06, heatRipple = 0.09
    public static let samples = 80
    /// A quarter turn of the body (the salute) must land the ripple back where it started.
    public static let turns = 4.0

    public struct Ripple: Sendable {
        public var phaseA, phaseB, depth, turn: Double
        public init(phaseA: Double, phaseB: Double, depth: Double, turn: Double) {
            (self.phaseA, self.phaseB, self.depth, self.turn) = (phaseA, phaseB, depth, turn)
        }
    }
    /// The settled pose a still is drawn in: the machine's first turn, at time zero.
    public static let still = Ripple(phaseA: 0.96, phaseB: 2.7, depth: ripple, turn: 0)

    public static func radius(_ ring: Int, _ t: Double, _ w: Ripple) -> Double {
        let u = t - w.turn
        let wave = sin(3 * u + w.phaseA + Double(ring) * 2) * 0.6 + sin(5 * u - w.phaseB + Double(ring)) * 0.4
        return radius[ring] * (1 + w.depth * wave)
    }

    public static func point(_ ring: Int, _ t: Double, c: Double, r: Double, _ w: Ripple) -> (x: Double, y: Double) {
        let at = r * radius(ring, t, w)
        return (c + cos(t) * at, c + sin(t) * at)
    }

    public static func ring(_ ring: Int, c: Double, r: Double, _ w: Ripple) -> [(x: Double, y: Double)] {
        (0..<samples).map { point(ring, Double($0) / Double(samples) * 2 * .pi, c: c, r: r, w) }
    }
}
