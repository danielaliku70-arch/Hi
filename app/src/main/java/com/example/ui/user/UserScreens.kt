package com.example.ui.user

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.*
import com.example.ui.HubViewModel
import com.example.ui.UserTab
import com.example.ui.components.*
import com.example.ui.theme.*
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun UserWorkspaceContent(
    vm: HubViewModel,
    tab: UserTab,
    onSignOut: () -> Unit
) {
    when (tab) {
        UserTab.DASHBOARD -> UserDashboardScreen(vm)
        UserTab.DEVICES -> UserDevicesScreen(vm)
        UserTab.NOTIFICATIONS -> UserNotificationsScreen(vm)
        UserTab.GMAIL -> UserGmailScreen(vm)
        UserTab.PERMISSIONS -> UserPermissionsScreen(vm)
        UserTab.ACTIVITY -> UserActivityScreen(vm)
        UserTab.SETTINGS -> UserSettingsScreen(vm, onSignOut)
    }
}

@Composable
private fun UserDashboardScreen(vm: HubViewModel) {
    val profile by vm.myProfile.collectAsStateWithLifecycle()
    val devicesState by vm.myDevices.collectAsStateWithLifecycle()
    val notifsState by vm.myNotifications.collectAsStateWithLifecycle()
    val consentsState by vm.myConsents.collectAsStateWithLifecycle()
    val isAdmin by vm.isAdmin.collectAsStateWithLifecycle()

    val devices = (devicesState as? UiState.Success)?.data.orEmpty()
    val notifs = (notifsState as? UiState.Success)?.data.orEmpty()
    val consents = (consentsState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            HubCard(
                containerColor = HubCardElevated,
                borderColor = HubPrimary.copy(alpha = 0.35f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val photoUrl = profile?.photoUrl ?: Firebase.auth.currentUser?.photoUrl?.toString()
                    val initials = (profile?.displayName?.ifBlank { null }
                        ?: Firebase.auth.currentUser?.displayName
                        ?: Firebase.auth.currentUser?.email
                        ?: "M")
                        .trim()
                        .firstOrNull()?.uppercase() ?: "M"
                    Surface(
                        modifier = Modifier.size(46.dp),
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = HubPrimaryContainer,
                        border = BorderStroke(1.dp, HubPrimary.copy(alpha = 0.5f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (!photoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = photoUrl,
                                    contentDescription = "Profile photo",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Text(
                                    text = initials,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = HubPrimaryLight,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Welcome back, ${profile?.displayName?.ifBlank { "Member" } ?: "Member"}",
                            style = MaterialTheme.typography.titleLarge,
                            color = HubTextWhite
                        )
                        Text(
                            text = Firebase.auth.currentUser?.email ?: "Verified Google Account",
                            style = MaterialTheme.typography.bodySmall,
                            color = HubTextSlate
                        )
                    }
                    StatusBadge(
                        text = if (isAdmin) "Super Admin" else "User",
                        color = if (isAdmin) HubSuccess else HubPrimaryLight
                    )
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricTile(
                    title = "My Devices",
                    value = devices.size.toString(),
                    subtitle = "${devices.count { it.status == "active" }} active",
                    icon = Icons.Outlined.Devices,
                    accent = HubPrimary,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    title = "Logged Alerts",
                    value = notifs.size.toString(),
                    subtitle = "${notifs.count { it.sharedWithAdmin }} shared",
                    icon = Icons.Outlined.Notifications,
                    accent = HubSuccess,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricTile(
                    title = "Active Consents",
                    value = consents.count { it.consentStatus == "approved" }.toString(),
                    subtitle = "Owner-controlled",
                    icon = Icons.Outlined.VerifiedUser,
                    accent = HubCyan,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    title = "Security Mode",
                    value = if (profile?.mfaRequired == true) "MFA On" else "Standard",
                    subtitle = "Google OAuth",
                    icon = Icons.Outlined.Security,
                    accent = HubWarning,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            val myLogs by vm.mySecurityLogs.collectAsStateWithLifecycle()
            var insightWindow by remember { mutableStateOf("7d") }
            val insights = remember(devices, notifs, myLogs, insightWindow) {
                AnalyticsEngine.computeUserInsights(devices, notifs, myLogs, insightWindow)
            }
            val healthSlices = remember(insights.totalDevices, insights.activeDevices, insights.duplicateDevices) {
                val inactive = (insights.totalDevices - insights.activeDevices).coerceAtLeast(0)
                val healthy = (insights.activeDevices - insights.duplicateDevices).coerceAtLeast(0)
                AnalyticsEngine.buildBreakdown(
                    listOf(
                        "Healthy Active" to healthy,
                        "Duplicate Model" to insights.duplicateDevices,
                        "Offline / Disc." to inactive
                    )
                ).let { list ->
                    val colors = listOf(HubSuccess, HubWarning, HubDanger)
                    list.mapIndexed { idx, item -> ChartSlice(item.label, item.count, item.percent, colors[idx]) }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StreamStatusNotice(
                    states = listOf(
                        "Devices" to devicesState,
                        "Alerts" to notifsState,
                        "Consents" to consentsState
                    )
                )
                DonutChartCard(
                    title = "Device Sync Health",
                    subtitle = "${insights.activeDevices} of ${insights.totalDevices} active",
                    centerValue = if (insights.totalDevices == 0) "—" else "${insights.syncHealthPercent}%",
                    centerLabel = "Health",
                    slices = healthSlices,
                    emptyMessage = "Register a device to track your sync health."
                )
                HubCard {
                    SectionHeader(
                        title = "My Alert Trend",
                        subtitle = "${insights.totalAlerts} logged · ${insights.sharingPercent}% shared",
                        trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("24h", "7d", "30d").forEach { w ->
                                    FilterChip(
                                        selected = insightWindow == w,
                                        onClick = { insightWindow = w },
                                        label = { Text(w) },
                                        modifier = Modifier.testTag("user_trend_window_$w")
                                    )
                                }
                            }
                        }
                    )
                    TrendLineChart(
                        points = insights.alertTrend,
                        lineColor = HubPrimaryLight,
                        emptyMessage = "No alerts logged in the last $insightWindow."
                    )
                }
                HubCard {
                    SectionHeader("Top Alert Sources", "Last $insightWindow")
                    HorizontalDistributionList(
                        items = insights.topSources,
                        barColor = HubCyan,
                        emptyMessage = "Share or log alerts to see your source breakdown."
                    )
                }
            }
        }

        item {
            ComplianceCallout(
                title = "Compliant Notification Sync",
                message = "To comply with Google Play Creator Program rules, this build does not use background NotificationListenerService or SMS reading permissions. Use the Android Share Sheet or manual log to securely ingest notifications you choose to track.",
                accent = HubPrimaryLight
            )
        }

        item {
            SectionHeader("Quick Actions")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { vm.selectUserTab(UserTab.DEVICES) },
                        modifier = Modifier.weight(1f).testTag("quick_devices_btn")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pair Device")
                    }
                    OutlinedButton(
                        onClick = { vm.selectUserTab(UserTab.NOTIFICATIONS) },
                        modifier = Modifier.weight(1f).testTag("quick_alerts_btn")
                    ) {
                        Icon(Icons.Outlined.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Log Alert")
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { vm.selectUserTab(UserTab.PERMISSIONS) },
                        modifier = Modifier.weight(1f).testTag("quick_consent_btn")
                    ) {
                        Icon(Icons.Outlined.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Consent")
                    }
                    OutlinedButton(
                        onClick = { vm.selectUserTab(UserTab.ACTIVITY) },
                        modifier = Modifier.weight(1f).testTag("quick_activity_btn")
                    ) {
                        Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Activity")
                    }
                }
            }
        }
    }
}

@Composable
private fun UserDevicesScreen(vm: HubViewModel) {
    val devicesState by vm.myDevices.collectAsStateWithLifecycle()
    val pairingsState by vm.myPairings.collectAsStateWithLifecycle()

    var deviceName by remember { mutableStateOf("${Build.MANUFACTURER} ${Build.MODEL}".trim()) }
    var syncMode by remember { mutableStateOf("share_sheet") }
    var shareWithAdmin by remember { mutableStateOf(false) }
    var pairingLabel by remember { mutableStateOf("") }
    var claimCode by remember { mutableStateOf("") }
    var showRegisterDialog by remember { mutableStateOf(false) }

    val devices = (devicesState as? UiState.Success)?.data.orEmpty()
    val pairings = (pairingsState as? UiState.Success)?.data.orEmpty()

    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_empty_devices) else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            val ctx = LocalContext.current
            SectionHeader(
                title = "My Devices & Pairing",
                subtitle = "Register devices and generate expiring pairing codes",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (devices.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    ExportHelper.shareText(
                                        ctx,
                                        "My Devices CSV",
                                        ExportHelper.devicesToCsv(devices),
                                        "text/csv"
                                    )
                                },
                                modifier = Modifier.testTag("export_my_devices_btn")
                            ) {
                                Icon(Icons.Outlined.FileDownload, contentDescription = "Export devices CSV", tint = HubPrimaryLight)
                            }
                        }
                        Button(
                            onClick = { showRegisterDialog = true },
                            modifier = Modifier.testTag("register_device_button")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Register")
                        }
                    }
                }
            )
        }
        if (devices.isNotEmpty()) {
            item {
                val settings by vm.platformSettings.collectAsStateWithLifecycle()
                val limit = settings?.deviceLimitPerUser ?: 5L
                val connectedCount = devices.count { it.status != "disconnected" }
                val activeCount = devices.count { it.status == "active" }
                val dupCount = devices.count { it.duplicateFlag && it.status != "disconnected" }
                val health = AnalyticsEngine.computeHealthPercent(activeCount, dupCount, devices.size)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricTile("Health", "$health%", "$activeCount/${devices.size} active", Icons.Outlined.HealthAndSafety, modifier = Modifier.weight(1f), accent = if (health >= 80) HubSuccess else HubWarning)
                        MetricTile("Quota", "$connectedCount/$limit", if (dupCount == 0) "No duplicates" else "$dupCount duplicate(s)", Icons.Outlined.DevicesOther, modifier = Modifier.weight(1f), accent = if (connectedCount >= limit) HubWarning else HubCyan)
                    }
                }
            }
        }
        item {
            StreamStatusNotice(states = listOf("Devices" to devicesState, "Pairing" to pairingsState))
        }

        // Pairing generator card
        item {
            HubCard {
                SectionHeader("Generate Temporary Pairing Code", "Codes expire automatically after 10 minutes")
                OutlinedTextField(
                    value = pairingLabel,
                    onValueChange = { pairingLabel = it },
                    label = { Text("Device label (e.g., Office Tablet)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pairing_label_input")
                )
                Button(
                    onClick = {
                        if (pairingLabel.isNotBlank()) {
                            vm.generatePairingCode(pairingLabel)
                            pairingLabel = ""
                        }
                    },
                    enabled = pairingLabel.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().testTag("generate_pairing_code_btn")
                ) {
                    Icon(Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Generate Pairing Code")
                }

                HorizontalDivider(color = HubBorder, modifier = Modifier.padding(vertical = 4.dp))
                Text("Verify / Claim Existing Code", style = MaterialTheme.typography.labelLarge, color = HubTextSlate)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = claimCode,
                        onValueChange = { claimCode = it.uppercase().take(8) },
                        label = { Text("6-char code") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("claim_pairing_code_input")
                    )
                    Button(
                        onClick = {
                            vm.claimPairingCode(claimCode)
                            claimCode = ""
                        },
                        enabled = claimCode.trim().length >= 4,
                        modifier = Modifier.testTag("claim_pairing_code_btn")
                    ) {
                        Text("Verify")
                    }
                }

                pairings.take(2).forEach { pairing ->
                    val expired = System.currentTimeMillis() > pairing.expiresAtEpochMs
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = HubSidebar,
                        border = BorderStroke(1.dp, HubBorder)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PairingCodeMatrix(code = pairing.code, modifier = Modifier.size(84.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(pairing.deviceLabel, style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                                Text(
                                    text = pairing.code,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = HubPrimaryLight,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                                Text(
                                    text = if (expired) "Expired" else "Expires at ${formatEpoch(pairing.expiresAtEpochMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (expired) HubDanger else HubTextSlate
                                )
                                StatusBadge(
                                    text = if (expired) "expired" else pairing.status,
                                    color = statusColor(if (expired) "expired" else pairing.status)
                                )
                            }
                            val ctx = LocalContext.current
                            IconButton(
                                onClick = {
                                    ExportHelper.copyToClipboard(ctx, "Pairing Code", pairing.code)
                                    vm.showMessage("Copied code ${pairing.code}")
                                }
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy pairing code", tint = HubPrimaryLight)
                            }
                        }
                    }
                }
            }
        }

        if (devicesState is UiState.Loading) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        } else if (devices.isEmpty()) {
            item {
                HubCard {
                    AsyncImage(
                        model = R.drawable.img_empty_devices,
                        contentDescription = "No devices connected illustration",
                        placeholder = previewPainter,
                        error = previewPainter,
                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                        contentScale = ContentScale.Crop
                    )
                    Text("No devices registered yet", style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                    Text(
                        "Register this Android device to track sync status and control explicit notification-sharing consent.",
                        style = MaterialTheme.typography.bodySmall,
                        color = HubTextSlate
                    )
                }
            }
        } else {
            items(devices, key = { it.id }) { device ->
                HubCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(device.deviceName, style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                            Text(
                                "${device.model} • ${device.androidVersion}",
                                style = MaterialTheme.typography.bodySmall,
                                color = HubTextSlate
                            )
                            Text(
                                "Mode: ${device.syncMode} • Last sync: ${formatTimestamp(device.lastSyncAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = HubTextMuted
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            StatusBadge(device.status, color = statusColor(device.status))
                            if (device.duplicateFlag) {
                                StatusBadge("Duplicate Model", color = HubWarning)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Allow admin review of shared alerts",
                            style = MaterialTheme.typography.bodySmall,
                            color = HubTextSlate
                        )
                        Switch(
                            checked = device.sharingApproved,
                            onCheckedChange = { vm.toggleDeviceSharing(device, it) },
                            modifier = Modifier.testTag("device_share_switch_${device.id}")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { vm.syncDeviceNow(device) },
                            modifier = Modifier.testTag("sync_device_btn_${device.id}")
                        ) {
                            Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sync Now")
                        }
                        if (device.status != "disconnected") {
                            OutlinedButton(onClick = { vm.disconnectDevice(device) }) {
                                Text("Disconnect")
                            }
                        }
                        TextButton(onClick = { vm.deleteDevice(device.id) }) {
                            Text("Remove", color = HubDanger)
                        }
                    }
                }
            }
        }
    }

    if (showRegisterDialog) {
        AlertDialog(
            onDismissRequest = { showRegisterDialog = false },
            containerColor = HubCard,
            title = { Text("Register This Device", color = HubTextWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = deviceName,
                        onValueChange = { deviceName = it },
                        label = { Text("Device Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Sync Architecture", style = MaterialTheme.typography.labelLarge, color = HubTextSlate)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("share_sheet", "webhook", "local_only").forEach { mode ->
                            FilterChip(
                                selected = syncMode == mode,
                                onClick = { syncMode = mode },
                                label = { Text(mode.replace("_", " ")) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = shareWithAdmin, onCheckedChange = { shareWithAdmin = it })
                        Text(
                            "I explicitly consent to share logged notifications with authorized admins.",
                            style = MaterialTheme.typography.bodySmall,
                            color = HubTextSlate
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.registerDevice(deviceName, syncMode, shareWithAdmin)
                    showRegisterDialog = false
                }) { Text("Register Device") }
            },
            dismissButton = {
                TextButton(onClick = { showRegisterDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun UserNotificationsScreen(vm: HubViewModel) {
    val context = LocalContext.current
    val notifsState by vm.myNotifications.collectAsStateWithLifecycle()
    val pendingShared by vm.pendingSharedText.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedApp by remember { mutableStateOf("All") }
    var selectedDevice by remember { mutableStateOf("All") }
    var dateRange by remember { mutableStateOf("All") }
    var sourceApp by remember { mutableStateOf("WhatsApp") }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var shareWithAdmin by remember { mutableStateOf(false) }
    var sendLocalAlert by remember { mutableStateOf(true) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            vm.showMessage("Local notification permission denied; alerts will still be saved in Notification Hub.", isError = false)
        }
    }

    LaunchedEffect(pendingShared) {
        if (!pendingShared.isNullOrBlank()) {
            sourceApp = "Android Share"
            title = "Shared Notification"
            content = pendingShared!!
            vm.clearIncomingShare()
        }
    }

    val allNotifs = (notifsState as? UiState.Success)?.data.orEmpty()
    val deviceOptions = remember(allNotifs) {
        listOf("All") + allNotifs.map { it.deviceName }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val filtered = remember(allNotifs, searchQuery, selectedApp, selectedDevice, dateRange) {
        allNotifs.filter { n ->
            (selectedApp == "All" || n.sourceApp.equals(selectedApp, ignoreCase = true)) &&
                (selectedDevice == "All" || n.deviceName == selectedDevice) &&
                ExportHelper.matchesDateRange(n.createdAt?.seconds, dateRange) &&
                (searchQuery.isBlank() ||
                    n.title.contains(searchQuery, ignoreCase = true) ||
                    n.content.contains(searchQuery, ignoreCase = true) ||
                    n.sourceApp.contains(searchQuery, ignoreCase = true))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "My Notifications",
                subtitle = "Log alerts manually, via Android Share Sheet, or send local test alerts",
                trailing = {
                    if (allNotifs.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                ExportHelper.shareText(
                                    context,
                                    "Notification Hub Export",
                                    ExportHelper.notificationsToCsv(filtered),
                                    "text/csv"
                                )
                            },
                            modifier = Modifier.testTag("export_my_alerts_btn")
                        ) {
                            Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("CSV")
                        }
                    }
                }
            )
        }

        item {
            StreamStatusNotice(states = listOf("Alerts" to notifsState))
        }

        item {
            val permGranted = LocalAlertHelper.hasNotificationPermission(context)
            Surface(
                color = if (permGranted) HubSuccessContainer else HubWarning.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, if (permGranted) HubSuccess.copy(alpha = 0.4f) else HubWarning.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        Icon(
                            if (permGranted) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                            contentDescription = null,
                            tint = if (permGranted) HubSuccess else HubWarning,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            if (permGranted) "Local Android alerts ready (POST_NOTIFICATIONS granted)" else "Local Android alerts disabled — tap to grant permission",
                            style = MaterialTheme.typography.bodySmall,
                            color = HubTextWhite
                        )
                    }
                    if (!permGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        TextButton(onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                            Text("Enable", color = HubWarning)
                        }
                    }
                }
            }
        }

        item {
            HubCard {
                SectionHeader("Ingest / Log Notification")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("WhatsApp", "Facebook", "Messenger", "Instagram", "SMS", "Android Share")) { app ->
                        FilterChip(
                            selected = sourceApp == app,
                            onClick = { sourceApp = app },
                            label = { Text(app) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Notification Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("notification_title_input")
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Content / Message") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("notification_content_input")
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Share with admin", style = MaterialTheme.typography.bodySmall, color = HubTextSlate)
                    Switch(checked = shareWithAdmin, onCheckedChange = { shareWithAdmin = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Trigger local Android alert", style = MaterialTheme.typography.bodySmall, color = HubTextSlate)
                    Switch(checked = sendLocalAlert, onCheckedChange = {
                        sendLocalAlert = it
                        if (it && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !LocalAlertHelper.hasNotificationPermission(context)
                        ) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    })
                }
                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            vm.logNotification(context, sourceApp, title, content, shareWithAdmin, sendLocalAlert)
                            title = ""
                            content = ""
                        }
                    },
                    enabled = title.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().testTag("log_notification_btn")
                ) {
                    Icon(Icons.Outlined.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save Notification")
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search notification history...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("All", "WhatsApp", "Facebook", "Messenger", "Instagram", "SMS", "Android Share")) { app ->
                    FilterChip(selected = selectedApp == app, onClick = { selectedApp = app }, label = { Text(app) })
                }
            }
            if (deviceOptions.size > 1) {
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(deviceOptions) { dev ->
                        FilterChip(
                            selected = selectedDevice == dev,
                            onClick = { selectedDevice = dev },
                            label = { Text(if (dev == "All") "All Devices" else dev) }
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ExportHelper.DATE_RANGE_OPTIONS) { range ->
                    FilterChip(
                        selected = dateRange == range,
                        onClick = { dateRange = range },
                        label = { Text(if (range == "All") "Any Time" else "Last $range") }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                HubEmptyState(
                    icon = Icons.Outlined.NotificationsNone,
                    title = "No matching notifications",
                    message = "Log an alert above or share text from another app to Notification Hub using Android's Share Sheet."
                )
            }
        } else {
            items(filtered, key = { it.id }) { notif ->
                HubCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(notif.sourceApp, color = HubPrimaryLight)
                        Text(formatTimestamp(notif.createdAt), style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                    }
                    Text(notif.title, style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                    if (notif.content.isNotBlank()) {
                        Text(notif.content, style = MaterialTheme.typography.bodyMedium, color = HubTextSlate)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Device: ${notif.deviceName}", style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                        StatusBadge(
                            text = if (notif.sharedWithAdmin) "Shared" else "Private",
                            color = if (notif.sharedWithAdmin) HubWarning else HubSuccess
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.toggleNotificationShare(notif, !notif.sharedWithAdmin) }) {
                            Text(if (notif.sharedWithAdmin) "Revoke Share" else "Share with Admin")
                        }
                        TextButton(onClick = { vm.deleteNotification(notif.id) }) {
                            Text("Delete", color = HubDanger)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UserGmailScreen(vm: HubViewModel) {
    val oauthConnections by vm.myOAuth.collectAsStateWithLifecycle()
    val integrations by vm.myIntegrations.collectAsStateWithLifecycle()
    val email = Firebase.auth.currentUser?.email ?: "Not signed in"

    var hookName by remember { mutableStateOf("") }
    var hookUrl by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader("Gmail & OAuth Connections", "Manage minimal Google account permissions and webhooks")
        }
        item {
            ComplianceCallout(
                title = "Scope Boundary",
                message = "Connecting a Google account uses minimal identity scopes only (openid, email, profile). It does NOT grant access to WhatsApp, Facebook, or SMS notifications. Full Gmail inbox API access requires configuring a server-side Google OAuth consent flow with the gmail.readonly scope.",
                accent = HubPrimaryLight
            )
        }
        item {
            HubCard {
                Text("Connected Google Identity", style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                Text(email, style = MaterialTheme.typography.bodyMedium, color = HubPrimaryLight)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { vm.connectGoogleAccount() }) {
                        Text("Sync Connection Record")
                    }
                }
                oauthConnections.forEach { conn ->
                    Surface(shape = RoundedCornerShape(10.dp), color = HubSidebar, border = BorderStroke(1.dp, HubBorder)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(conn.accountEmail, style = MaterialTheme.typography.labelLarge, color = HubTextWhite)
                                Text(conn.grantedScopes, style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                StatusBadge(conn.status, color = statusColor(conn.status))
                                if (conn.status == "connected") {
                                    TextButton(onClick = { vm.revokeOAuth(conn.id) }) {
                                        Text("Revoke", color = HubDanger)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            HubCard {
                SectionHeader("Add HTTPS Webhook Integration")
                OutlinedTextField(value = hookName, onValueChange = { hookName = it }, label = { Text("Webhook Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = hookUrl, onValueChange = { hookUrl = it }, label = { Text("HTTPS Endpoint URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        if (hookName.isNotBlank() && hookUrl.isNotBlank()) {
                            vm.saveIntegration(hookName, "webhook", hookUrl)
                            hookName = ""
                            hookUrl = ""
                        }
                    },
                    enabled = hookName.isNotBlank() && hookUrl.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save Integration") }
                integrations.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.labelLarge, color = HubTextWhite)
                            Text(item.endpointUrl, style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { vm.pingWebhook(item.endpointUrl) }) {
                                Icon(Icons.Outlined.NetworkCheck, contentDescription = "Ping webhook", tint = HubPrimaryLight)
                            }
                            IconButton(onClick = { vm.deleteIntegration(item.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete integration", tint = HubDanger)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UserPermissionsScreen(vm: HubViewModel) {
    val consentsState by vm.myConsents.collectAsStateWithLifecycle()
    val notifsState by vm.myNotifications.collectAsStateWithLifecycle()
    val consents = (consentsState as? UiState.Success)?.data.orEmpty()
    val sharedCount = (notifsState as? UiState.Success)?.data.orEmpty().count { it.sharedWithAdmin }
    var showRevokeAllDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Consent & Permissions",
                subtitle = "Revoking consent immediately blocks admin visibility of notification content"
            )
        }
        item {
            StreamStatusNotice(states = listOf("Consents" to consentsState, "Shared Alerts" to notifsState))
        }
        item {
            HubCard(containerColor = if (sharedCount > 0) HubDangerContainer.copy(alpha = 0.55f) else HubCard) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Shared Alerts Privacy Control", style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                        Text(
                            if (sharedCount == 0) "All notifications are currently private." else "$sharedCount notification(s) currently shared with admins.",
                            style = MaterialTheme.typography.bodySmall,
                            color = HubTextSlate
                        )
                    }
                    StatusBadge(if (sharedCount == 0) "Private" else "$sharedCount Shared", color = if (sharedCount == 0) HubSuccess else HubWarning)
                }
                if (sharedCount > 0) {
                    OutlinedButton(
                        onClick = { showRevokeAllDialog = true },
                        modifier = Modifier.fillMaxWidth().testTag("revoke_all_shared_alerts_btn")
                    ) {
                        Icon(Icons.Outlined.Block, contentDescription = null, tint = HubDanger, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Revoke All Shared Alerts", color = HubDanger)
                    }
                }
            }
        }
        if (consents.isEmpty()) {
            item {
                HubEmptyState(
                    icon = Icons.Outlined.VerifiedUser,
                    title = "No consent records yet",
                    message = "Register a device to view and control explicit notification-sharing permissions."
                )
            }
        } else {
            items(consents, key = { it.id }) { consent ->
                HubCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(consent.deviceName, style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                        StatusBadge(consent.consentStatus, color = statusColor(consent.consentStatus))
                    }
                    Text(consent.scope, style = MaterialTheme.typography.bodySmall, color = HubTextSlate)
                    Text("Updated: ${formatTimestamp(consent.updatedAt)}", style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                    if (consent.consentStatus != "revoked") {
                        OutlinedButton(onClick = { vm.revokeConsent(consent) }) {
                            Text("Revoke Access", color = HubDanger)
                        }
                    }
                }
            }
        }
    }

    if (showRevokeAllDialog) {
        AlertDialog(
            onDismissRequest = { showRevokeAllDialog = false },
            containerColor = HubCard,
            title = { Text("Revoke All Shared Alerts?", color = HubTextWhite) },
            text = {
                Text(
                    "This immediately marks all $sharedCount shared notification(s) as private so admins can no longer view them.",
                    color = HubTextSlate
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.revokeAllSharedAlerts()
                        showRevokeAllDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HubDanger)
                ) { Text("Revoke All") }
            },
            dismissButton = {
                TextButton(onClick = { showRevokeAllDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun UserActivityScreen(vm: HubViewModel) {
    val logs by vm.mySecurityLogs.collectAsStateWithLifecycle()
    val sessions by vm.mySessions.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var severityFilter by remember { mutableStateOf("All") }
    var dateRange by remember { mutableStateOf("All") }

    val windowedLogs = remember(logs, dateRange) {
        logs.filter { ExportHelper.matchesDateRange(it.createdAt?.seconds, dateRange) }
    }
    val severityBreakdown = remember(windowedLogs) {
        AnalyticsEngine.buildBreakdown(
            listOf(
                "Info" to windowedLogs.count { it.severity.equals("info", true) },
                "Warning" to windowedLogs.count { it.severity.equals("warning", true) },
                "Critical" to windowedLogs.count { it.severity.equals("critical", true) }
            )
        )
    }
    val filteredLogs = remember(windowedLogs, query, severityFilter) {
        windowedLogs.filter { l ->
            (severityFilter == "All" || l.severity.equals(severityFilter, ignoreCase = true)) &&
                (query.isBlank() ||
                    l.eventType.contains(query, true) ||
                    l.detail.contains(query, true))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionHeader("Active Sessions", "${sessions.count { it.status == "active" }} active of ${sessions.size} total") }
        items(sessions, key = { it.id }) { s ->
            HubCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.deviceLabel, style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                        Text("${s.platform} • ${formatTimestamp(s.updatedAt)}", style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                    }
                    StatusBadge(s.status, color = statusColor(s.status))
                }
                if (s.status == "active") {
                    OutlinedButton(onClick = { vm.revokeSession(s.id) }) { Text("Revoke Session") }
                }
            }
        }
        item {
            Spacer(Modifier.height(6.dp))
            SectionHeader(
                title = "Account Security Activity",
                subtitle = "${filteredLogs.size} of ${logs.size} events",
                trailing = {
                    if (filteredLogs.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                ExportHelper.shareText(
                                    ctx,
                                    "My Activity CSV",
                                    ExportHelper.userActivityToCsv(filteredLogs),
                                    "text/csv"
                                )
                            },
                            modifier = Modifier.testTag("export_my_activity_btn")
                        ) {
                            Text("CSV")
                        }
                    }
                }
            )
            if (windowedLogs.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                HubCard {
                    SectionHeader("Event Severity Mix", if (dateRange == "All") "All Time" else "Last $dateRange")
                    HorizontalDistributionList(
                        items = severityBreakdown,
                        barColor = HubPrimaryLight,
                        emptyMessage = "No security events in this window."
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ExportHelper.DATE_RANGE_OPTIONS) { range ->
                    FilterChip(
                        selected = dateRange == range,
                        onClick = { dateRange = range },
                        label = { Text(if (range == "All") "Any Time" else "Last $range") }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search activity...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("user_activity_search")
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "info", "warning", "critical").forEach { sev ->
                    FilterChip(
                        selected = severityFilter == sev,
                        onClick = { severityFilter = sev },
                        label = { Text(sev.replaceFirstChar { it.uppercase() }) }
                    )
                }
            }
        }
        if (filteredLogs.isEmpty()) {
            item { HubEmptyState(Icons.Outlined.History, "No matching activity", "Sign-ins, device pairings, and consent updates appear here.") }
        } else {
            items(filteredLogs, key = { it.id }) { log ->
                HubCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(log.eventType.replace("_", " "), style = MaterialTheme.typography.labelLarge, color = HubTextWhite)
                        StatusBadge(log.severity, color = statusColor(log.severity))
                    }
                    Text(log.detail, style = MaterialTheme.typography.bodySmall, color = HubTextSlate)
                    Text(formatTimestamp(log.createdAt), style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                }
            }
        }
    }
}

@Composable
private fun UserSettingsScreen(vm: HubViewModel, onSignOut: () -> Unit) {
    val ctx = LocalContext.current
    val profile by vm.myProfile.collectAsStateWithLifecycle()
    val devices = (vm.myDevices.collectAsStateWithLifecycle().value as? UiState.Success)?.data.orEmpty()
    val notifications = (vm.myNotifications.collectAsStateWithLifecycle().value as? UiState.Success)?.data.orEmpty()
    val consents = (vm.myConsents.collectAsStateWithLifecycle().value as? UiState.Success)?.data.orEmpty()
    val sessions by vm.mySessions.collectAsStateWithLifecycle()
    val settings by vm.platformSettings.collectAsStateWithLifecycle()
    var displayName by remember(profile?.displayName) { mutableStateOf(profile?.displayName.orEmpty()) }
    var mfaRequired by remember(profile?.mfaRequired) { mutableStateOf(profile?.mfaRequired ?: false) }
    var showEraseDialog by remember { mutableStateOf(false) }
    var showGuideDialog by remember { mutableStateOf(false) }

    val connectedDevices = devices.count { it.status != "disconnected" }
    val deviceLimit = settings?.deviceLimitPerUser ?: 5L

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SectionHeader("Profile & Account Settings") }
        item {
            HubCard {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Require MFA Flag", style = MaterialTheme.typography.titleSmall, color = HubTextWhite)
                        Text("Mark account for stricter sign-in verification", style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                    }
                    Switch(checked = mfaRequired, onCheckedChange = { mfaRequired = it })
                }
                Button(
                    onClick = { vm.updateProfile(displayName, mfaRequired) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save Profile") }
            }
        }
        item {
            HubCard {
                SectionHeader("Platform Policy & Quotas", "Read-only limits set by administrators")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Connected Devices", style = MaterialTheme.typography.bodySmall, color = HubTextSlate)
                    Text("$connectedDevices / $deviceLimit", style = MaterialTheme.typography.labelLarge, color = if (connectedDevices >= deviceLimit) HubWarning else HubSuccess, fontFamily = JetBrainsMonoFontFamily)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Shared Alert Retention", style = MaterialTheme.typography.bodySmall, color = HubTextSlate)
                    Text("${settings?.retentionDays ?: 30} days", style = MaterialTheme.typography.labelLarge, color = HubTextWhite, fontFamily = JetBrainsMonoFontFamily)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Maintenance Mode", style = MaterialTheme.typography.bodySmall, color = HubTextSlate)
                    StatusBadge(
                        if (settings?.maintenanceMode == true) "Active" else "Normal",
                        color = if (settings?.maintenanceMode == true) HubWarning else HubSuccess
                    )
                }
            }
        }
        item {
            HubCard {
                Text("Account Role & Governance", style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                Text("Role: ${profile?.role ?: "user"}", style = MaterialTheme.typography.bodyMedium, color = HubPrimaryLight)
                val authUser = Firebase.auth.currentUser
                Text(
                    "Email: ${authUser?.email.orEmpty()} (${if (authUser?.isEmailVerified == true) "verified" else "unverified"})",
                    style = MaterialTheme.typography.bodySmall,
                    color = HubTextSlate
                )
                if (profile?.role != "super_admin") {
                    ComplianceCallout(
                        title = "Super Admin Bootstrap Policy",
                        message = "Initial elevated administration activates only after verified Google Sign-In for $SUPER_ADMIN_EMAIL. Ordinary accounts cannot self-promote.",
                        accent = HubPrimaryLight
                    )
                }
                OutlinedButton(
                    onClick = { showGuideDialog = true },
                    modifier = Modifier.fillMaxWidth().testTag("open_integration_guide_btn")
                ) {
                    Icon(Icons.Outlined.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Integration Architecture Guide")
                }
                OutlinedButton(
                    onClick = {
                        ExportHelper.shareText(
                            ctx,
                            "Notification Hub Personal Data Export",
                            ExportHelper.userAccountReportToText(
                                profile = profile,
                                devices = devices,
                                notifications = notifications,
                                consents = consents,
                                sessions = sessions,
                                settings = settings
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("export_personal_data_btn")
                ) {
                    Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Export My Account Summary")
                }
                OutlinedButton(
                    onClick = { vm.lockAndReverifySession() },
                    modifier = Modifier.fillMaxWidth().testTag("reverify_session_btn")
                ) {
                    Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Re-run Human & Code Verification")
                }
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth().testTag("sign_out_button")
                ) {
                    Icon(Icons.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out")
                }
                OutlinedButton(
                    onClick = { showEraseDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Erase My Personal Data", color = HubDanger)
                }
            }
        }
    }

    if (showEraseDialog) {
        AlertDialog(
            onDismissRequest = { showEraseDialog = false },
            containerColor = HubCard,
            title = { Text("Erase All Personal Data?", color = HubTextWhite) },
            text = {
                Text(
                    "This deletes your registered devices, logged notifications, pairing codes, consents, and webhook integrations.",
                    color = HubTextSlate
                )
            },
            confirmButton = {
                Button(
                    onClick = { vm.eraseMyData(); showEraseDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = HubDanger)
                ) { Text("Erase Data") }
            },
            dismissButton = {
                TextButton(onClick = { showEraseDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showGuideDialog) {
        IntegrationGuideDialog(
            onDismiss = { showGuideDialog = false },
            onCopied = { vm.showMessage(it) }
        )
    }
}
