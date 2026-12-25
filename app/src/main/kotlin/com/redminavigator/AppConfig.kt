package com.redminavigator

import com.redminavigator.core.routing.RoutingConfig

/** Configuration built from BuildConfig (read from secrets.properties at build time). */
object AppConfig {
    private const val OPENFREEMAP_STYLE = "https://tiles.openfreemap.org/styles/liberty"

    val routing = RoutingConfig(
        vietmapApiKey = BuildConfig.VIETMAP_API_KEY,
        vietmapBaseUrl = BuildConfig.VIETMAP_BASE_URL.ifBlank { "https://maps.vietmap.vn" },
        routingProvider = BuildConfig.ROUTING_PROVIDER.ifBlank { "vietmap" },
        valhallaBaseUrl = BuildConfig.VALHALLA_BASE_URL,
    )

    val styleUrl: String = when {
        BuildConfig.MAP_STYLE_URL.isNotBlank() -> BuildConfig.MAP_STYLE_URL
        BuildConfig.VIETMAP_TILEMAP_KEY.isNotBlank() ->
            "https://maps.vietmap.vn/maps/styles/tm/style.json?apikey=${BuildConfig.VIETMAP_TILEMAP_KEY}"
        else -> OPENFREEMAP_STYLE
    }

    val mapSource: String = when {
        BuildConfig.MAP_STYLE_URL.isNotBlank() -> "Tùy chỉnh"
        BuildConfig.VIETMAP_TILEMAP_KEY.isNotBlank() -> "Vietmap"
        else -> "OpenFreeMap (OSM)"
    }

    val searchConfigured: Boolean get() = routing.vietmapApiKey.isNotBlank()

    /** Missing-configuration warnings, shown to the user. */
    fun warnings(): List<String> = buildList {
        if (routing.vietmapApiKey.isBlank()) add("Chưa có VIETMAP_API_KEY: chưa tìm kiếm được địa điểm.")
        when (routing.routingProvider.lowercase()) {
            "valhalla" -> if (routing.valhallaBaseUrl.isBlank()) add("Chưa có VALHALLA_BASE_URL: chưa tìm đường được.")
            else -> if (routing.vietmapApiKey.isBlank()) add("Chưa có VIETMAP_API_KEY: chưa tìm đường được.")
        }
    }
}
