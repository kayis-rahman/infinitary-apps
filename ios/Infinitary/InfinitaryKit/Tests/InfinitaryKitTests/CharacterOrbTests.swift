import XCTest
@testable import InfinitaryKit

/// The first mate is a liquid orb on the phones as on the computer: soft rippling rings that settle to listen.
final class CharacterOrbTests: XCTestCase {
    private func radii(_ ring: Int, _ w: CharacterOrb.Ripple) -> [Double] {
        CharacterOrb.ring(ring, c: 0, r: 100, w).map { hypot($0.x, $0.y) }
    }

    func testSettlesToThreeCirclesWhenTheRippleStops() {
        let still = CharacterOrb.Ripple(phaseA: 1.3, phaseB: 2.1, depth: 0, turn: 0)
        for (ring, radius) in [128.0, 111, 94].enumerated() {
            for at in radii(ring, still) { XCTAssertEqual(at, radius, accuracy: 1e-9) }
        }
    }

    func testRipplesNoFurtherThanItsDepth() {
        let at = radii(0, .init(phaseA: 1.3, phaseB: 2.1, depth: 0.1, turn: 0))
        XCTAssertLessThanOrEqual(at.max()!, 128 * 1.1)
        XCTAssertGreaterThanOrEqual(at.min()!, 128 * 0.9)
        XCTAssertGreaterThan(at.max()! - at.min()!, 5)
    }
}
