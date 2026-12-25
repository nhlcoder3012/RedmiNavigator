package com.redminavigator.core.smartwatch

import com.redminavigator.core.model.GeoPoint
import com.redminavigator.core.model.ManeuverType
import com.redminavigator.core.navigation.Geo
import com.redminavigator.core.navigation.NavState
import com.redminavigator.core.navigation.PolylineCodec
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Compact phone -> watch protocol (version 1). The Vela `interconnect` API delivers data as a
 * String, so short JSON is used. Short keys save bytes.
 * Full description: docs/04-giao-thuc-dong-ho.md
 */
object WatchProtocol {
    const val VERSION = 1

    /** Short maneuver code, used for the arrow icon on the watch. */
    fun code(type: ManeuverType?): String = when (type) {
        null -> "-"
        ManeuverType.DEPART -> "D"
        ManeuverType.CONTINUE -> "S"
        ManeuverType.SLIGHT_LEFT -> "SL"
        ManeuverType.LEFT -> "L"
        ManeuverType.SHARP_LEFT -> "HL"
        ManeuverType.SLIGHT_RIGHT -> "SR"
        ManeuverType.RIGHT -> "R"
        ManeuverType.SHARP_RIGHT -> "HR"
        ManeuverType.KEEP_LEFT -> "KL"
        ManeuverType.KEEP_RIGHT -> "KR"
        ManeuverType.UTURN_LEFT, ManeuverType.UTURN_RIGHT -> "U"
        ManeuverType.ROUNDABOUT -> "RB"
        ManeuverType.EXIT_ROUNDABOUT -> "RX"
        ManeuverType.VIA -> "V"
        ManeuverType.ARRIVE -> "A"
    }

    private fun esc(s: String) = buildString {
        for (c in s) when (c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            else -> if (c < ' ') append(' ') else append(c)
        }
    }

    private fun f6(v: Double) = String.format(Locale.US, "%.6f", v).trimEnd('0').trimEnd('.')

    /** Route: geometry encoded as polyline precision 5 (~1 m), very compact. */
    fun route(id: String, points: List<GeoPoint>, distanceM: Double, durationS: Double): String =
        """{"t":"ROUTE","v":$VERSION,"id":"${esc(id)}","pl":"${esc(PolylineCodec.encode(points, 5))}","d":${distanceM.roundToInt()},"s":${durationS.roundToInt()}}"""

    fun state(seq: Long, s: NavState, statusCode: String): String {
        val m = s.nextManeuver
        val street = m?.streetName?.take(32)?.let { esc(it) } ?: ""
        return buildString {
            append("""{"t":"STATE","v":$VERSION,"q":$seq,"id":"${esc(s.route.id)}"""")
            append(""","la":${f6(s.snapped.lat)},"lo":${f6(s.snapped.lon)},"h":${s.headingDeg.roundToInt()}""")
            append(""","m":"${code(m?.type)}","md":${s.distanceToManeuverMeters.roundToInt()}""")
            if (m?.roundaboutExit != null) append(""","rx":${m.roundaboutExit}""")
            append(""","st":"$street","r":${s.remainingMeters.roundToInt()},"e":${s.remainingSeconds.roundToInt()}""")
            append(""","s":"$statusCode"}""")
        }
    }

    fun alert(text: String, vibrate: String): String =
        """{"t":"ALERT","v":$VERSION,"x":"${esc(text.take(60))}","vb":"$vibrate"}"""

    fun end(reason: String): String = """{"t":"END","v":$VERSION,"r":"${esc(reason)}"}"""
}

/**
 * Decides when to send STATE to the watch: only on a meaningful change,
 * to save Bluetooth and the watch battery.
 */
class WatchStateThrottler(
    private val minIntervalMillis: Long = 1_000,
    private val minMoveMeters: Double = 8.0,
    private val minHeadingDelta: Double = 12.0,
    private val keepAliveMillis: Long = 10_000,
) {
    private var lastTime = Long.MIN_VALUE / 2
    private var lastPoint: GeoPoint? = null
    private var lastHeading = 0.0
    private var lastManeuver: String? = null
    private var lastDistBucket = -1
    private var lastStatus: String? = null
    private var lastRouteId: String? = null

    fun shouldSend(s: NavState, status: String, now: Long): Boolean {
        val maneuverKey = "${s.nextManeuverIndex}:${code(s)}"
        val bucket = distanceBucket(s.distanceToManeuverMeters)
        val important = maneuverKey != lastManeuver || bucket != lastDistBucket ||
            status != lastStatus || s.route.id != lastRouteId
        val sinceLast = now - lastTime
        if (!important && sinceLast < minIntervalMillis) return false
        val moved = lastPoint?.let { Geo.distance(it, s.snapped) } ?: Double.MAX_VALUE
        val turned = Geo.angleDiff(lastHeading, s.headingDeg)
        val send = important || moved >= minMoveMeters || turned >= minHeadingDelta || sinceLast >= keepAliveMillis
        if (send) {
            lastTime = now
            lastPoint = s.snapped
            lastHeading = s.headingDeg
            lastManeuver = maneuverKey
            lastDistBucket = bucket
            lastStatus = status
            lastRouteId = s.route.id
        }
        return send
    }

    private fun code(s: NavState) = WatchProtocol.code(s.nextManeuver?.type)

    /** The distance shown on the watch only needs updating when it changes "bucket". */
    private fun distanceBucket(d: Double): Int = when {
        d < 100 -> (d / 10).toInt()
        d < 1000 -> 10 + (d / 50).toInt()
        else -> 40 + (d / 100).toInt()
    }
}

object Simplify {
    /** Douglas–Peucker simplification with a tolerance in meters. */
    fun douglasPeucker(points: List<GeoPoint>, toleranceMeters: Double): List<GeoPoint> {
        if (points.size < 3) return points
        val keep = BooleanArray(points.size)
        keep[0] = true; keep[points.lastIndex] = true
        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.addLast(0 to points.lastIndex)
        while (stack.isNotEmpty()) {
            val (s, e) = stack.removeLast()
            var maxD = 0.0
            var idx = -1
            for (i in s + 1 until e) {
                val d = perpendicular(points[i], points[s], points[e])
                if (d > maxD) { maxD = d; idx = i }
            }
            if (idx >= 0 && maxD > toleranceMeters) {
                keep[idx] = true
                stack.addLast(s to idx)
                stack.addLast(idx to e)
            }
        }
        return points.filterIndexed { i, _ -> keep[i] }
    }

    private fun perpendicular(p: GeoPoint, a: GeoPoint, b: GeoPoint): Double {
        val g = com.redminavigator.core.navigation.RouteGeometry(listOf(a, b))
        return g.project(p).crossTrack
    }
}
