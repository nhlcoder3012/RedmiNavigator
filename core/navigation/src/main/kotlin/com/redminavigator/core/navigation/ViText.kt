package com.redminavigator.core.navigation

import com.redminavigator.core.model.Maneuver
import com.redminavigator.core.model.ManeuverType
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Short Vietnamese instruction texts, for the phone screen, notifications and the watch. */
object ViText {
    const val OFF_ROUTE = "Bạn đang đi sai lộ trình"
    const val REROUTING = "Đang tính lại đường"
    const val REROUTED = "Đã cập nhật tuyến đường mới"
    const val REROUTE_FAILED = "Không tính lại được đường, đang thử lại"
    const val ARRIVED = "Đã đến điểm đến"
    const val GPS_LOST = "Mất tín hiệu GPS"
    const val GPS_RECOVERED = "Đã có lại tín hiệu GPS"

    fun verb(m: Maneuver): String = when (m.type) {
        ManeuverType.DEPART -> "Bắt đầu"
        ManeuverType.CONTINUE -> "Đi thẳng"
        ManeuverType.SLIGHT_LEFT -> "Chếch sang trái"
        ManeuverType.LEFT -> "Rẽ trái"
        ManeuverType.SHARP_LEFT -> "Rẽ gắt sang trái"
        ManeuverType.SLIGHT_RIGHT -> "Chếch sang phải"
        ManeuverType.RIGHT -> "Rẽ phải"
        ManeuverType.SHARP_RIGHT -> "Rẽ gắt sang phải"
        ManeuverType.KEEP_LEFT -> "Đi về bên trái"
        ManeuverType.KEEP_RIGHT -> "Đi về bên phải"
        ManeuverType.UTURN_LEFT, ManeuverType.UTURN_RIGHT -> "Quay đầu"
        ManeuverType.ROUNDABOUT -> m.roundaboutExit?.let { "Vào vòng xuyến, ra lối thứ $it" } ?: "Vào vòng xuyến"
        ManeuverType.EXIT_ROUNDABOUT -> "Ra khỏi vòng xuyến"
        ManeuverType.VIA -> "Đến điểm dừng"
        ManeuverType.ARRIVE -> "Đến điểm đến"
    }

    /** Rounded distance: "50 m", "250 m", "1,2 km". */
    fun distance(meters: Double): String = when {
        meters < 100 -> "${((meters / 10).roundToInt() * 10).coerceAtLeast(0)} m"
        meters < 1000 -> "${(meters / 50).roundToInt() * 50} m"
        meters < 10_000 -> String.format(java.util.Locale.forLanguageTag("vi-VN"), "%.1f km", meters / 1000)
        else -> "${(meters / 1000).roundToLong()} km"
    }

    fun duration(seconds: Double): String {
        val totalMin = (seconds / 60).roundToInt().coerceAtLeast(1)
        val h = totalMin / 60
        val m = totalMin % 60
        return when {
            h == 0 -> "$m phút"
            m == 0 -> "$h giờ"
            else -> "$h giờ $m phút"
        }
    }

    /** Text for an alert notification. */
    fun alert(m: Maneuver, band: AlertBand, distanceMeters: Double): String {
        val street = m.streetName?.takeIf { it.isNotBlank() }
        return when {
            m.type == ManeuverType.ARRIVE -> "Sắp đến điểm đến, còn ${distance(distanceMeters)}"
            band == AlertBand.NOW -> verb(m) + (street?.let { " vào $it" } ?: "")
            else -> "${verb(m)} sau ${distance(distanceMeters)}" + (street?.let { " vào $it" } ?: "")
        }
    }
}
