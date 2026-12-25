package com.redminavigator.core.routing

import com.redminavigator.core.routing.valhalla.ValhallaProvider
import com.redminavigator.core.routing.vietmap.VietmapProvider
import okhttp3.OkHttpClient

/** Map/routing service configuration, read from secrets.properties at build time. Never hardcoded. */
data class RoutingConfig(
    val vietmapApiKey: String,
    val vietmapBaseUrl: String,
    val routingProvider: String,
    val valhallaBaseUrl: String,
)

object RoutingFactory {

    fun routing(config: RoutingConfig, client: OkHttpClient): RoutingProvider =
        when (config.routingProvider.lowercase()) {
            "valhalla" ->
                if (config.valhallaBaseUrl.isBlank()) UnconfiguredProvider("Chưa cấu hình VALHALLA_BASE_URL trong secrets.properties")
                else ValhallaProvider(config.valhallaBaseUrl, client)
            else ->
                if (config.vietmapApiKey.isBlank()) UnconfiguredProvider("Chưa cấu hình VIETMAP_API_KEY trong secrets.properties")
                else VietmapProvider(config.vietmapBaseUrl, config.vietmapApiKey, client)
        }

    fun search(config: RoutingConfig, client: OkHttpClient): PlaceSearchProvider =
        if (config.vietmapApiKey.isBlank()) UnconfiguredProvider(
            "Chưa cấu hình VIETMAP_API_KEY nên chưa tìm kiếm được. Hãy nhấn giữ trên bản đồ để chọn điểm đến."
        ) else VietmapProvider(config.vietmapBaseUrl, config.vietmapApiKey, client)
}
