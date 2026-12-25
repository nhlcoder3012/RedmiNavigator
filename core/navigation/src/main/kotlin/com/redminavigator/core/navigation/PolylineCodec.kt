package com.redminavigator.core.navigation

import com.redminavigator.core.model.GeoPoint
import kotlin.math.pow
import kotlin.math.roundToLong

/** Google encoded polyline. precision 5 = Vietmap/GraphHopper/Google, 6 = Valhalla/OSRM polyline6. */
object PolylineCodec {

    fun decode(encoded: String, precision: Int = 5): List<GeoPoint> {
        val factor = 10.0.pow(precision)
        val out = ArrayList<GeoPoint>(encoded.length / 4)
        var index = 0
        var lat = 0L
        var lon = 0L
        while (index < encoded.length) {
            val dLat = readValue(encoded, index).also { index = it.second }.first
            if (index >= encoded.length) break
            val dLon = readValue(encoded, index).also { index = it.second }.first
            lat += dLat
            lon += dLon
            out += GeoPoint(lat / factor, lon / factor)
        }
        return out
    }

    fun encode(points: List<GeoPoint>, precision: Int = 5): String {
        val factor = 10.0.pow(precision)
        val sb = StringBuilder(points.size * 6)
        var prevLat = 0L
        var prevLon = 0L
        for (p in points) {
            val lat = (p.lat * factor).roundToLong()
            val lon = (p.lon * factor).roundToLong()
            writeValue(sb, lat - prevLat)
            writeValue(sb, lon - prevLon)
            prevLat = lat
            prevLon = lon
        }
        return sb.toString()
    }

    private fun readValue(s: String, start: Int): Pair<Long, Int> {
        var result = 0L
        var shift = 0
        var i = start
        while (i < s.length) {
            val b = s[i++].code - 63
            result = result or ((b and 0x1f).toLong() shl shift)
            shift += 5
            if (b < 0x20) break
        }
        val value = if (result and 1L != 0L) (result shr 1).inv() else result shr 1
        return value to i
    }

    private fun writeValue(sb: StringBuilder, value: Long) {
        var v = if (value < 0) (value shl 1).inv() else value shl 1
        while (v >= 0x20) {
            sb.append(((0x20 or (v and 0x1f).toInt()) + 63).toChar())
            v = v shr 5
        }
        sb.append((v + 63).toInt().toChar())
    }
}
