package com.getinfinitary.app.scene

import androidx.compose.ui.graphics.Color
import com.getinfinitary.app.PhonePalette
import com.getinfinitary.app.PhoneTheme
import com.getinfinitary.app.scene.CharacterMachine.Fidget
import com.getinfinitary.app.scene.CharacterMachine.Mode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The desktop's drawFrame for the phone's states and emotes: the liquid orb, its halo, and the two soft-light eyes. */
object CharacterPainter {
    /** A colour as the desktop mixes it: red, green and blue from 0 to 255. */
    data class RGB(val r: Double, val g: Double, val b: Double) {
        fun mix(other: RGB, t: Double) = RGB(r + (other.r - r) * t, g + (other.g - g) * t, b + (other.b - b) * t)
        fun color(opacity: Double) = PenColor(r / 255, g / 255, b / 255, opacity)

        companion object {
            fun of(color: Color) = RGB(color.red * 255.0, color.green * 255.0, color.blue * 255.0)
        }
    }

    internal class Point(var x: Double, var y: Double, var depth: Double, var w: Double)

    /** The 16 points an emote moves, by the ring each rests on, each list going round. */
    private val rings = listOf(listOf(0, 1, 5, 4, 12, 8), listOf(9, 11, 10, 14, 15, 13), listOf(2, 3, 7, 6))

    private class Slot(val ring: Int, val k: Int, val n: Int)

    private val slots: List<Slot> = (0 until 16).map { vertex ->
        val ring = rings.indexOfFirst { vertex in it }
        Slot(ring, rings[ring].indexOf(vertex), rings[ring].size)
    }

    /** The strands between the points: each ring's own cycle. */
    private val edges: List<Pair<Int, Int>> = rings.flatMap { ring -> ring.indices.map { ring[it] to ring[(it + 1) % ring.size] } }

    /** How near each ring's points read, which the emotes colour by (positive is near). */
    private val ringNear = listOf(1.0, 0.4, -1.0)

    internal class Primitives {
        val edgeAlpha = DoubleArray(16); val edgeMix = DoubleArray(16)
        val edgeCore = DoubleArray(16); val edgeSkip = BooleanArray(16) { true }
        val dotAlpha = DoubleArray(16); val dotMix = DoubleArray(16)
        val dotR = DoubleArray(16); val dotCore = DoubleArray(16)
    }

    /** The drawing owns these reusable inputs and buffers, which one render thread uses at a time. */
    class Cache {
        internal val points = Array(16) { Point(0.0, 0.0, 1.0, 0.0) }
        internal val prims = Primitives()
        internal val sky = Array(16) { CharacterSky.Placed(Pt.ZERO) }

        /**
         * The storm's 16 points where they were last drawn, x, y pairs from the center at 280 points, for the crew's sky
         * and the eyes (CharacterMeteors).
         */
        val stormHome = DoubleArray(32)
    }

    /** Resolved once per theme, so a render thread draws with plain values. */
    data class Palette(
        val acc: RGB, val dim: RGB, val hot: RGB, val bg: RGB,
        /** The quiet foreground the large fleet's star dust mixes toward, as the desktop's `--fg-3`. */
        val quiet: RGB,
        val boost: Double, val haloBoost: Double,
        /** The scene's selection outline and the open summary's corner brackets. */
        val accent: PenColor, val muted: PenColor,
    ) {
        companion object {
            /** The palette of a theme's colours, `dark` choosing the wire and halo boosts of a dark background. */
            fun of(palette: PhonePalette, dark: Boolean) = Palette(
                RGB.of(palette.wire), RGB.of(palette.wireDim), RGB.of(palette.wireHot), RGB.of(palette.background),
                RGB.of(palette.muted), PhoneTheme.wireBoost(dark), PhoneTheme.haloBoost(dark),
                penColor(palette.accent), penColor(palette.muted),
            )
        }
    }

    /** A Compose colour as the pen's, in the same sRGB components. */
    fun penColor(color: Color) = PenColor(color.red.toDouble(), color.green.toDouble(), color.blue.toDouble(), color.alpha.toDouble())

