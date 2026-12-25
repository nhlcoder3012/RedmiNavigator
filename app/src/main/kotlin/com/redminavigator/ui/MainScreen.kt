package com.redminavigator.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.redminavigator.core.map.CameraMode
import com.redminavigator.core.map.NavMap
import com.redminavigator.core.map.UserMarker
import com.redminavigator.core.model.TravelMode
import com.redminavigator.core.navigation.SessionState
import com.redminavigator.core.navigation.SessionStatus
import com.redminavigator.core.navigation.ViText
import com.redminavigator.core.smartwatch.WatchStatus
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val NavGreen = Color(0xFF0B6E4F)
private val Blue = Color(0xFF1A73E8)

@Composable
fun MainScreen(vm: MainViewModel, hasLocationPermission: Boolean, requestLocation: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val nav by vm.nav.collectAsStateWithLifecycle()
    val watch by vm.watchStatus.collectAsStateWithLifecycle()
    val snackbar = androidx.compose.runtime.remember { SnackbarHostState() }

    LifecycleStartEffect(hasLocationPermission) {
        if (hasLocationPermission) vm.startBrowsingLocation()
        onStopOrDispose { vm.stopBrowsingLocation() }
    }
    LaunchedEffect(ui.message) {
        ui.message?.let { snackbar.showSnackbar(it); vm.consumeMessage() }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.startNavigation()
    }
    val startNav = {
        if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.startNavigation()
    }

    val navigating = nav.active
    val navState = nav.nav
    val userMarker = when {
        navigating && navState != null -> UserMarker(navState.snapped, navState.headingDeg)
        ui.myLocation != null -> UserMarker(ui.myLocation!!.point, ui.myLocation!!.bearingDeg?.toDouble())
        else -> null
    }
    val camera = if (navigating && ui.following && navState != null) {
        CameraMode.Follow(navState.snapped, navState.headingDeg)
    } else if (navigating) CameraMode.Free else ui.camera
    val routes = if (navigating) listOfNotNull(nav.route) else ui.routes
    val selected = if (navigating) 0 else ui.selectedRoute

    Box(Modifier.fillMaxSize()) {
        NavMap(
            styleUrl = vm.styleUrl,
            routes = routes,
            selectedRoute = selected,
            user = userMarker,
            destination = if (navigating) nav.destination else ui.destination?.location,
            camera = camera,
            onLongPress = vm::onMapLongPress,
            onUserGesture = vm::onUserGesture,
            modifier = Modifier.fillMaxSize(),
        )

        if (navigating) {
            NavigationOverlay(nav, ui.simulation.enabled, watch, ui.following, vm)
        } else {
            PlanningOverlay(ui, watch, hasLocationPermission, requestLocation, startNav, vm)
        }

        SnackbarHost(
            snackbar,
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 96.dp),
        )
    }
}

