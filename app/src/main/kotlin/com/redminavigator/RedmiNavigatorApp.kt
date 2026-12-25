package com.redminavigator

import android.app.Application
import android.content.Context
import com.redminavigator.core.notification.NavNotifier
import com.redminavigator.core.routing.RoutingFactory
import com.redminavigator.core.routing.defaultHttpClient
import com.redminavigator.core.smartwatch.UnavailableWatchBridge
import com.redminavigator.core.smartwatch.WatchBridge
import com.redminavigator.data.AppPreferences
import com.redminavigator.navigation.NavigationController

class RedmiNavigatorApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}

/** Manual DI: one object per process. */
class AppContainer(context: Context) {
    private val http = defaultHttpClient()
    val routing = RoutingFactory.routing(AppConfig.routing, http)
    val search = RoutingFactory.search(AppConfig.routing, http)
    val prefs = AppPreferences(context)
    val notifier = NavNotifier(context, R.drawable.ic_nav)

    /** No data channel to the watch has been verified yet (Spike G0). */
    val watchBridge: WatchBridge = UnavailableWatchBridge()

    val navigation = NavigationController(context, routing, prefs)
}

val Context.container: AppContainer get() = (applicationContext as RedmiNavigatorApp).container