    private enum class Kind { EDGE, EDGE_CORE, DOT, DOT_CORE }

    /**
     * Draws `p` into a square of the smaller side of `size`, centred. The pen is moved to that square and keeps any
     * opacity the drawing sets; give a copy to keep the caller's pen as it was. `source` names the drawing for a frame
     * sample, which this port records nowhere yet.
     */
    @Suppress("UNUSED_PARAMETER")
    fun draw(p: CharacterPose, pen: ScenePen, size: PenSize, cache: Cache, palette: Palette, source: String) {
        val s = min(size.width, size.height); val c = s / 2
        pen.translateBy((size.width - s) / 2, (size.height - s) / 2)
        val acc = palette.acc; val dim = palette.dim; val hot = palette.hot; val bg = palette.bg
        val boost = palette.boost; val haloBoost = palette.haloBoost
        val cur = p.cur; val heat = p.heat; val now = p.milliseconds; val et = p.progress
        val bright = acc.mix(hot, heat); val dimUse = dim.mix(RGB(hot.r * 0.55, hot.g * 0.5, hot.b * 0.45), heat)
        val breathe = 1 + cur.breath * sin(now / 650)
        val warp = CharacterWarp.pose(p)
        // The supernova (CharacterSupernova): the collapse, the bounce and the eyes.
        val nova = CharacterSupernova.body(p); val novaEyes = nova?.let { CharacterSupernova.eyes(et) }
        val squeeze = nova?.squeeze ?: 0.0
        // A meteor fidget (CharacterMeteors): the hush, the meteors' light on the frame, and the storm's points, whose
        // falling light reads where they were last drawn.
        val meteor = CharacterMeteors.body(p); val meteorVariant = if (meteor == null) null else p.variant
        val stormHome = cache.stormHome.asList()
        val meteorSky = meteorVariant?.let { v ->
            CharacterMeteors.lights(v, et, if (v == Fidget.STORM) CharacterMeteors.flights(et, CharacterSky.windingRank, stormHome) else emptyList())
        }
        val meteorLit = meteorSky?.let { CharacterMeteors.lit(it.lights, 0.0, 0.0) } ?: 0.0; val meteorHush = meteor?.hush ?: 0.0
        val meteorEyes = CharacterMeteors.eyes(p, stormHome)
        // In the hush the wires sink to under half their light, so the frame reads as stars among the stars.
        val meteorWire = (1 - 0.58 * meteorHush) * (1 + 0.9 * meteorLit)
        val stormProgress = DoubleArray(16); val stormGlints = ArrayList<CharacterMeteors.Glint>()
        val trails = ArrayList<CharacterSupernova.DrawnTrail>()
        val r0 = s * 0.27 * breathe * cur.scale * (warp?.scale ?: 1.0)
        // The cinch draws the body tight, and it springs back past its size.
        val cinchK = p.cinchK; val cinchKz = clamp01(cinchK); val cinchLift = (p.cinch?.lift ?: 0.0) * p.cinchGate
        val cinchBody = CharacterCinch.body(cinchK)
        val cinchFlight = p.cinch?.let { if (p.still) emptyList<CharacterCinch.Mote>() to 0.0 else CharacterCinch.motes(it) } ?: (emptyList<CharacterCinch.Mote>() to 0.0)
        val R = r0 * cinchBody.scale

        // Every body transform feeds the same projected points for the combined glow and crisp pass.
        val reply = CharacterReply.frame(p.mode, et)
        var rotation = reply.rot; var ty = reply.ty * s - reply.pitch * R * 0.2; var sx = reply.sx; var sy = reply.sy
        val replyGlow = reply.glow
        var spin = reply.spin
        if (p.mode == Mode.GREET) {
            val bow = sin(min(1.0, et / 0.55) * PI) * 0.14
            rotation = bow * 0.5; ty = bow * s * 0.12
        } else if (p.mode == Mode.PONDER) {
            rotation = -0.1 * sin(min(1.0, et * 1.4) * PI)
        } else if (p.mode == Mode.CONFUSED) {
            rotation = sin(et * PI * 3) * 0.08 * sin(et * PI)
            spin += sin(et * PI * 5) * 0.9 * sin(et * PI) * 0.2
        } else if (p.mode == Mode.FIDGET) {
            if (p.variant == Fidget.ROLL) spin += easeInOut(clamp01((et - 0.08) / 0.75)) * PI
            if (p.variant == Fidget.YAWN) { val y = pulse(et, 0.12, 0.62); sy = 1 + 0.16 * y; sx = 1 - 0.09 * y }
            // The corkscrew leans into the wormhole and stretches with the speed.
            if (warp != null) { rotation = warp.rot; sx = warp.sx; sy = warp.sy }
            // The wish: one small bow.
            else if (meteor != null && meteor.wish > 0) ty = meteor.wish * R * 0.07
        }
        pen.opacity *= CharacterSky.dim(p)
        val poseCos = cos(rotation); val poseSin = sin(rotation)
        fun posed(x: Double, y: Double): Pt {
            val dx = (x - c) * sx; val dy = (y - c) * sy
            return Pt(c + dx * poseCos - dy * poseSin, c + ty + dx * poseSin + dy * poseCos)
        }

        // The ambient glow, breathing while listening.
        val glowA = haloBoost * cur.glow * (warp?.glow ?: 1.0) * (nova?.glow ?: 1.0) *
            // The hush sinks the glow; a meteor's light on the frame lifts it.
            (1 - 0.7 * meteorHush) * (1 + 3 * meteorLit) * (0.1 + heat * 0.16 + cur.breath * 0.6 * (0.5 + 0.5 * sin(now / 650))) + replyGlow * 0.18 +
            (p.calm?.let { it.light(0) * 0.25 * cur.flat } ?: 0.0) +
            cinchKz * 0.08 * (0.4 + 0.6 * cinchFlight.second) + cinchLift * 0.3
        pen.fill(
            PenPath.rect(Rect(0.0, 0.0, s, s)),
            Shading.Radial(PenGradient.colors(bright.color(glowA), bright.color(0.0)), Pt(c, c), 0.0, s / 2),
        )

        // Each point rests on its ring, unseen until an emote takes it. A spin turns the ripple and the points
        // together; listening settles the ripple to still circles.
        val points = cache.points; val sky = cache.sky; val prims = cache.prims
        val f = cur.flat * cur.flat * (3 - 2 * cur.flat)
        val turn = spin * CharacterOrb.TURNS
        val ripple = CharacterOrb.Ripple(
            p.a * 2.4 + now / 1000 * 0.3, p.b * 3 + now / 1000 * 0.2,
            (CharacterOrb.RIPPLE + CharacterOrb.HEAT_RIPPLE * heat) * (1 - f) + cur.jitter * sin(et * PI) * 0.09, turn,
        )
        for (i in 0 until 16) {
            val slot = slots[i]
            val angle = slot.k.toDouble() / slot.n * 2 * PI - PI / 2 + (if (slot.ring == 1) PI / 6 else 0.0) + turn
            val (x, y) = CharacterOrb.point(slot.ring, angle, c, R, ripple)
            val point = points[i]
            point.x = x; point.y = y; point.depth = 1.1; point.w = ringNear[slot.ring]
        }
        for (i in 0 until 16) {
            val point = points[i]
            val jitter = cur.jitter * sin(et * PI) * 0.09 * R
            point.x += CharacterSky.twinkle(now / 1000 * 14 + i * 3.1) * jitter
            point.y += CharacterSky.twinkle(now / 1000 * 13 + i * 5.7) * jitter
            if (warp != null && warp.jitter > 0.0005) {
                // The tunnel's tremble at warp speed.
                point.x += CharacterSky.twinkle(now / 1000 * 14 + i * 3.1) * warp.jitter * R
                point.y += CharacterSky.twinkle(now / 1000 * 13 + i * 5.7) * warp.jitter * R
            }
            val placed = CharacterSky.place(i, Pt(point.x, point.y), p, c, R)
            if (warp != null && p.variant == Fidget.SPHERE) {
                CharacterWarp.sphereVertex(i, placed.point, et, c, R, now / 1000)?.let { (rim, progress) ->
                    placed.point = rim; placed.progress = progress
                }
            }
            if (nova != null) {
                val rank = max(0, CharacterSky.winding.indexOf(i)).toDouble()
                val v = CharacterSupernova.vertex(i, rank, placed.point, et, c, R, now / 1000)
                placed.point = v.point; placed.progress = v.progress; placed.scale *= v.scale; placed.white = max(placed.white, v.white)
                v.trail?.let { trail ->
                    trails += CharacterSupernova.DrawnTrail(posed(v.point.x, v.point.y), trail.angle + rotation, trail.k)
                }
            }
            if (meteorVariant == Fidget.STORM) {
                // The storm: the frame fades where it stands and its points come home down the stream, inner cell first.
                val v = CharacterMeteors.stormVertex(CharacterSky.windingRank[i], et)
                stormProgress[i] = v.progress
                placed.scale *= v.scale; placed.white = max(placed.white, v.white); placed.fade *= v.fade
            }
            // In the hush each point twinkles as a star, and a meteor's light lights it.
            if (meteorHush > 0.001 || meteorLit > 0.001) {
                val twinkle = meteorHush * (0.5 + 0.5 * CharacterSky.twinkle(now / 1000 * 3.1 + i * 2.3))
                placed.white = maxOf(placed.white, 0.55 * twinkle, 0.8 * meteorLit)
            }
            sky[i] = placed
            val at = posed(placed.point.x, placed.point.y)
            point.x = at.x; point.y = at.y
            if (meteorVariant == Fidget.STORM) {
                cache.stormHome[2 * i] = (point.x - c) * 280 / s
                cache.stormHome[2 * i + 1] = (point.y - c) * 280 / s
                CharacterMeteors.stormVertex(CharacterSky.windingRank[i], et).glint?.let { q ->
                    stormGlints += CharacterMeteors.Glint(Pt(point.x, point.y), q)
                }
            }
            placed.w?.let { w -> point.w += (w - point.w) * placed.progress }
        }

        // The rings' outlines, posed like the points, and how much of the body is still liquid: what an emote has not
        // taken. The rings give up exactly this much light and the points and strands take it.
        val outlines = List(3) { ring -> CharacterOrb.ring(ring, c, R, ripple).map { (x, y) -> posed(x, y) } }
        val loose = min(1.0, maxOf(sky.maxOf { it.progress }, stormProgress.max(), meteorHush, squeeze))

        // Resolve every edge and dot once; the halo and the crisp pass both replay them.
        val neon = heat
        for ((i, edge) in edges.withIndex()) {
            val (p0, q0) = edge
            prims.edgeSkip[i] = true
            val P = points[p0]; val Q = points[q0]
            val depth = (P.depth + Q.depth) / 2 - 0.9
            var alpha = max(0.3, min(0.9, 0.35 + depth * 0.5)) * boost
            if (cur.shimmer > 0) alpha *= 1 - cur.shimmer * 0.3 * (0.5 + 0.5 * sin(now / 240 + i * 2.7))
            alpha *= 1 - min(sky[p0].progress, sky[q0].progress) * 0.97
            // A storm's wire fades by the farther of its two ends, so it knits again only once both are home.
            if (meteorVariant != null) alpha *= meteorWire * (1 - max(stormProgress[p0], stormProgress[q0]) * 0.97)
            // The cinch dims the outer cell and lifts every wire at its end.
            if (P.w > 0 && Q.w > 0) alpha *= cinchBody.outer
            alpha *= (1 + 0.5 * cinchLift) * (1 + 0.5 * squeeze) * loose
            if (alpha < 0.02) continue
            val m = maxOf(clamp01(0.5 + (P.w + Q.w) * 0.35), squeeze)
            prims.edgeSkip[i] = false
            prims.edgeMix[i] = max(m, 0.6 * meteorLit)
            prims.edgeAlpha[i] = min(1.0, alpha * (0.85 + 0.15 * m) * (1 + 0.9 * p.flicker * CharacterFlicker.wire(i, now)))
            prims.edgeCore[i] = maxOf(
                if (neon > 0.02 && m > 0.5) min(1.0, alpha) * neon * 0.85 else 0.0,
                min(1.0, p.flicker * CharacterFlicker.wire(i, now) * 0.7),
                // A supernova's falling frame runs white-hot as it is squeezed.
                if (squeeze > 0.02) min(1.0, alpha) * 0.7 * squeeze else 0.0,
            )
        }
        for (i in 0 until 16) {
            val P = points[i]
            val fade = loose * sky[i].fade
            val pulseK = 1 + cur.pulse * 0.6 * max(0.0, sin(now / 300 + i * 0.8))
            val m = clamp01(0.5 + P.w * 0.6)
            prims.dotMix[i] = m
            prims.dotR[i] = (2.1 + 0.7 * m) * pulseK * (s / 280) * sky[i].scale
            prims.dotAlpha[i] = min(1.0, max(0.65, min(1.0, 0.6 + (P.depth - 0.9) * 0.5)) * boost) * fade * (1 + 0.4 * cinchLift)
            prims.dotCore[i] = max(if (heat > 0.02 && m > 0.4 && fade > 0.5) heat * fade else 0.0, sky[i].white)
        }

        p.cinch?.let { frame ->
            CharacterCinch.drawUnder(frame, cinchK, p.cinchGate, cinchFlight.second, p.still, c, r0, s, dimUse, bright, boost, pen)
        }
        // The rings: breathing with the calm light while listening, wavering with a token flicker, the outer one
        // dimming in a cinch.
        val calmBreath = (p.calm?.let { it.light(0) / CharacterCalm.breathMax } ?: 0.0) * f
        val liquid = (1 - loose) * boost * (1 - 0.58 * meteorHush) * (1 + 0.5 * cinchLift)
        val ringPaths = outlines.map { outline ->
            val path = PenPath()
            for ((k, point) in outline.withIndex()) if (k == 0) path.moveTo(point) else path.lineTo(point)
            path.close()
            path
        }
        val ringAlpha = List(3) { ring ->
            val shimmer = 1 - cur.shimmer * 0.3 * (0.5 + 0.5 * sin(now / 240 + ring * 2.7))
            val waver = 1 + 0.85 * (if (p.flicker > 0) p.flicker * CharacterFlicker.wire(ring, now) else 0.0)
            val outer = if (ring == 0) cinchBody.outer else 1.0
            min(1.0, (0.5 - ring * 0.1 + heat * 0.2 + calmBreath * 0.3) * liquid * shimmer * waver * outer)
        }
        val ringFill = 0.14 + heat * 0.06
        val ringStroke = StrokeStyle(lineWidth = 1.5 * (1 + cur.pulse * 0.3 * max(0.0, sin(now / 300))), lineJoin = LineJoin.ROUND)
        fun drawRings(target: ScenePen, color: RGB) {
            for ((ring, path) in ringPaths.withIndex()) {
                if (ringAlpha[ring] <= 0.01) continue
                target.fill(path, Shading.Color(color.color(ringAlpha[ring] * ringFill)))
                target.stroke(path, Shading.Color(color.color(ringAlpha[ring])), ringStroke)
            }
        }
        // The halo: every hot primitive in one tint, accumulated, blurred once and laid under the wires.
        val halo = min(1.6, neon * haloBoost)
        if (halo > 0.02) {
            val tint = hot.mix(RGB(255.0, 236.0, 200.0), 0.3)
            pen.blurredLayer(Rect(0.0, 0.0, s, s), 7 * halo * (s / 280), min(1.0, 0.9 * halo)) { mask ->
                mask.blend = PenBlend.ADDITIVE
                drawRings(mask, tint)
                paint(prims, points, mask) { _, _ -> tint }
            }
        }
        if (nova != null) CharacterSupernova.drawUnder(et, trails, c, R, bright, bg, boost, pen)
        if (warp != null && p.variant == Fidget.SPHERE) CharacterWarp.drawSphere(et, c, R, now / 1000, bright, bg, boost, pen)
        CharacterSky.draw(p, false, pen, c, R, bright.color(1.0), bg.color(1.0))
        val edgeCore = bright.mix(RGB(255.0, 244.0, 224.0), 0.75); val dotCore = bright.mix(RGB(255.0, 248.0, 235.0), 0.8)
        drawRings(pen, bright)
        paint(prims, points, pen) { kind, mix ->
            when (kind) {
                Kind.EDGE -> dimUse.mix(bright, mix)
                Kind.EDGE_CORE -> edgeCore
                Kind.DOT -> dimUse.mix(bright, max(mix, 0.35))
                Kind.DOT_CORE -> dotCore
            }
        }

        val calm = p.calm
        if (calm != null && f > 0.01) {
            // The slow breath lights the rings: a soft wide stroke under a bright thin one. On a light background a white
            // core would vanish, so the rings take the accent there.
            val lightBg = (bg.r + bg.g + bg.b) / 3 > 128
            val wide = if (lightBg) acc else bright; val core = if (lightBg) acc else bright.mix(RGB(255.0, 248.0, 235.0), 0.8)
            for (index in 0 until 2) {
                val light = min(1.0, calm.light(index)) * f
                if (light < 0.02) continue
                for ((width, color, alpha) in listOf(Triple(7.0, wide, 0.2 * light), Triple(3.2, wide, 0.34 * light), Triple(1.5, core, min(1.0, 0.95 * light)))) {
                    pen.stroke(ringPaths[index], Shading.Color(color.color(alpha)), StrokeStyle(lineWidth = width * s / 280, lineJoin = LineJoin.ROUND))
                }
            }
        }
        if (stormGlints.isNotEmpty()) CharacterMeteors.drawGlints(stormGlints, bright, bg, boost, s / 280, pen)
        CharacterSky.draw(p, true, pen, c, R, bright.color(1.0), bg.color(1.0))
        val cinchFrame = p.cinch
        if (cinchFrame != null && cinchFlight.first.isNotEmpty()) {
            val corners = points.filter { it.w > 0 }.map { Pt(it.x, it.y) }
            CharacterCinch.drawOver(
                cinchFrame, cinchFlight.first, cinchK, p.cinchGate, c, r0, s,
                corners.ifEmpty { points.map { Pt(it.x, it.y) } }, bright, pen,
            )
        }

        // The eyes: two soft lights inside the inner ring, with white-hot cores, on the wires' colour family.
        val eyeBase = acc.mix(hot, heat); val eyeCol = eyeBase.mix(RGB(255.0, 246.0, 230.0), 0.45)
        val gxo = p.eyeX * R * 0.1; val gyo = p.eyeY * R * 0.08
        // The supernova draws the eyes in through the collapse and opens them wide after.
        val gather = novaEyes?.gather ?: 1.0
        val novaWide = (novaEyes?.let { it.wide * (0.6 + 0.4 * it.gather) } ?: 1.0) * (meteorEyes?.wide ?: 1.0)
        val pxo = sin(p.a) * R * 0.05 * (1 - f); val pyo = sin(p.b * 0.8) * R * 0.04 * (1 - f)
        val eyes = listOf(-1.0, 1.0).map { side ->
            val base = posed(c + (side * R * 0.34 + gxo + pxo) * gather, c + (-R * 0.1 + gyo + pyo) * gather)
            side to CharacterSky.eye(side, base, p, c, R)
        }.sortedBy { it.second.z }
        val bodyOpacity = pen.opacity
        for ((side, eye) in eyes) {
            val e = eye.point
            pen.opacity = bodyOpacity * eye.alpha
            val lid = max(p.lid, if (side == 1.0) p.wink else 0.0)
            val open = (1 - lid) * cur.eyeScale
            val rw = R * 0.085 * cur.eyeScale * eye.depth * novaWide
            val socket = rw * 3.2
            pen.fill(circlePath(e.x, e.y, socket), Shading.Radial(PenGradient.colors(bg.color(0.75), bg.color(0.0)), Pt(e.x, e.y), 0.0, socket))
            if (p.happy > 0.5) {
                val arc = PenPath()
                for (k in 0..16) {
                    val angle = PI * (1.15 + 0.7 * k / 16)
                    val point = Pt(e.x + cos(angle) * rw * 1.15, e.y + rw * 0.7 + sin(angle) * rw * 1.15)
                    if (k == 0) arc.moveTo(point) else arc.lineTo(point)
                }
                pen.stroke(arc, Shading.Color(eyeCol.color(0.95)), StrokeStyle(lineWidth = max(1.4, rw * 0.5), lineCap = LineCap.ROUND, lineJoin = LineJoin.ROUND))
            } else if (open < 0.12) {
                pen.stroke(
                    PenPath.line(Pt(e.x - rw, e.y), Pt(e.x + rw, e.y)), Shading.Color(eyeCol.color(0.8)),
                    StrokeStyle(lineWidth = max(1.2, rw * 0.4), lineCap = LineCap.ROUND),
                )
            } else {
                val rh = rw * 1.35 * max(0.1, open); val glowR = rw * 2.1
                pen.fill(
                    circlePath(e.x, e.y, glowR),
                    Shading.Radial(
                        PenGradient(
                            listOf(
                                PenGradient.Stop(eyeCol.color(0.95), 0.0), PenGradient.Stop(eyeBase.color(0.5), 0.45),
                                PenGradient.Stop(eyeBase.color(0.0), 1.0),
                            ),
                        ),
                        Pt(e.x, e.y), 0.0, glowR,
                    ),
                )
                // The core leads the light along the gaze by half its offset, the desktop's resting pupil shift.
                val core = Rect(e.x + gxo * 0.5 - rw * 0.62, e.y + gyo * 0.5 - rh * 0.62, rw * 1.24, rh * 1.24)
                pen.fill(PenPath.ellipse(core), Shading.Color(RGB(255.0, 248.0, 235.0).color(0.95)))
            }
        }
        pen.opacity = bodyOpacity
        CharacterGarnish.draw(p, pen, c, R, s, bright.color(1.0), eyes.map { it.second.point }) { x, y -> posed(x, y) }
    }

