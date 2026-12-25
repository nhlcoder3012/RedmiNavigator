package com.redminavigator.core.smartwatch

import com.redminavigator.core.model.Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class WatchLink(val labelVi: String) {
    /** No data channel to the watch yet (Spike G0 not verified). */
    NOT_AVAILABLE("Chưa có kênh dữ liệu"),
    CONNECTING("Đang kết nối"),
    CONNECTED("Đã kết nối"),
    ERROR("Lỗi kết nối"),
}

data class WatchStatus(
    val link: WatchLink,
    val transport: String,
    val detail: String = "",
)

/**
 * Data channel to the watch app (Vela JS .rpk). Possible implementations (Phase 4):
 * - Xiaomi Wear SDK through Mi Fitness (needs Xiaomi to grant access)
 * - Gadgetbridge Intent API (SEND_WATCH_APP_MESSAGE)
 * The navigation engine NEVER depends on this interface.
 */
interface WatchBridge {
    val status: StateFlow<WatchStatus>

    /** Send one message (compact JSON from [WatchProtocol]). Returns false if not sent. */
    suspend fun send(message: String): Boolean
}

/** Default when no channel has been verified: honestly reports "not available". */
class UnavailableWatchBridge(reason: String = "Chờ Spike G0 xác minh kênh truyền tới Redmi Watch 6") : WatchBridge {
    private val _status = MutableStateFlow(WatchStatus(WatchLink.NOT_AVAILABLE, "none", reason))
    override val status: StateFlow<WatchStatus> = _status.asStateFlow()
    override suspend fun send(message: String): Boolean = false
}

/** Route data ready to send to the watch (geometry simplified to reduce Bluetooth load). */
data class WatchRoutePayload(val routeId: String, val message: String, val pointCount: Int, val bytes: Int)

fun buildRoutePayload(route: Route, toleranceMeters: Double = 6.0): WatchRoutePayload {
    val simplified = Simplify.douglasPeucker(route.geometry, toleranceMeters)
    val msg = WatchProtocol.route(route.id, simplified, route.distanceMeters, route.durationSeconds)
    return WatchRoutePayload(route.id, msg, simplified.size, msg.toByteArray(Charsets.UTF_8).size)
}
