package com.example.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class TrendPoint(
    val label: String,
    val count: Int
)

data class BreakdownItem(
    val label: String,
    val count: Int,
    val percent: Int
)

data class UserInsightsSnapshot(
    val totalDevices: Int,
    val activeDevices: Int,
    val duplicateDevices: Int,
    val syncHealthPercent: Int,
    val totalAlerts: Int,
    val sharedAlerts: Int,
    val sharingPercent: Int,
    val alertTrend: List<TrendPoint>,
    val topSources: List<BreakdownItem>,
    val securityBySeverity: List<BreakdownItem>
)

data class AdminAnalyticsSnapshot(
    val windowLabel: String,
    val totalUsers: Int,
    val activeUsers: Int,
    val suspendedUsers: Int,
    val totalDevices: Int,
    val activeDevices: Int,
    val duplicateDevices: Int,
    val fleetHealthPercent: Int,
    val totalSharedAlerts: Int,
    val totalSecurityEvents: Int,
    val criticalSecurityEvents: Int,
    val totalEmails: Int,
    val failedEmails: Int,
    val fleetStatus: List<BreakdownItem>,
    val consentBreakdown: List<BreakdownItem>,
    val securitySeverity: List<BreakdownItem>,
    val emailBreakdown: List<BreakdownItem>,
    val topSources: List<BreakdownItem>,
    val topDeviceModels: List<BreakdownItem>,
    val alertTrend: List<TrendPoint>,
    val securityTrend: List<TrendPoint>,
    val userStatusBreakdown: List<BreakdownItem> = emptyList(),
    val osVersionBreakdown: List<BreakdownItem> = emptyList(),
    val totalAuditEvents: Int = 0,
    val topAdminActions: List<BreakdownItem> = emptyList(),
    val topAuditActors: List<BreakdownItem> = emptyList(),
    val auditTrend: List<TrendPoint> = emptyList()
)

object AnalyticsEngine {

    val WINDOWS = listOf("24h", "7d", "30d", "All")

    fun windowSeconds(window: String): Long? = when (window) {
        "24h" -> 86400L
        "7d" -> 7L * 86400L
        "30d" -> 30L * 86400L
        else -> null
    }

    fun isInWindow(createdSeconds: Long?, window: String, nowSeconds: Long): Boolean {
        val maxAge = windowSeconds(window) ?: return true
        val created = createdSeconds ?: return false
        return (nowSeconds - created) <= maxAge
    }

