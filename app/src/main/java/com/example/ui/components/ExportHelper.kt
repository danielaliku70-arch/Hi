package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import com.example.data.EmailLog
import com.example.data.HubNotification
import com.example.data.PlatformSetting
import com.example.data.UserProfile

/**
 * Zero-permission CSV/report sharing via Android Share Sheet and clipboard utilities.
 * Sanitizes CSV cells against spreadsheet formula injection (=, +, -, @).
 */
object ExportHelper {

    private fun csvCell(raw: String?): String {
        val text = (raw ?: "").replace("\"", "\"\"").replace("\n", " ").replace("\r", " ")
        val neutralized = if (text.isNotEmpty() && text[0] in charArrayOf('=', '+', '-', '@', '\t')) {
            "'$text"
        } else {
            text
        }
        return "\"$neutralized\""
    }

    fun notificationsToCsv(items: List<HubNotification>): String {
        val sb = StringBuilder()
        sb.appendLine("source_app,title,content,device_name,sync_status,delivery_status,shared_with_admin,timestamp")
        items.forEach { n ->
            sb.appendLine(
                listOf(
                    csvCell(n.sourceApp),
                    csvCell(n.title),
                    csvCell(n.content),
                    csvCell(n.deviceName),
                    csvCell(n.syncStatus),
                    csvCell(n.deliveryStatus),
                    csvCell(n.sharedWithAdmin.toString()),
                    csvCell(formatTimestamp(n.createdAt))
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun emailsToCsv(items: List<EmailLog>): String {
        val sb = StringBuilder()
        sb.appendLine("status,sender_name,sender_email,recipient_email,subject,error_detail,timestamp")
        items.forEach { e ->
            sb.appendLine(
                listOf(
                    csvCell(e.status),
                    csvCell(e.senderName),
                    csvCell(e.senderEmail),
                    csvCell(e.recipientEmail),
                    csvCell(e.subject),
                    csvCell(e.errorDetail),
                    csvCell(formatTimestamp(e.createdAt))
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun platformReportToText(
        profiles: List<UserProfile>,
        deviceCount: Int,
        activeDeviceCount: Int,
        sharedNotifCount: Int,
        emailCount: Int,
        failedEmailCount: Int,
        settings: PlatformSetting?
    ): String {
        val sb = StringBuilder()
        sb.appendLine("NOTIFICATION HUB - PLATFORM SUMMARY REPORT")
        sb.appendLine("==========================================")
        sb.appendLine("Total Users: ${profiles.size}")
        sb.appendLine("Active Users: ${profiles.count { it.status == "active" }}")
        sb.appendLine("Suspended Users: ${profiles.count { it.status == "suspended" }}")
        sb.appendLine("Registered Devices: $deviceCount ($activeDeviceCount active)")
        sb.appendLine("Authorized Shared Alerts: $sharedNotifCount")
        sb.appendLine("Total Email Records: $emailCount ($failedEmailCount failed)")
        sb.appendLine("Retention Policy: ${settings?.retentionDays ?: 30} days")
        sb.appendLine("Device Limit / User: ${settings?.deviceLimitPerUser ?: 5}")
        sb.appendLine("Rate Limit: ${settings?.rateLimitPerMinute ?: 60} req/min")
        sb.appendLine("Maintenance Mode: ${if (settings?.maintenanceMode == true) "Enabled" else "Disabled"}")
        return sb.toString()
    }

    fun securityLogsToCsv(items: List<com.example.data.SecurityLog>): String {
        val sb = StringBuilder()
        sb.appendLine("event_type,severity,actor_email,detail,timestamp")
        items.forEach { l ->
            sb.appendLine(
                listOf(
                    csvCell(l.eventType),
                    csvCell(l.severity),
                    csvCell(l.actorEmail),
                    csvCell(l.detail),
                    csvCell(formatTimestamp(l.createdAt))
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun auditLogsToCsv(items: List<com.example.data.AdminAuditLog>): String {
        val sb = StringBuilder()
        sb.appendLine("action,actor_email,target_type,target_id,detail,timestamp")
        items.forEach { a ->
            sb.appendLine(
                listOf(
                    csvCell(a.action),
                    csvCell(a.actorEmail),
                    csvCell(a.targetType),
                    csvCell(a.targetId),
                    csvCell(a.detail),
                    csvCell(formatTimestamp(a.createdAt))
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun devicesToCsv(items: List<com.example.data.Device>): String {
        val sb = StringBuilder()
        sb.appendLine("device_name,model,manufacturer,android_version,status,sync_mode,sharing_approved,duplicate_flag,last_sync")
        items.forEach { d ->
            sb.appendLine(
                listOf(
                    csvCell(d.deviceName),
                    csvCell(d.model),
                    csvCell(d.manufacturer),
                    csvCell(d.androidVersion),
                    csvCell(d.status),
                    csvCell(d.syncMode),
                    csvCell(d.sharingApproved.toString()),
                    csvCell(d.duplicateFlag.toString()),
                    csvCell(formatTimestamp(d.lastSyncAt))
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun userActivityToCsv(items: List<com.example.data.SecurityLog>): String {
        return securityLogsToCsv(items)
    }

    fun usersToCsv(items: List<UserProfile>): String {
        val sb = StringBuilder()
        sb.appendLine("display_name,email,role,status,mfa_required,consent_granted,joined_at")
        items.forEach { p ->
            sb.appendLine(
                listOf(
                    csvCell(p.displayName),
                    csvCell(p.email),
                    csvCell(p.role),
                    csvCell(p.status),
                    csvCell(p.mfaRequired.toString()),
                    csvCell(p.consentGranted.toString()),
                    csvCell(formatTimestamp(p.createdAt))
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun consentsToCsv(items: List<com.example.data.NotificationConsent>): String {
        val sb = StringBuilder()
        sb.appendLine("device_name,owner_email,consent_status,scope,updated_at")
        items.forEach { c ->
            sb.appendLine(
                listOf(
                    csvCell(c.deviceName),
                    csvCell(c.grantedByEmail),
                    csvCell(c.consentStatus),
                    csvCell(c.scope),
                    csvCell(formatTimestamp(c.updatedAt))
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun executiveReportToText(
        snapshot: com.example.data.AdminAnalyticsSnapshot,
        settings: PlatformSetting?
    ): String {
        val sb = StringBuilder()
        sb.appendLine("NOTIFICATION HUB - EXECUTIVE ACTIVITY REPORT (${snapshot.windowLabel.uppercase()})")
        sb.appendLine("=============================================================")
        sb.appendLine("Users: ${snapshot.totalUsers} total (${snapshot.activeUsers} active, ${snapshot.suspendedUsers} suspended)")
        sb.appendLine("Device Fleet: ${snapshot.totalDevices} total (${snapshot.activeDevices} active, ${snapshot.duplicateDevices} duplicate models)")
        sb.appendLine("Fleet Sync Health: ${snapshot.fleetHealthPercent}%")
        sb.appendLine("Authorized Shared Alerts (${snapshot.windowLabel}): ${snapshot.totalSharedAlerts}")
        sb.appendLine("Security Events (${snapshot.windowLabel}): ${snapshot.totalSecurityEvents} (${snapshot.criticalSecurityEvents} critical)")
        sb.appendLine("Admin Audit Actions (${snapshot.windowLabel}): ${snapshot.totalAuditEvents}")
        sb.appendLine("Email Activity (${snapshot.windowLabel}): ${snapshot.totalEmails} total (${snapshot.failedEmails} failed)")
        sb.appendLine()
        sb.appendLine("Fleet Status Breakdown:")
        snapshot.fleetStatus.forEach { sb.appendLine("  - ${it.label}: ${it.count} (${it.percent}%)") }
        sb.appendLine("Consent Governance:")
        snapshot.consentBreakdown.forEach { sb.appendLine("  - ${it.label}: ${it.count} (${it.percent}%)") }
        if (snapshot.topSources.isNotEmpty()) {
            sb.appendLine("Top Alert Sources:")
            snapshot.topSources.forEach { sb.appendLine("  - ${it.label}: ${it.count} (${it.percent}%)") }
        }
        if (snapshot.topDeviceModels.isNotEmpty()) {
            sb.appendLine("Top Device Models:")
            snapshot.topDeviceModels.forEach { sb.appendLine("  - ${it.label}: ${it.count} (${it.percent}%)") }
        }
        if (snapshot.osVersionBreakdown.isNotEmpty()) {
            sb.appendLine("Android OS Mix:")
            snapshot.osVersionBreakdown.forEach { sb.appendLine("  - ${it.label}: ${it.count} (${it.percent}%)") }
        }
        if (snapshot.topAdminActions.isNotEmpty()) {
            sb.appendLine("Top Admin Actions:")
            snapshot.topAdminActions.forEach { sb.appendLine("  - ${it.label}: ${it.count} (${it.percent}%)") }
        }
        sb.appendLine()
        sb.appendLine("Governance Policies:")
        sb.appendLine("  - Retention: ${settings?.retentionDays ?: 30} days | Device Limit/User: ${settings?.deviceLimitPerUser ?: 5}")
        sb.appendLine("  - Rate Limit: ${settings?.rateLimitPerMinute ?: 60} req/min | Maintenance: ${if (settings?.maintenanceMode == true) "Enabled" else "Disabled"}")
        return sb.toString()
    }

    fun userAccountReportToText(
        profile: UserProfile?,
        devices: List<com.example.data.Device>,
        notifications: List<HubNotification>,
        consents: List<com.example.data.NotificationConsent>,
        sessions: List<com.example.data.UserSession>,
        settings: PlatformSetting?
    ): String {
        val sb = StringBuilder()
        sb.appendLine("NOTIFICATION HUB - PERSONAL ACCOUNT DATA EXPORT")
        sb.appendLine("===============================================")
        sb.appendLine("Display Name: ${profile?.displayName.orEmpty().ifBlank { "Unnamed" }}")
        sb.appendLine("Email: ${profile?.email.orEmpty()}")
        sb.appendLine("Role: ${profile?.role ?: "user"} | Status: ${profile?.status ?: "active"}")
        sb.appendLine("MFA Flag: ${if (profile?.mfaRequired == true) "Enabled" else "Standard"}")
        val limit = settings?.deviceLimitPerUser ?: 5L
        val connected = devices.count { it.status != "disconnected" }
        sb.appendLine("Device Quota: $connected / $limit connected (${devices.size} total records)")
        sb.appendLine("Logged Alerts: ${notifications.size} (${notifications.count { it.sharedWithAdmin }} shared with admin)")
        sb.appendLine("Consent Records: ${consents.size} (${consents.count { it.consentStatus == "approved" }} approved)")
        sb.appendLine("Active Sessions: ${sessions.count { it.status == "active" }} / ${sessions.size} total")
        sb.appendLine("Retention Policy: ${settings?.retentionDays ?: 30} days")
        if (devices.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("Registered Devices:")
            devices.forEach { d ->
                sb.appendLine("  - ${d.deviceName} (${d.model}, ${d.androidVersion}) [${d.status}] Sharing: ${if (d.sharingApproved) "On" else "Private"}")
            }
        }
        return sb.toString()
    }

    fun shareText(context: Context, title: String, content: String, mimeType: String = "text/plain") {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, content)
        }
        val chooser = Intent.createChooser(sendIntent, title)
        context.startActivity(chooser)
    }

    val DATE_RANGE_OPTIONS = listOf("All", "24h", "7d", "30d")

    fun matchesDateRange(createdSeconds: Long?, range: String, nowSeconds: Long = System.currentTimeMillis() / 1000L): Boolean {
        if (range == "All") return true
        val created = createdSeconds ?: return false
        val windowSeconds = when (range) {
            "24h" -> 86400L
            "7d" -> 7L * 86400L
            "30d" -> 30L * 86400L
            else -> return true
        }
        return (nowSeconds - created) <= windowSeconds
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}