@Composable
private fun PlanningOverlay(
    ui: UiState,
    watch: WatchStatus,
    hasLocationPermission: Boolean,
    requestLocation: () -> Unit,
    startNav: () -> Unit,
    vm: MainViewModel,
) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(shape = RoundedCornerShape(28.dp), shadowElevation = 6.dp) {
                TextField(
                    value = ui.query,
                    onValueChange = vm::onQueryChange,
                    placeholder = { Text("Tìm địa điểm, địa chỉ…") },
                    singleLine = true,
                    leadingIcon = { Text("🔍", fontSize = 18.sp) },
                    trailingIcon = {
                        if (ui.query.isNotEmpty() || ui.destination != null) {
                            TextButton(onClick = vm::clearDestination) { Text("✕") }
                        }
                    },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (ui.searching) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (ui.suggestions.isNotEmpty()) {
                Card(elevation = CardDefaults.cardElevation(6.dp)) {
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(ui.suggestions, key = { it.id }) { s ->
                            Column(Modifier.fillMaxWidth().clickable { vm.onSuggestion(s) }.padding(14.dp)) {
                                Text(s.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(s.subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TravelMode.entries.forEach { m ->
                    FilterChip(
                        selected = ui.mode == m,
                        onClick = { vm.setMode(m) },
                        label = { Text(m.labelVi) },
                        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(containerColor = Color.White),
                    )
                }
                WatchChip(watch)
            }
            if (!hasLocationPermission) {
                InfoCard("Cần quyền vị trí để dẫn đường.", "Cấp quyền", requestLocation)
            }
            ui.savedTrip?.let { trip ->
                Card {
                    Column(Modifier.padding(12.dp)) {
                        Text("Hành trình chưa kết thúc tới: ${trip.destination.name}", fontWeight = FontWeight.SemiBold)
                        Row {
                            TextButton(onClick = vm::resumeSavedTrip) { Text("Tiếp tục dẫn đường") }
                            TextButton(onClick = vm::discardSavedTrip) { Text("Bỏ qua") }
                        }
                    }
                }
            }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars).padding(12.dp),
            horizontalAlignment = Alignment.End,
        ) {
            SmallFloatingActionButton(onClick = vm::recenter, containerColor = Color.White) { Text("◎", fontSize = 20.sp, color = Blue) }
            Spacer(Modifier.size(8.dp))
            if (ui.destination != null) {
                RoutePanel(ui, startNav, vm)
            } else {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Nhấn giữ trên bản đồ để chọn điểm đến, hoặc tìm kiếm ở ô phía trên.")
                        ui.warnings.forEach {
                            Text("⚠ $it", style = MaterialTheme.typography.bodySmall, color = Color(0xFFB06000))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoutePanel(ui: UiState, startNav: () -> Unit, vm: MainViewModel) {
    Card(Modifier.fillMaxWidth(), elevation = CardDefaults.cardElevation(8.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(ui.destination?.name ?: "", fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(ui.destination?.address ?: "", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (ui.routing) LinearProgressIndicator(Modifier.fillMaxWidth())
            ui.routes.forEachIndexed { i, r ->
                val sel = i == ui.selectedRoute
                Row(
                    Modifier.fillMaxWidth()
                        .background(if (sel) Color(0xFFE8F0FE) else Color.Transparent, RoundedCornerShape(10.dp))
                        .clickable { vm.selectRoute(i) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(10.dp).background(if (sel) Blue else Color(0xFF9AA0A6), CircleShape))
                    Spacer(Modifier.width(10.dp))
                    Text(ViText.duration(r.durationSeconds), fontWeight = FontWeight.Bold, color = if (sel) NavGreen else Color.Unspecified)
                    Spacer(Modifier.width(10.dp))
                    Text(ViText.distance(r.distanceMeters))
                    Spacer(Modifier.weight(1f))
                    Text(if (i == 0) "Đề xuất · ${r.provider}" else "Thay thế", style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = ui.simulation.enabled, onCheckedChange = { vm.setSimulation(it, ui.simulation.detour) })
                Spacer(Modifier.width(8.dp))
                Text("Mô phỏng GPS (thử nghiệm)", style = MaterialTheme.typography.bodySmall)
                if (ui.simulation.enabled) {
                    Checkbox(checked = ui.simulation.detour, onCheckedChange = { vm.setSimulation(true, it) })
                    Text("lệch tuyến", style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = ui.alertsEnabled, onCheckedChange = vm::setAlertsEnabled)
                Spacer(Modifier.width(8.dp))
                Text("Thông báo & rung khi sắp rẽ", style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = startNav,
                enabled = ui.routes.isNotEmpty() && !ui.routing,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Bắt đầu dẫn đường") }
        }
    }
}

@Composable
private fun NavigationOverlay(nav: SessionState, simulated: Boolean, watch: WatchStatus, following: Boolean, vm: MainViewModel) {
    val s = nav.nav
    Box(Modifier.fillMaxSize()) {
        // Top banner: next turn
        Surface(
            color = NavGreen,
            shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(16.dp)) {
                val m = s?.nextManeuver
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ManeuverIcon(m?.type, Modifier.size(64.dp))
                    Spacer(Modifier.width(14.dp))
                    Column {
                        val big = when {
                            nav.status == SessionStatus.ARRIVED -> ViText.ARRIVED
                            s == null -> "Đang chờ GPS…"
                            m == null -> "Đi theo tuyến"
                            else -> ViText.distance(s.distanceToManeuverMeters)
                        }
                        Text(big, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        if (m != null && nav.status != SessionStatus.ARRIVED) {
                            Text(
                                ViText.verb(m) + (m.streetName?.let { " · $it" } ?: ""),
                                color = Color.White, fontSize = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                val status = when (nav.status) {
                    SessionStatus.REROUTING -> ViText.REROUTING
                    SessionStatus.OFF_ROUTE -> ViText.OFF_ROUTE
                    SessionStatus.GPS_LOST -> ViText.GPS_LOST
                    SessionStatus.WAITING_GPS -> "Đang chờ tín hiệu GPS"
                    else -> null
                }
                if (status != null) {
                    Spacer(Modifier.size(8.dp))
                    Text(
                        status, color = Color.Black, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.background(Color(0xFFFFD54F), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                if (simulated) {
                    Spacer(Modifier.size(6.dp))
                    Text("MÔ PHỎNG – không phải GPS thật", color = Color(0xFFFFE082), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(12.dp),
            horizontalAlignment = Alignment.End,
        ) {
            if (!following) {
                OutlinedButton(onClick = vm::recenter, colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(containerColor = Color.White)) {
                    Text("◎ Về vị trí")
                }
                Spacer(Modifier.size(8.dp))
            }
            Card(Modifier.fillMaxWidth(), elevation = CardDefaults.cardElevation(8.dp)) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if (s != null) {
                            val eta = LocalTime.now().plusSeconds(s.remainingSeconds.toLong()).format(DateTimeFormatter.ofPattern("HH:mm"))
                            Text(ViText.duration(s.remainingSeconds), fontWeight = FontWeight.Bold, fontSize = 20.sp, color = NavGreen)
                            Text("${ViText.distance(s.remainingMeters)} · đến lúc $eta", style = MaterialTheme.typography.bodyMedium)
                        } else {
                            Text("Đang chuẩn bị…")
                        }
                        Text("⌚ ${watch.link.labelVi}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    }
                    Button(
                        onClick = vm::stopNavigation,
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFFD93025)),
                    ) { Text("Kết thúc") }
                }
            }
        }
    }
}

@Composable
private fun WatchChip(watch: WatchStatus) {
    Surface(shape = RoundedCornerShape(8.dp), color = Color.White, shadowElevation = 1.dp) {
        Text(
            "⌚ Redmi Watch 6: ${watch.link.labelVi}",
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun InfoCard(text: String, action: String, onAction: () -> Unit) {
    Card {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f))
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}