    fun computePercent(part: Int, total: Int): Int {
        if (total <= 0 || part <= 0) return 0
        return ((part.toFloat() / total.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
    }

    fun computeHealthPercent(activeCount: Int, duplicateCount: Int, totalCount: Int): Int {
        if (totalCount <= 0) return 100
        val healthy = (activeCount - duplicateCount).coerceAtLeast(0)
        return computePercent(healthy, totalCount)
    }

    fun buildBreakdown(pairs: List<Pair<String, Int>>): List<BreakdownItem> {
        val total = pairs.sumOf { it.second }
        return pairs.map { (label, count) ->
            BreakdownItem(label = label, count = count, percent = computePercent(count, total))
        }
    }

    fun buildTopBreakdown(values: List<String>, maxItems: Int = 5): List<BreakdownItem> {
        if (values.isEmpty()) return emptyList()
        val counts = values
            .map { it.trim().ifBlank { "Unknown" } }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(maxItems)
        val total = values.size
        return counts.map { (label, count) ->
            BreakdownItem(label = label, count = count, percent = computePercent(count, total))
        }
    }

    fun buildTimeSeries(
        timestampsSeconds: List<Long?>,
        window: String,
        nowSeconds: Long = System.currentTimeMillis() / 1000L
    ): List<TrendPoint> {
        val valid = timestampsSeconds.filterNotNull()
        val bucketCount = when (window) {
            "24h" -> 6 // 4-hour buckets
            "7d" -> 7  // daily buckets
            "30d" -> 6 // 5-day buckets
            else -> 6  // 6 evenly spaced windows (30d total rolling view or span)
        }
        val bucketSpanSeconds = when (window) {
            "24h" -> 4L * 3600L
            "7d" -> 86400L
            "30d" -> 5L * 86400L
            else -> 5L * 86400L
        }
        val totalSpan = bucketCount * bucketSpanSeconds
        val startSeconds = nowSeconds - totalSpan
        val counts = IntArray(bucketCount)

        for (ts in valid) {
            if (ts < startSeconds || ts > nowSeconds + bucketSpanSeconds) continue
            val idx = ((ts - startSeconds) / bucketSpanSeconds).toInt().coerceIn(0, bucketCount - 1)
            counts[idx]++
        }

        val labelFmt = if (window == "24h") {
            SimpleDateFormat("HH:00", Locale.getDefault())
        } else {
            SimpleDateFormat("MMM d", Locale.getDefault())
        }

        return (0 until bucketCount).map { i ->
            val bucketEndSec = startSeconds + (i + 1) * bucketSpanSeconds
            val label = labelFmt.format(Date(bucketEndSec * 1000L))
            TrendPoint(label = label, count = counts[i])
        }
    }

    fun computeUserInsights(
        devices: List<Device>,
        notifications: List<HubNotification>,
        securityLogs: List<SecurityLog>,
        window: String = "7d",
        nowSeconds: Long = System.currentTimeMillis() / 1000L
    ): UserInsightsSnapshot {
        val active = devices.count { it.status == "active" }
        val duplicates = devices.count { it.duplicateFlag && it.status != "disconnected" }
        val windowedAlerts = notifications.filter { isInWindow(it.createdAt?.seconds, window, nowSeconds) }
        val windowedLogs = securityLogs.filter { isInWindow(it.createdAt?.seconds, window, nowSeconds) }
        val shared = windowedAlerts.count { it.sharedWithAdmin }

        return UserInsightsSnapshot(
            totalDevices = devices.size,
            activeDevices = active,
            duplicateDevices = duplicates,
            syncHealthPercent = computeHealthPercent(active, duplicates, devices.size),
            totalAlerts = windowedAlerts.size,
            sharedAlerts = shared,
            sharingPercent = computePercent(shared, windowedAlerts.size),
            alertTrend = buildTimeSeries(windowedAlerts.map { it.createdAt?.seconds }, window, nowSeconds),
            topSources = buildTopBreakdown(windowedAlerts.map { it.sourceApp }),
            securityBySeverity = buildBreakdown(
                listOf(
                    "Info" to windowedLogs.count { it.severity.equals("info", true) },
                    "Warning" to windowedLogs.count { it.severity.equals("warning", true) },
                    "Critical" to windowedLogs.count { it.severity.equals("critical", true) }
                )
            )
        )
    }

    fun computeAdminAnalytics(
        profiles: List<UserProfile>,
        devices: List<Device>,
        sharedNotifications: List<HubNotification>,
        consents: List<NotificationConsent>,
        emails: List<EmailLog>,
        securityLogs: List<SecurityLog>,
        window: String = "7d",
        nowSeconds: Long = System.currentTimeMillis() / 1000L,
        auditLogs: List<AdminAuditLog> = emptyList()
    ): AdminAnalyticsSnapshot {
        val filteredAlerts = sharedNotifications.filter { isInWindow(it.createdAt?.seconds, window, nowSeconds) }
        val filteredSecurity = securityLogs.filter { isInWindow(it.createdAt?.seconds, window, nowSeconds) }
        val filteredEmails = emails.filter { isInWindow(it.createdAt?.seconds, window, nowSeconds) }
        val filteredConsents = consents.filter { isInWindow(it.updatedAt?.seconds ?: it.createdAt?.seconds, window, nowSeconds) }
        val filteredAudit = auditLogs.filter { isInWindow(it.createdAt?.seconds, window, nowSeconds) }

        val activeUsers = profiles.count { it.status == "active" }
        val suspendedUsers = profiles.count { it.status == "suspended" }
        val activeDevices = devices.count { it.status == "active" }
        val offlineDevices = devices.count { it.status == "offline" || it.status == "pending" }
        val disconnectedDevices = devices.count { it.status == "disconnected" }
        val duplicateDevices = devices.count { it.duplicateFlag && it.status != "disconnected" }
        val failedEmails = filteredEmails.count { it.status == "failed" }

        return AdminAnalyticsSnapshot(
            windowLabel = if (window == "All") "All Time" else "Last $window",
            totalUsers = profiles.size,
            activeUsers = activeUsers,
            suspendedUsers = suspendedUsers,
            totalDevices = devices.size,
            activeDevices = activeDevices,
            duplicateDevices = duplicateDevices,
            fleetHealthPercent = computeHealthPercent(activeDevices, duplicateDevices, devices.size),
            totalSharedAlerts = filteredAlerts.size,
            totalSecurityEvents = filteredSecurity.size,
            criticalSecurityEvents = filteredSecurity.count { it.severity.equals("critical", true) },
            totalEmails = filteredEmails.size,
            failedEmails = failedEmails,
            fleetStatus = buildBreakdown(
                listOf(
                    "Active" to activeDevices,
                    "Offline" to offlineDevices,
                    "Disconnected" to disconnectedDevices
                )
            ),
            consentBreakdown = buildBreakdown(
                listOf(
                    "Approved" to filteredConsents.count { it.consentStatus == "approved" },
                    "Pending" to filteredConsents.count { it.consentStatus == "pending" },
                    "Rejected" to filteredConsents.count { it.consentStatus == "rejected" },
                    "Revoked" to filteredConsents.count { it.consentStatus == "revoked" }
                )
            ),
            securitySeverity = buildBreakdown(
                listOf(
                    "Info" to filteredSecurity.count { it.severity.equals("info", true) },
                    "Warning" to filteredSecurity.count { it.severity.equals("warning", true) },
                    "Critical" to filteredSecurity.count { it.severity.equals("critical", true) }
                )
            ),
            emailBreakdown = buildBreakdown(
                listOf(
                    "Sent" to filteredEmails.count { it.status == "sent" || it.status == "delivered" },
                    "Drafts" to filteredEmails.count { it.status == "draft" },
                    "Failed" to failedEmails,
                    "Bounced" to filteredEmails.count { it.status == "bounced" }
                )
            ),
            topSources = buildTopBreakdown(filteredAlerts.map { it.sourceApp }),
            topDeviceModels = buildTopBreakdown(devices.map { it.model }),
            alertTrend = buildTimeSeries(filteredAlerts.map { it.createdAt?.seconds }, window, nowSeconds),
            securityTrend = buildTimeSeries(filteredSecurity.map { it.createdAt?.seconds }, window, nowSeconds),
            userStatusBreakdown = buildBreakdown(
                listOf(
                    "Active" to activeUsers,
                    "Suspended" to suspendedUsers,
                    "Other" to profiles.count { it.status != "active" && it.status != "suspended" }
                )
            ),
            osVersionBreakdown = buildTopBreakdown(devices.map { it.androidVersion }),
            totalAuditEvents = filteredAudit.size,
            topAdminActions = buildTopBreakdown(filteredAudit.map { it.action.replace("_", " ") }),
            topAuditActors = buildTopBreakdown(filteredAudit.map { it.actorEmail }),
            auditTrend = buildTimeSeries(filteredAudit.map { it.createdAt?.seconds }, window, nowSeconds)
        )
    }
}
