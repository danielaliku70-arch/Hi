package com.example.ui.admin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AnalyticsEngine
import com.example.data.UiState
import com.example.ui.HubViewModel
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun AdminAnalyticsScreen(vm: HubViewModel) {
    val profilesState by vm.allProfiles.collectAsStateWithLifecycle()
    val devicesState by vm.allDevices.collectAsStateWithLifecycle()
    val sharedState by vm.sharedNotifications.collectAsStateWithLifecycle()
    val consentsState by vm.allConsents.collectAsStateWithLifecycle()
    val emailsState by vm.emailLogs.collectAsStateWithLifecycle()
    val securityState by vm.allSecurityLogs.collectAsStateWithLifecycle()
    val auditState by vm.auditLogs.collectAsStateWithLifecycle()
    val settings by vm.platformSettings.collectAsStateWithLifecycle()
    val ctx = LocalContext.current

    var selectedWindow by remember { mutableStateOf("7d") }

    val profiles = (profilesState as? UiState.Success)?.data.orEmpty()
    val devices = (devicesState as? UiState.Success)?.data.orEmpty()
    val shared = (sharedState as? UiState.Success)?.data.orEmpty()
    val consents = (consentsState as? UiState.Success)?.data.orEmpty()
    val emails = (emailsState as? UiState.Success)?.data.orEmpty()
    val security = (securityState as? UiState.Success)?.data.orEmpty()
    val audit = (auditState as? UiState.Success)?.data.orEmpty()

    val snapshot = remember(profiles, devices, shared, consents, emails, security, audit, selectedWindow) {
        AnalyticsEngine.computeAdminAnalytics(
            profiles = profiles,
            devices = devices,
            sharedNotifications = shared,
            consents = consents,
            emails = emails,
            securityLogs = security,
            window = selectedWindow,
            auditLogs = audit
        )
    }

    val fleetSlices = remember(snapshot.fleetStatus) {
        val colors = listOf(HubSuccess, HubWarning, HubDanger)
        snapshot.fleetStatus.mapIndexed { i, item ->
            ChartSlice(item.label, item.count, item.percent, colors.getOrElse(i) { HubPrimaryLight })
        }
    }

    val consentSlices = remember(snapshot.consentBreakdown) {
        val colors = listOf(HubSuccess, HubWarning, HubDanger, HubTextMuted)
        snapshot.consentBreakdown.mapIndexed { i, item ->
            ChartSlice(item.label, item.count, item.percent, colors.getOrElse(i) { HubCyan })
        }
    }

    val securitySlices = remember(snapshot.securitySeverity) {
        val colors = listOf(HubPrimaryLight, HubWarning, HubDanger)
        snapshot.securitySeverity.mapIndexed { i, item ->
            ChartSlice(item.label, item.count, item.percent, colors.getOrElse(i) { HubPurple })
        }
    }

    val userSlices = remember(snapshot.userStatusBreakdown) {
        val colors = listOf(HubSuccess, HubDanger, HubWarning)
        snapshot.userStatusBreakdown.mapIndexed { i, item ->
            ChartSlice(item.label, item.count, item.percent, colors.getOrElse(i) { HubPrimaryLight })
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Platform Analytics (Features 91–97)",
                subtitle = "Live Firestore aggregations · ${snapshot.windowLabel}"
            )
        }

        item {
            StreamStatusNotice(
                states = listOf(
                    "Users" to profilesState,
                    "Devices" to devicesState,
                    "Shared Alerts" to sharedState,
                    "Consents" to consentsState,
                    "Security Logs" to securityState,
                    "Audit Logs" to auditState
                )
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AnalyticsEngine.WINDOWS) { window ->
                    FilterChip(
                        selected = selectedWindow == window,
                        onClick = { selectedWindow = window },
                        label = { Text(if (window == "All") "All Time" else "Last $window") },
                        modifier = Modifier.testTag("analytics_window_$window")
                    )
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        ExportHelper.shareText(
                            ctx,
                            "Notification Hub Executive Report (${snapshot.windowLabel})",
                            ExportHelper.executiveReportToText(snapshot, settings)
                        )
                    },
                    modifier = Modifier.weight(1f).testTag("export_executive_report_btn")
                ) {
                    Icon(Icons.Outlined.Assessment, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Exec Report")
                }
                OutlinedButton(
                    onClick = {
                        ExportHelper.shareText(
                            ctx,
                            "Notification Hub Fleet CSV",
                            ExportHelper.devicesToCsv(devices),
                            "text/csv"
                        )
                    },
                    enabled = devices.isNotEmpty(),
                    modifier = Modifier.weight(1f).testTag("export_fleet_csv_btn")
                ) {
                    Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Fleet CSV")
                }
                OutlinedButton(
                    onClick = {
                        ExportHelper.shareText(
                            ctx,
                            "Notification Hub Audit CSV",
                            ExportHelper.auditLogsToCsv(audit),
                            "text/csv"
                        )
                    },
                    enabled = audit.isNotEmpty(),
                    modifier = Modifier.weight(1f).testTag("export_audit_csv_btn")
                ) {
                    Icon(Icons.Outlined.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Audit CSV")
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricTile(
                    title = "Fleet Health",
                    value = "${snapshot.fleetHealthPercent}%",
                    subtitle = "${snapshot.activeDevices}/${snapshot.totalDevices} active",
                    icon = Icons.Outlined.HealthAndSafety,
                    accent = if (snapshot.fleetHealthPercent >= 80) HubSuccess else HubWarning,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    title = "Shared Alerts",
                    value = snapshot.totalSharedAlerts.toString(),
                    subtitle = snapshot.windowLabel,
                    icon = Icons.Outlined.NotificationsActive,
                    accent = HubCyan,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricTile(
                    title = "Security Events",
                    value = snapshot.totalSecurityEvents.toString(),
                    subtitle = "${snapshot.criticalSecurityEvents} critical",
                    icon = Icons.Outlined.Security,
                    accent = if (snapshot.criticalSecurityEvents > 0) HubDanger else HubPrimaryLight,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    title = "Active Users",
                    value = "${snapshot.activeUsers}/${snapshot.totalUsers}",
                    subtitle = "${snapshot.suspendedUsers} suspended",
                    icon = Icons.Outlined.People,
                    accent = HubPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            HubCard {
                SectionHeader("Authorized Alert Trend", "Owner-shared notifications over ${snapshot.windowLabel}")
                TrendLineChart(
                    points = snapshot.alertTrend,
                    lineColor = HubCyan,
                    emptyMessage = "No authorized shared alerts in ${snapshot.windowLabel}."
                )
            }
        }

        item {
            HubCard {
                SectionHeader("Security Event Trend", "Log volume across ${snapshot.windowLabel}")
                TrendLineChart(
                    points = snapshot.securityTrend,
                    lineColor = HubWarning,
                    emptyMessage = "No security events recorded in ${snapshot.windowLabel}."
                )
            }
        }

        item {
            DonutChartCard(
                title = "Device Fleet Status",
                subtitle = "${snapshot.duplicateDevices} active duplicate model(s)",
                centerValue = snapshot.totalDevices.toString(),
                centerLabel = "Devices",
                slices = fleetSlices,
                emptyMessage = "No devices registered yet."
            )
        }

        item {
            DonutChartCard(
                title = "Consent Governance",
                subtitle = "Owner sharing decisions (${snapshot.windowLabel})",
                centerValue = snapshot.consentBreakdown.sumOf { it.count }.toString(),
                centerLabel = "Records",
                slices = consentSlices,
                emptyMessage = "No consent records in ${snapshot.windowLabel}."
            )
        }

        item {
            DonutChartCard(
                title = "Security Severity Breakdown",
                subtitle = snapshot.windowLabel,
                centerValue = snapshot.totalSecurityEvents.toString(),
                centerLabel = "Events",
                slices = securitySlices,
                emptyMessage = "No security events in ${snapshot.windowLabel}."
            )
        }

        item {
            HubCard {
                SectionHeader("Top Shared Alert Sources", "Ranked by volume (${snapshot.windowLabel})")
                HorizontalDistributionList(
                    items = snapshot.topSources,
                    barColor = HubPrimaryLight,
                    emptyMessage = "No shared alert sources in ${snapshot.windowLabel}."
                )
            }
        }

        item {
            DonutChartCard(
                title = "User Account Status",
                subtitle = "${snapshot.totalUsers} registered accounts",
                centerValue = snapshot.totalUsers.toString(),
                centerLabel = "Users",
                slices = userSlices,
                emptyMessage = "No registered accounts yet."
            )
        }

        item {
            HubCard {
                SectionHeader("Top Registered Device Models", "Hardware mix across all accounts")
                HorizontalDistributionList(
                    items = snapshot.topDeviceModels,
                    barColor = HubSuccess,
                    emptyMessage = "No devices registered yet."
                )
            }
        }

        item {
            HubCard {
                SectionHeader("Android OS Distribution", "Active & stored devices by OS version")
                HorizontalDistributionList(
                    items = snapshot.osVersionBreakdown,
                    barColor = HubCyan,
                    emptyMessage = "No OS version telemetry yet."
                )
            }
        }

        item {
            HubCard {
                SectionHeader("Admin Audit Activity Trend", "${snapshot.totalAuditEvents} privileged mutations (${snapshot.windowLabel})")
                TrendLineChart(
                    points = snapshot.auditTrend,
                    lineColor = HubPurple,
                    emptyMessage = "No admin audit actions in ${snapshot.windowLabel}."
                )
            }
        }

        item {
            HubCard {
                SectionHeader("Top Admin Actions", "Governance actions ranked by frequency")
                HorizontalDistributionList(
                    items = snapshot.topAdminActions,
                    barColor = HubPurple,
                    emptyMessage = "No admin actions in ${snapshot.windowLabel}."
                )
            }
        }

        item {
            HubCard {
                SectionHeader("Email Delivery Breakdown", snapshot.windowLabel)
                SimpleBarChart(
                    listOf(
                        ChartBarData("Sent", snapshot.emailBreakdown.getOrNull(0)?.count ?: 0, HubSuccess),
                        ChartBarData("Drafts", snapshot.emailBreakdown.getOrNull(1)?.count ?: 0, HubPrimaryLight),
                        ChartBarData("Failed", snapshot.emailBreakdown.getOrNull(2)?.count ?: 0, HubDanger),
                        ChartBarData("Bounced", snapshot.emailBreakdown.getOrNull(3)?.count ?: 0, HubWarning)
                    )
                )
            }
        }
    }
}
