package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.*
import com.example.ui.AdminTab
import com.example.ui.HubViewModel
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun AdminWorkspaceContent(vm: HubViewModel, tab: AdminTab) {
    when (tab) {
        AdminTab.OVERVIEW -> AdminOverviewScreen(vm)
        AdminTab.USERS -> AdminUsersScreen(vm)
        AdminTab.DEVICES -> AdminDevicesScreen(vm)
        AdminTab.NOTIFICATIONS -> AdminNotificationsScreen(vm)
        AdminTab.EMAIL_CENTER -> AdminEmailCenterScreen(vm)
        AdminTab.RESEND_API -> AdminResendApiScreen(vm)
        AdminTab.INTEGRATIONS -> AdminIntegrationsScreen(vm)
        AdminTab.PERMISSIONS -> AdminPermissionsScreen(vm)
        AdminTab.ANALYTICS -> AdminAnalyticsScreen(vm)
        AdminTab.SECURITY -> AdminSecurityScreen(vm)
        AdminTab.AUDIT_LOGS -> AdminAuditLogsScreen(vm)
        AdminTab.SETTINGS -> AdminSettingsScreen(vm)
    }
}

@Composable
private fun AdminOverviewScreen(vm: HubViewModel) {
    val profilesState by vm.allProfiles.collectAsStateWithLifecycle()
    val devicesState by vm.allDevices.collectAsStateWithLifecycle()
    val sharedState by vm.sharedNotifications.collectAsStateWithLifecycle()
    val emailsState by vm.emailLogs.collectAsStateWithLifecycle()
    val consentsState by vm.allConsents.collectAsStateWithLifecycle()
    val securityState by vm.allSecurityLogs.collectAsStateWithLifecycle()

    val profiles = (profilesState as? UiState.Success)?.data.orEmpty()
    val devices = (devicesState as? UiState.Success)?.data.orEmpty()
    val shared = (sharedState as? UiState.Success)?.data.orEmpty()
    val emails = (emailsState as? UiState.Success)?.data.orEmpty()
    val consents = (consentsState as? UiState.Success)?.data.orEmpty()
    val securityLogs = (securityState as? UiState.Success)?.data.orEmpty()
    val resendCfg by vm.resendSettings.collectAsStateWithLifecycle()
    var showMatrix by remember { mutableStateOf(false) }

    val activeDevices = devices.count { it.status == "active" }
    val dupDevices = devices.count { it.duplicateFlag && it.status != "disconnected" }
    val fleetHealth = AnalyticsEngine.computeHealthPercent(activeDevices, dupDevices, devices.size)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                "Command Overview",
                "Live platform telemetry & 100-feature control surface",
                trailing = {
                    OutlinedButton(onClick = { showMatrix = true }, modifier = Modifier.testTag("open_feature_matrix_btn")) {
                        Text("100 Features")
                    }
                }
            )
        }
        item {
            StreamStatusNotice(
                states = listOf(
                    "Users" to profilesState,
                    "Devices" to devicesState,
                    "Shared Alerts" to sharedState,
                    "Consents" to consentsState,
                    "Security" to securityState
                )
            )
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricTile("Total Users", profiles.size.toString(), "${profiles.count { it.status == "active" }} active", Icons.Outlined.People, modifier = Modifier.weight(1f), accent = HubPrimary)
                MetricTile("Devices", devices.size.toString(), "$activeDevices online · $fleetHealth% healthy", Icons.Outlined.Devices, modifier = Modifier.weight(1f), accent = HubSuccess)
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricTile("Shared Alerts", shared.size.toString(), "Owner-approved", Icons.Outlined.NotificationsActive, modifier = Modifier.weight(1f), accent = HubCyan)
                MetricTile("Emails Sent", emails.count { it.status == "sent" || it.status == "delivered" }.toString(), "${emails.count { it.status == "failed" }} failed", Icons.Outlined.Email, modifier = Modifier.weight(1f), accent = HubWarning)
            }
        }
        item {
            HubCard {
                SectionHeader("Platform Activity Distribution")
                SimpleBarChart(
                    bars = listOf(
                        ChartBarData("Users", profiles.size, HubPrimary),
                        ChartBarData("Devices", devices.size, HubSuccess),
                        ChartBarData("Shared", shared.size, HubCyan),
                        ChartBarData("Emails", emails.size, HubWarning),
                        ChartBarData("Security", securityLogs.size, HubPurple)
                    )
                )
            }
        }
        item {
            HubCard {
                SectionHeader("Service Health & Dependencies")
                HealthRow("Firestore Cloud DB", "Connected", HubSuccess)
                HealthRow("Google Sign-In Auth", "Verified", HubSuccess)
                HealthRow("Consent Enforcement Rules", "Active (Zero-Trust)", HubSuccess)
                HealthRow("Resend Email Proxy", resendCfg?.connectionStatus?.replaceFirstChar { it.uppercase() } ?: "Unconfigured", statusColor(resendCfg?.connectionStatus ?: "pending"))
                HealthRow("Gmail Inbox OAuth Scope", "Requires Server OAuth Setup", HubWarning)
                HealthRow("Native NotificationListener", "Excluded (Creator Policy)", HubWarning)
            }
        }
        item {
            HubCard {
                SectionHeader("Quick Admin Modules", "Jump directly into any governance section")
                val modules = listOf(
                    "Users (1-10)" to AdminTab.USERS,
                    "Devices (11-25)" to AdminTab.DEVICES,
                    "Alerts (26-40)" to AdminTab.NOTIFICATIONS,
                    "Emails (41-60)" to AdminTab.EMAIL_CENTER,
                    "Resend (41-45)" to AdminTab.RESEND_API,
                    "Integrations (61-70)" to AdminTab.INTEGRATIONS,
                    "Permissions (71-77)" to AdminTab.PERMISSIONS,
                    "Security (78-90)" to AdminTab.SECURITY,
                    "Analytics (91-97)" to AdminTab.ANALYTICS,
                    "Settings (98-100)" to AdminTab.SETTINGS
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    modules.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { (label, tab) ->
                                OutlinedButton(
                                    onClick = { vm.selectAdminTab(tab) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            val pendingConsents = consents.count { it.consentStatus == "pending" }
            val failedEmails = emails.count { it.status == "failed" }
            val pairings = (vm.allPairings.collectAsStateWithLifecycle().value as? UiState.Success)?.data.orEmpty()
            val pendingPairings = pairings.count { it.status == "pending" }
            if (pendingConsents > 0 || failedEmails > 0 || pendingPairings > 0) {
                HubCard(
                    containerColor = HubWarning.copy(alpha = 0.08f),
                    borderColor = HubWarning.copy(alpha = 0.45f)
                ) {
                    SectionHeader("Action Queue", "Items waiting for administrator review")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (pendingPairings > 0) {
                            OutlinedButton(onClick = { vm.selectAdminTab(AdminTab.DEVICES) }, modifier = Modifier.weight(1f)) {
                                Text("$pendingPairings Pairing(s)", maxLines = 1)
                            }
                        }
                        if (pendingConsents > 0) {
                            OutlinedButton(onClick = { vm.selectAdminTab(AdminTab.PERMISSIONS) }, modifier = Modifier.weight(1f)) {
                                Text("$pendingConsents Consent(s)", maxLines = 1)
                            }
                        }
                        if (failedEmails > 0) {
                            OutlinedButton(onClick = { vm.selectAdminTab(AdminTab.EMAIL_CENTER) }, modifier = Modifier.weight(1f)) {
                                Text("$failedEmails Failed", color = HubDanger, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMatrix) {
        FeatureCatalogDialog(
            onDismiss = { showMatrix = false },
            onJumpToTab = { vm.selectAdminTab(it) }
        )
    }
}

@Composable
private fun HealthRow(label: String, status: String, color: androidx.compose.ui.graphics.Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = HubTextSlate)
        StatusBadge(status, color = color)
    }
}

@Composable
private fun AdminUsersScreen(vm: HubViewModel) {
    val profilesState by vm.allProfiles.collectAsStateWithLifecycle()
    val profiles = (profilesState as? UiState.Success)?.data.orEmpty()
    val allDevices = (vm.allDevices.collectAsStateWithLifecycle().value as? UiState.Success)?.data.orEmpty()
    val allSecurityLogs = (vm.allSecurityLogs.collectAsStateWithLifecycle().value as? UiState.Success)?.data.orEmpty()
    val isSuperAdmin by vm.isSuperAdmin.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var filterStatus by remember { mutableStateOf("All") }
    var filterRole by remember { mutableStateOf("All") }
    var dateRange by remember { mutableStateOf("All") }
    var editingProfile by remember { mutableStateOf<UserProfile?>(null) }
    var editName by remember { mutableStateOf("") }
    var activityProfile by remember { mutableStateOf<UserProfile?>(null) }
    var deletingProfile by remember { mutableStateOf<UserProfile?>(null) }

    val deviceCountsByUser = remember(allDevices) {
        allDevices.groupingBy { it.userId }.eachCount()
    }
    val filtered = remember(profiles, query, filterStatus, filterRole, dateRange) {
        profiles.filter { p ->
            (filterStatus == "All" || p.status.equals(filterStatus, true)) &&
                (filterRole == "All" || p.role.equals(filterRole, true)) &&
                ExportHelper.matchesDateRange(p.createdAt?.seconds, dateRange) &&
                (query.isBlank() || p.email.contains(query, true) || p.displayName.contains(query, true))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                "User Management (Features 1–10)",
                "${filtered.size} of ${profiles.size} accounts",
                trailing = {
                    if (filtered.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                ExportHelper.shareText(
                                    ctx,
                                    "Notification Hub Users CSV",
                                    ExportHelper.usersToCsv(filtered),
                                    "text/csv"
                                )
                            },
                            modifier = Modifier.testTag("export_users_csv_btn")
                        ) { Text("CSV") }
                    }
                }
            )
        }
        item {
            StreamStatusNotice(states = listOf("Users" to profilesState))
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search users by email or name...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_user_search")
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "active", "suspended").forEach { s ->
                    FilterChip(selected = filterStatus == s, onClick = { filterStatus = s }, label = { Text(s.replaceFirstChar { it.uppercase() }) })
                }
            }
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("All", "user", "admin", "super_admin")) { role ->
                    FilterChip(
                        selected = filterRole == role,
                        onClick = { filterRole = role },
                        label = { Text(if (role == "All") "All Roles" else role.replace("_", " ")) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ExportHelper.DATE_RANGE_OPTIONS) { range ->
                    FilterChip(
                        selected = dateRange == range,
                        onClick = { dateRange = range },
                        label = { Text(if (range == "All") "Joined Any Time" else "Joined $range") }
                    )
                }
            }
        }
        items(filtered, key = { it.id }) { profile ->
            val userDeviceCount = deviceCountsByUser[profile.userId] ?: 0
            HubCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(profile.displayName, style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                        Text(profile.email, style = MaterialTheme.typography.bodySmall, color = HubTextSlate)
                        Text("Joined: ${formatTimestamp(profile.createdAt)} • $userDeviceCount device(s)", style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatusBadge(profile.role, color = statusColor(profile.role))
                        StatusBadge(profile.status, color = statusColor(profile.status))
                    }
                }
                if (profile.role == "super_admin") {
                    ComplianceCallout("Protected Super Administrator", "Role and account lifecycle are locked against ordinary modification.", HubSuccess)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val nextStatus = if (profile.status == "active") "suspended" else "active"
                            OutlinedButton(onClick = { vm.setUserStatus(profile, nextStatus) }) {
                                Text(if (nextStatus == "suspended") "Suspend" else "Reactivate")
                            }
                            if (isSuperAdmin) {
                                val nextRole = if (profile.role == "admin") "user" else "admin"
                                Button(onClick = { vm.assignRole(profile, nextRole) }) {
                                    Text(if (nextRole == "admin") "Grant Admin" else "Revoke Admin")
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = {
                                    editingProfile = profile
                                    editName = profile.displayName
                                },
                                modifier = Modifier.testTag("edit_user_btn_${profile.id}")
                            ) {
                                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Edit")
                            }
                            TextButton(
                                onClick = { activityProfile = profile },
                                modifier = Modifier.testTag("activity_user_btn_${profile.id}")
                            ) {
                                Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Activity")
                            }
                            if (isSuperAdmin) {
                                TextButton(
                                    onClick = { deletingProfile = profile },
                                    modifier = Modifier.testTag("delete_user_btn_${profile.id}")
                                ) {
                                    Icon(Icons.Outlined.Delete, contentDescription = null, tint = HubDanger, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Delete", color = HubDanger)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingProfile?.let { target ->
        AlertDialog(
            onDismissRequest = { editingProfile = null },
            containerColor = HubCard,
            title = { Text("Edit User Profile", color = HubTextWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(target.email, style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.updateUserProfileAdmin(target, editName)
                        editingProfile = null
                    },
                    enabled = editName.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingProfile = null }) { Text("Cancel") }
            }
        )
    }

    activityProfile?.let { target ->
        val userDevices = allDevices.filter { it.userId == target.userId }
        val userLogs = allSecurityLogs.filter { it.userId == target.userId }.take(15)
        AlertDialog(
            onDismissRequest = { activityProfile = null },
            containerColor = HubCard,
            title = { Text("${target.displayName} Activity", color = HubTextWhite) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Registered Devices (${userDevices.size})", style = MaterialTheme.typography.labelLarge, color = HubPrimaryLight)
                    if (userDevices.isEmpty()) {
                        Text("No devices registered.", style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                    } else {
                        userDevices.forEach { d ->
                            Text("• ${d.deviceName} (${d.model}) — ${d.status}", style = MaterialTheme.typography.bodySmall, color = HubTextSlate)
                        }
                    }
                    HorizontalDivider(color = HubBorder)
                    Text("Recent Security Events (${userLogs.size})", style = MaterialTheme.typography.labelLarge, color = HubPrimaryLight)
                    if (userLogs.isEmpty()) {
                        Text("No security events recorded.", style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(userLogs, key = { it.id }) { l ->
                                Text(
                                    "[${l.severity.uppercase()}] ${l.eventType}: ${l.detail} (${formatTimestamp(l.createdAt)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = HubTextSlate
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { activityProfile = null }) { Text("Close") }
            }
        )
    }

    deletingProfile?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingProfile = null },
            containerColor = HubCard,
            title = { Text("Delete User Profile?", color = HubTextWhite) },
            text = {
                Text(
                    "Remove the profile record for ${target.email}? This action is audited and protected Super Admin accounts cannot be deleted.",
                    color = HubTextSlate
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.deleteUserProfileAdmin(target)
                        deletingProfile = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HubDanger)
                ) { Text("Delete Profile") }
            },
            dismissButton = {
                TextButton(onClick = { deletingProfile = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AdminDevicesScreen(vm: HubViewModel) {
    val devicesState by vm.allDevices.collectAsStateWithLifecycle()
    val pairingsState by vm.allPairings.collectAsStateWithLifecycle()
    val devices = (devicesState as? UiState.Success)?.data.orEmpty()
    val pairings = (pairingsState as? UiState.Success)?.data.orEmpty()
    val ctx = LocalContext.current
    var filter by remember { mutableStateOf("All") }
    var query by remember { mutableStateOf("") }
    var duplicatesOnly by remember { mutableStateOf(false) }

    val duplicates = remember(devices) {
        devices.groupBy { "${it.userId}:${it.model}" }.filter { it.value.size > 1 }.keys
    }
    val activeCount = devices.count { it.status == "active" }
    val dupCount = devices.count { "${it.userId}:${it.model}" in duplicates && it.status != "disconnected" }
    val fleetHealth = AnalyticsEngine.computeHealthPercent(activeCount, dupCount, devices.size)

    val filteredDevices = remember(devices, filter, query, duplicatesOnly, duplicates) {
        devices.filter { d ->
            val isDup = "${d.userId}:${d.model}" in duplicates
            (filter == "All" || d.status == filter) &&
                (!duplicatesOnly || isDup) &&
                (query.isBlank() ||
                    d.deviceName.contains(query, true) ||
                    d.model.contains(query, true) ||
                    d.androidVersion.contains(query, true))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                "Device Management (Features 11–25)",
                "${filteredDevices.size} of ${devices.size} devices",
                trailing = {
                    if (filteredDevices.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                ExportHelper.shareText(
                                    ctx,
                                    "Notification Hub Fleet CSV",
                                    ExportHelper.devicesToCsv(filteredDevices),
                                    "text/csv"
                                )
                            },
                            modifier = Modifier.testTag("export_admin_devices_csv_btn")
                        ) { Text("CSV") }
                    }
                }
            )
        }
        item {
            StreamStatusNotice(states = listOf("Devices" to devicesState, "Pairing" to pairingsState))
        }
        if (devices.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricTile("Fleet Health", "$fleetHealth%", "$activeCount/${devices.size} active", Icons.Outlined.HealthAndSafety, modifier = Modifier.weight(1f), accent = if (fleetHealth >= 80) HubSuccess else HubWarning)
                    MetricTile("Duplicates", dupCount.toString(), if (dupCount == 0) "All unique" else "Active model overlap", Icons.Outlined.DevicesOther, modifier = Modifier.weight(1f), accent = if (dupCount == 0) HubCyan else HubWarning)
                }
            }
        }
        if (pairings.isNotEmpty()) {
            item { Text("Pairing Requests", style = MaterialTheme.typography.titleMedium, color = HubTextWhite) }
            items(pairings, key = { it.id }) { p ->
                HubCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.deviceLabel, style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                            Text("Code: ${p.code} • Expires: ${formatEpoch(p.expiresAtEpochMs)}", style = MaterialTheme.typography.bodySmall, color = HubPrimaryLight, fontFamily = JetBrainsMonoFontFamily)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    ExportHelper.copyToClipboard(ctx, "Pairing Code", p.code)
                                    vm.showMessage("Copied code ${p.code}")
                                }
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy pairing code", tint = HubPrimaryLight)
                            }
                            StatusBadge(p.status, color = statusColor(p.status))
                        }
                    }
                    if (p.status == "pending") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { vm.updatePairing(p, "approved") }) { Text("Approve") }
                            OutlinedButton(onClick = { vm.updatePairing(p, "rejected") }) { Text("Reject", color = HubDanger) }
                        }
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search devices by name, model, or OS...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_device_search")
            )
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("All", "active", "offline", "disconnected")) { s ->
                    FilterChip(selected = filter == s, onClick = { filter = s }, label = { Text(s.replaceFirstChar { it.uppercase() }) })
                }
                item {
                    FilterChip(
                        selected = duplicatesOnly,
                        onClick = { duplicatesOnly = !duplicatesOnly },
                        label = { Text("Duplicates Only") }
                    )
                }
            }
        }
        items(filteredDevices, key = { it.id }) { d ->
            val isDup = "${d.userId}:${d.model}" in duplicates
            HubCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(d.deviceName, style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                        Text("${d.model} • ${d.androidVersion}", style = MaterialTheme.typography.bodySmall, color = HubTextSlate)
                        Text("Last sync: ${formatTimestamp(d.lastSyncAt)} • Consent: ${if (d.sharingApproved) "Approved" else "Private"}", style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatusBadge(d.status, color = statusColor(d.status))
                        if (isDup) StatusBadge("Duplicate", color = HubWarning)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.updateDeviceAdmin(d, "disconnected") }) { Text("Disconnect") }
                    if (d.status != "active") {
                        Button(onClick = { vm.updateDeviceAdmin(d, "active") }) { Text("Restore Active") }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminNotificationsScreen(vm: HubViewModel) {
    val sharedState by vm.sharedNotifications.collectAsStateWithLifecycle()
    val shared = (sharedState as? UiState.Success)?.data.orEmpty()
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var appFilter by remember { mutableStateOf("All") }
    var deviceFilter by remember { mutableStateOf("All") }
    var dateRange by remember { mutableStateOf("All") }

    val deviceOptions = remember(shared) {
        listOf("All") + shared.map { it.deviceName }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val filtered = remember(shared, query, appFilter, deviceFilter, dateRange) {
        shared.filter { n ->
            (appFilter == "All" || n.sourceApp.equals(appFilter, true)) &&
                (deviceFilter == "All" || n.deviceName == deviceFilter) &&
                ExportHelper.matchesDateRange(n.createdAt?.seconds, dateRange) &&
                (query.isBlank() || n.title.contains(query, true) || n.content.contains(query, true))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionHeader("Authorized Shared Alerts (Features 26–40)", "${filtered.size} of ${shared.size} owner-approved alerts") }
        item { StreamStatusNotice(states = listOf("Shared Alerts" to sharedState)) }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        ExportHelper.shareText(
                            ctx,
                            "Authorized Shared Alerts CSV",
                            ExportHelper.notificationsToCsv(filtered),
                            "text/csv"
                        )
                    },
                    enabled = filtered.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export CSV")
                }
                OutlinedButton(
                    onClick = { vm.purgeExpiredNotifications() },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Run Retention")
                }
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search authorized notifications...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("All", "WhatsApp", "Facebook", "Messenger", "Instagram", "SMS", "Android Share")) { app ->
                    FilterChip(selected = appFilter == app, onClick = { appFilter = app }, label = { Text(app) })
                }
            }
            if (deviceOptions.size > 1) {
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(deviceOptions) { dev ->
                        FilterChip(
                            selected = deviceFilter == dev,
                            onClick = { deviceFilter = dev },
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
                    icon = Icons.Outlined.NotificationsOff,
                    title = "No shared notifications",
                    message = "Only notifications explicitly approved by the device owner appear in the admin monitor."
                )
            }
        } else {
            items(filtered, key = { it.id }) { n ->
                HubCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatusBadge(n.sourceApp, color = HubCyan)
                        Text(formatTimestamp(n.createdAt), style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                    }
                    Text(n.title, style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                    Text(n.content, style = MaterialTheme.typography.bodyMedium, color = HubTextSlate)
                    Text("Device: ${n.deviceName} • Status: ${n.deliveryStatus}", style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                }
            }
        }
    }
}

@Composable
private fun AdminPermissionsScreen(vm: HubViewModel) {
    val consentsState by vm.allConsents.collectAsStateWithLifecycle()
    val consents = (consentsState as? UiState.Success)?.data.orEmpty()
    val ctx = LocalContext.current
    var statusFilter by remember { mutableStateOf("All") }
    var dateRange by remember { mutableStateOf("All") }
    var query by remember { mutableStateOf("") }
    val filtered = remember(consents, statusFilter, dateRange, query) {
        consents.filter { c ->
            (statusFilter == "All" || c.consentStatus.equals(statusFilter, ignoreCase = true)) &&
                ExportHelper.matchesDateRange(c.updatedAt?.seconds ?: c.createdAt?.seconds, dateRange) &&
                (query.isBlank() ||
                    c.deviceName.contains(query, true) ||
                    c.grantedByEmail.contains(query, true) ||
                    c.scope.contains(query, true))
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                "Consent Governance (Features 71–77)",
                "${filtered.size} of ${consents.size} records",
                trailing = {
                    if (filtered.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                ExportHelper.shareText(
                                    ctx,
                                    "Notification Hub Consents CSV",
                                    ExportHelper.consentsToCsv(filtered),
                                    "text/csv"
                                )
                            },
                            modifier = Modifier.testTag("export_consents_csv_btn")
                        ) { Text("CSV") }
                    }
                }
            )
        }
        item { StreamStatusNotice(states = listOf("Consents" to consentsState)) }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search owner email, device, or scope...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_consent_search")
            )
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("All", "pending", "approved", "rejected", "revoked")) { s ->
                    FilterChip(
                        selected = statusFilter == s,
                        onClick = { statusFilter = s },
                        label = { Text(s.replaceFirstChar { it.uppercase() }) }
                    )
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
            item { HubEmptyState(Icons.Outlined.AdminPanelSettings, "No matching consent records", "Device consent events populate automatically.") }
        } else {
            items(filtered, key = { it.id }) { c ->
                HubCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(c.deviceName, style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                            Text("Owner: ${c.grantedByEmail}", style = MaterialTheme.typography.bodySmall, color = HubTextSlate)
                            Text("${c.scope} • ${formatTimestamp(c.updatedAt)}", style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                        }
                        StatusBadge(c.consentStatus, color = statusColor(c.consentStatus))
                    }
                    if (c.consentStatus == "pending") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { vm.updateConsentAdmin(c, "approved") }) { Text("Approve") }
                            OutlinedButton(onClick = { vm.updateConsentAdmin(c, "rejected") }) { Text("Reject", color = HubDanger) }
                        }
                    }
                }
            }
        }
    }
}