    private fun paint(prims: Primitives, points: Array<Point>, pen: ScenePen, color: (Kind, Double) -> RGB) {
        val wire = StrokeStyle(lineWidth = 1.4, lineCap = LineCap.ROUND); val filament = StrokeStyle(lineWidth = 0.7, lineCap = LineCap.ROUND)
        for ((i, edge) in edges.withIndex()) {
            if (prims.edgeSkip[i]) continue
            val (p, q) = edge
            val line = PenPath.line(Pt(points[p].x, points[p].y), Pt(points[q].x, points[q].y))
            pen.stroke(line, Shading.Color(color(Kind.EDGE, prims.edgeMix[i]).color(prims.edgeAlpha[i])), wire)
            if (prims.edgeCore[i] > 0) pen.stroke(line, Shading.Color(color(Kind.EDGE_CORE, 0.0).color(prims.edgeCore[i])), filament)
        }
        for (i in 0 until 16) {
            if (prims.dotAlpha[i] <= 0.01) continue
            val P = points[i]; val r = prims.dotR[i]
            pen.fill(circlePath(P.x, P.y, r), Shading.Color(color(Kind.DOT, prims.dotMix[i]).color(prims.dotAlpha[i])))
            if (prims.dotCore[i] > 0) pen.fill(circlePath(P.x, P.y, r * 0.45), Shading.Color(color(Kind.DOT_CORE, 0.0).color(prims.dotCore[i])))
        }
    }
}
