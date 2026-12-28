package com.example

import com.example.data.AdminAuditLog
import com.example.data.AnalyticsEngine
import com.example.data.Device
import com.example.data.EmailLog
import com.example.data.FeatureCatalog
import com.example.data.HubNotification
import com.example.data.NotificationConsent
import com.example.data.PlatformSetting
import com.example.data.ResendProxyClient
import com.example.data.SecurityLog
import com.example.data.SliderHumanChallenge
import com.example.data.UserProfile
import com.example.data.UserSession
import com.example.data.VerificationEngine
import com.example.ui.components.ExportHelper
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationHubUnitTest {

    @Test
    fun featureCatalog_containsExactly100UniqueSequentialFeatures() {
        val items = FeatureCatalog.all
        assertEquals(100, items.size)
        assertEquals((1..100).toList(), items.map { it.number }.sorted())
        assertTrue(items.all { it.title.isNotBlank() && it.category.isNotBlank() })
    }

    @Test
    fun notificationsToCsv_neutralizesFormulaInjectionAndEscapesQuotes() {
        val items = listOf(
            HubNotification(
                sourceApp = "=SUM(A1)",
                title = "+cmd|' /C calc'!A0",
                content = "Line1\n\"Quoted\" -test @admin",
                deviceName = "\tTabDevice",
                syncStatus = "synced",
                deliveryStatus = "delivered",
                sharedWithAdmin = true,
                createdAt = Timestamp(1700000000L, 0)
            )
        )
        val csv = ExportHelper.notificationsToCsv(items)
        val lines = csv.trim().lines()
        assertEquals(2, lines.size)
        assertTrue(lines[0].startsWith("source_app,title,content"))
        assertTrue(lines[1].contains("\"'=SUM(A1)\""))
        assertTrue(lines[1].contains("\"'+cmd|' /C calc'!A0\""))
        assertTrue(lines[1].contains("\"'\tTabDevice\""))
        assertTrue(lines[1].contains("\"Line1 \"\"Quoted\"\" -test @admin\""))
    }

    @Test
    fun emailsToCsv_containsStatusAndNeutralizesDangerousCells() {
        val logs = listOf(
            EmailLog(
                senderName = "Hub",
                senderEmail = "alerts@example.com",
                recipientEmail = "user@example.com",
                subject = "@malicious_formula",
                status = "failed",
                errorDetail = "-proxy offline",
                createdAt = Timestamp(1700000000L, 0)
            )
        )
        val csv = ExportHelper.emailsToCsv(logs)
        val lines = csv.trim().lines()
        assertEquals(2, lines.size)
        assertTrue(lines[1].contains("\"failed\""))
        assertTrue(lines[1].contains("\"'@malicious_formula\""))
        assertTrue(lines[1].contains("\"'-proxy offline\""))
    }

    @Test
    fun platformReportToText_includesAggregationsAndPolicies() {
        val profiles = listOf(
            UserProfile(status = "active"),
            UserProfile(status = "active"),
            UserProfile(status = "suspended")
        )
        val settings = PlatformSetting(
            maintenanceMode = true,
            retentionDays = 14L,
            deviceLimitPerUser = 3L,
            rateLimitPerMinute = 120L
        )
        val report = ExportHelper.platformReportToText(
            profiles = profiles,
            deviceCount = 5,
            activeDeviceCount = 4,
            sharedNotifCount = 12,
            emailCount = 7,
            failedEmailCount = 2,
            settings = settings
        )
        assertTrue(report.contains("Total Users: 3"))
        assertTrue(report.contains("Active Users: 2"))
        assertTrue(report.contains("Suspended Users: 1"))
        assertTrue(report.contains("Registered Devices: 5 (4 active)"))
        assertTrue(report.contains("Authorized Shared Alerts: 12"))
        assertTrue(report.contains("Total Email Records: 7 (2 failed)"))
        assertTrue(report.contains("Retention Policy: 14 days"))
        assertTrue(report.contains("Device Limit / User: 3"))
        assertTrue(report.contains("Rate Limit: 120 req/min"))
        assertTrue(report.contains("Maintenance Mode: Enabled"))
    }

    @Test
    fun matchesDateRange_filtersExpectedWindows() {
        val now = 1_700_000_000L
        assertTrue(ExportHelper.matchesDateRange(null, "All", now))
        assertFalse(ExportHelper.matchesDateRange(null, "24h", now))
        assertTrue(ExportHelper.matchesDateRange(now - 3600L, "24h", now))
        assertFalse(ExportHelper.matchesDateRange(now - 90_000L, "24h", now))
        assertTrue(ExportHelper.matchesDateRange(now - 5 * 86400L, "7d", now))
        assertFalse(ExportHelper.matchesDateRange(now - 10 * 86400L, "7d", now))
        assertTrue(ExportHelper.matchesDateRange(now - 20 * 86400L, "30d", now))
        assertFalse(ExportHelper.matchesDateRange(now - 40 * 86400L, "30d", now))
    }

    @Test
    fun securityAndAuditLogsToCsv_neutralizeFormulaInjection() {
        val secCsv = ExportHelper.securityLogsToCsv(
            listOf(
                SecurityLog(
                    eventType = "=bad_event",
                    severity = "critical",
                    actorEmail = "admin@example.com",
                    detail = "+injected",
                    createdAt = Timestamp(1700000000L, 0)
                )
            )
        )
        assertTrue(secCsv.contains("\"'=bad_event\""))
        assertTrue(secCsv.contains("\"'+injected\""))

        val auditCsv = ExportHelper.auditLogsToCsv(
            listOf(
                AdminAuditLog(
                    action = "@role_assigned",
                    actorEmail = "irenajons75@gmail.com",
                    targetType = "user_role",
                    targetId = "-uid1",
                    detail = "Assigned admin",
                    createdAt = Timestamp(1700000000L, 0)
                )
            )
        )
        assertTrue(auditCsv.contains("\"'@role_assigned\""))
        assertTrue(auditCsv.contains("\"'-uid1\""))
    }

    @Test
    fun validateHttpsUrl_blocksUnsafeSchemesPrivateHostsAndUserInfo() {
        assertTrue(ResendProxyClient.validateHttpsUrl("https://us-central1-demo.cloudfunctions.net/sendEmail").isSuccess)
        assertTrue(ResendProxyClient.validateHttpsUrl("https://172.32.0.1/hook").isSuccess)

        assertTrue(ResendProxyClient.validateHttpsUrl("http://example.com/send").isFailure)
        assertTrue(ResendProxyClient.validateHttpsUrl("https://user:pass@example.com/send").isFailure)
        assertTrue(ResendProxyClient.validateHttpsUrl("https://localhost/send").isFailure)
        assertTrue(ResendProxyClient.validateHttpsUrl("https://127.0.0.1/send").isFailure)
        assertTrue(ResendProxyClient.validateHttpsUrl("https://169.254.169.254/latest/meta-data").isFailure)
        assertTrue(ResendProxyClient.validateHttpsUrl("https://metadata.google.internal/").isFailure)
        assertTrue(ResendProxyClient.validateHttpsUrl("https://10.0.0.1/hook").isFailure)
        assertTrue(ResendProxyClient.validateHttpsUrl("https://172.16.5.1/hook").isFailure)
        assertTrue(ResendProxyClient.validateHttpsUrl("https://192.168.1.1/hook").isFailure)
        assertTrue(ResendProxyClient.validateHttpsUrl("https://[::1]/hook").isFailure)
        assertTrue(ResendProxyClient.validateHttpsUrl("https://[fe80::1]/hook").isFailure)
        assertTrue(ResendProxyClient.validateHttpsUrl("https://api.localhost/hook").isFailure)
    }

    @Test
    fun analyticsEngine_computeHealthAndPercentHandleEdgeCases() {
        assertEquals(0, AnalyticsEngine.computePercent(5, 0))
        assertEquals(0, AnalyticsEngine.computePercent(0, 10))
        assertEquals(0, AnalyticsEngine.computePercent(-2, 10))
        assertEquals(33, AnalyticsEngine.computePercent(1, 3))
        assertEquals(100, AnalyticsEngine.computePercent(15, 10))

        assertEquals(100, AnalyticsEngine.computeHealthPercent(activeCount = 0, duplicateCount = 0, totalCount = 0))
        assertEquals(100, AnalyticsEngine.computeHealthPercent(activeCount = 4, duplicateCount = 0, totalCount = 4))
        assertEquals(50, AnalyticsEngine.computeHealthPercent(activeCount = 3, duplicateCount = 1, totalCount = 4))
        assertEquals(0, AnalyticsEngine.computeHealthPercent(activeCount = 1, duplicateCount = 3, totalCount = 4))
    }

    @Test
    fun analyticsEngine_buildTopBreakdownOrdersCountsAndHandlesBlanks() {
        val items = AnalyticsEngine.buildTopBreakdown(
            listOf("Gmail", "  ", "Slack", "Gmail", "Slack", "Gmail", "Jira"),
            maxItems = 3
        )
        assertEquals(3, items.size)
        assertEquals("Gmail", items[0].label)
        assertEquals(3, items[0].count)
        assertEquals(43, items[0].percent)
        assertEquals("Slack", items[1].label)
        assertEquals(2, items[1].count)
        assertEquals("Jira", items[2].label)

        val withBlank = AnalyticsEngine.buildTopBreakdown(listOf(" ", ""), maxItems = 5)
        assertEquals(1, withBlank.size)
        assertEquals("Unknown", withBlank[0].label)
        assertEquals(2, withBlank[0].count)
        assertEquals(100, withBlank[0].percent)
    }

    @Test
    fun analyticsEngine_buildTimeSeriesBucketsCorrectlyAndIgnoresOldOrNull() {
        val now = 1_700_000_000L
        val h24 = AnalyticsEngine.buildTimeSeries(
            listOf(now - 3600L, now - 5 * 3600L, now - 30 * 3600L, null),
            window = "24h",
            nowSeconds = now
        )
        assertEquals(6, h24.size)
        assertEquals(2, h24.sumOf { it.count })

        val d7 = AnalyticsEngine.buildTimeSeries(
            listOf(now - 86400L, now - 3 * 86400L, now - 10 * 86400L, null),
            window = "7d",
            nowSeconds = now
        )
        assertEquals(7, d7.size)
        assertEquals(2, d7.sumOf { it.count })

        val d30 = AnalyticsEngine.buildTimeSeries(
            listOf(now - 2 * 86400L, now - 15 * 86400L, now - 45 * 86400L),
            window = "30d",
            nowSeconds = now
        )
        assertEquals(6, d30.size)
        assertEquals(2, d30.sumOf { it.count })
    }

    @Test
    fun analyticsEngine_computeUserAndAdminSnapshotsAggregateWindowsCorrectly() {
        val now = 1_700_000_000L
        val devices = listOf(
            Device(model = "Pixel 8", status = "active", duplicateFlag = false),
            Device(model = "Pixel 8", status = "active", duplicateFlag = true),
            Device(model = "Galaxy S24", status = "offline", duplicateFlag = false),
            Device(model = "Pixel 7", status = "disconnected", duplicateFlag = true)
        )
        val notifications = listOf(
            HubNotification(sourceApp = "Gmail", sharedWithAdmin = true, createdAt = Timestamp(now - 3600L, 0)),
            HubNotification(sourceApp = "Gmail", sharedWithAdmin = false, createdAt = Timestamp(now - 7200L, 0)),
            HubNotification(sourceApp = "OldApp", sharedWithAdmin = true, createdAt = Timestamp(now - 20 * 86400L, 0))
        )
        val logs = listOf(
            SecurityLog(severity = "critical", createdAt = Timestamp(now - 1800L, 0)),
            SecurityLog(severity = "info", createdAt = Timestamp(now - 5400L, 0)),
            SecurityLog(severity = "warning", createdAt = Timestamp(now - 15 * 86400L, 0))
        )

        val userSnap = AnalyticsEngine.computeUserInsights(
            devices = devices,
            notifications = notifications,
            securityLogs = logs,
            window = "7d",
            nowSeconds = now
        )
        assertEquals(4, userSnap.totalDevices)
        assertEquals(2, userSnap.activeDevices)
        assertEquals(1, userSnap.duplicateDevices) // disconnected duplicate excluded
        assertEquals(25, userSnap.syncHealthPercent) // (2-1)/4 = 25%
        assertEquals(2, userSnap.totalAlerts)
        assertEquals(1, userSnap.sharedAlerts)
        assertEquals(50, userSnap.sharingPercent)
        assertEquals("Gmail", userSnap.topSources.first().label)
        assertEquals(1, userSnap.securityBySeverity.first { it.label == "Critical" }.count)
        assertEquals(0, userSnap.securityBySeverity.first { it.label == "Warning" }.count)

        val adminSnap = AnalyticsEngine.computeAdminAnalytics(
            profiles = listOf(UserProfile(status = "active"), UserProfile(status = "suspended")),
            devices = devices,
            sharedNotifications = notifications.filter { it.sharedWithAdmin },
            consents = listOf(
                NotificationConsent(consentStatus = "approved", updatedAt = Timestamp(now - 3600L, 0)),
                NotificationConsent(consentStatus = "pending", createdAt = Timestamp(now - 7200L, 0)),
                NotificationConsent(consentStatus = "rejected", updatedAt = Timestamp(now - 40 * 86400L, 0))
            ),
            emails = listOf(
                EmailLog(status = "sent", createdAt = Timestamp(now - 3600L, 0)),
                EmailLog(status = "failed", createdAt = Timestamp(now - 3600L, 0)),
                EmailLog(status = "bounced", createdAt = Timestamp(now - 40 * 86400L, 0))
            ),
            securityLogs = logs,
            window = "7d",
            nowSeconds = now
        )
        assertEquals("Last 7d", adminSnap.windowLabel)
        assertEquals(2, adminSnap.totalUsers)
        assertEquals(1, adminSnap.activeUsers)
        assertEquals(1, adminSnap.suspendedUsers)
        assertEquals(25, adminSnap.fleetHealthPercent)
        assertEquals(1, adminSnap.totalSharedAlerts)
        assertEquals(2, adminSnap.totalSecurityEvents)
        assertEquals(1, adminSnap.criticalSecurityEvents)
        assertEquals(2, adminSnap.totalEmails)
        assertEquals(1, adminSnap.failedEmails)
        assertEquals(2, adminSnap.fleetStatus.first { it.label == "Active" }.count)
        assertEquals(1, adminSnap.fleetStatus.first { it.label == "Offline" }.count)
        assertEquals(1, adminSnap.fleetStatus.first { it.label == "Disconnected" }.count)
        assertEquals(1, adminSnap.consentBreakdown.first { it.label == "Approved" }.count)
        assertEquals(1, adminSnap.consentBreakdown.first { it.label == "Pending" }.count)
        assertEquals(0, adminSnap.consentBreakdown.first { it.label == "Rejected" }.count)
        assertEquals("Pixel 8", adminSnap.topDeviceModels.first().label)
    }

    @Test
    fun exportHelper_devicesCsvUserActivityCsvAndExecutiveReport() {
        val deviceCsv = ExportHelper.devicesToCsv(
            listOf(
                Device(
                    deviceName = "=EvilPhone",
                    model = "+Pixel 8",
                    manufacturer = "-Google",
                    androidVersion = "@14",
                    status = "active",
                    syncMode = "manual",
                    sharingApproved = true,
                    duplicateFlag = false,
                    lastSyncAt = Timestamp(1700000000L, 0)
                )
            )
        )
        val lines = deviceCsv.trim().lines()
        assertEquals(2, lines.size)
        assertTrue(lines[0].startsWith("device_name,model,manufacturer"))
        assertTrue(lines[1].contains("\"'=EvilPhone\""))
        assertTrue(lines[1].contains("\"'+Pixel 8\""))
        assertTrue(lines[1].contains("\"'-Google\""))
        assertTrue(lines[1].contains("\"'@14\""))

        val activityCsv = ExportHelper.userActivityToCsv(
            listOf(SecurityLog(eventType = "=login", severity = "info", actorEmail = "u@example.com", detail = "ok"))
        )
        assertTrue(activityCsv.contains("\"'=login\""))

        val now = 1_700_000_000L
        val snapshot = AnalyticsEngine.computeAdminAnalytics(
            profiles = listOf(UserProfile(status = "active")),
            devices = listOf(Device(model = "Pixel 9", status = "active")),
            sharedNotifications = listOf(HubNotification(sourceApp = "Slack", sharedWithAdmin = true, createdAt = Timestamp(now - 100L, 0))),
            consents = listOf(NotificationConsent(consentStatus = "approved", updatedAt = Timestamp(now - 100L, 0))),
            emails = listOf(EmailLog(status = "sent", createdAt = Timestamp(now - 100L, 0))),
            securityLogs = listOf(SecurityLog(severity = "info", createdAt = Timestamp(now - 100L, 0))),
            window = "24h",
            nowSeconds = now
        )
        val execReport = ExportHelper.executiveReportToText(
            snapshot = snapshot,
            settings = PlatformSetting(retentionDays = 21L, deviceLimitPerUser = 4L, rateLimitPerMinute = 90L, maintenanceMode = false)
        )
        assertTrue(execReport.contains("EXECUTIVE ACTIVITY REPORT (LAST 24H)"))
        assertTrue(execReport.contains("Fleet Sync Health: 100%"))
        assertTrue(execReport.contains("Top Alert Sources:"))
        assertTrue(execReport.contains("Slack: 1 (100%)"))
        assertTrue(execReport.contains("Top Device Models:"))
        assertTrue(execReport.contains("Pixel 9: 1 (100%)"))
        assertTrue(execReport.contains("Retention: 21 days | Device Limit/User: 4"))
        assertTrue(execReport.contains("Rate Limit: 90 req/min | Maintenance: Disabled"))
    }

    @Test
    fun analyticsEngine_includesUserStatusOsVersionAndAuditBreakdowns() {
        val now = 1_700_000_000L
        val snapshot = AnalyticsEngine.computeAdminAnalytics(
            profiles = listOf(
                UserProfile(status = "active"),
                UserProfile(status = "suspended"),
                UserProfile(status = "pending")
            ),
            devices = listOf(
                Device(model = "Pixel 9", androidVersion = "Android 15", status = "active"),
                Device(model = "Pixel 8", androidVersion = "Android 15", status = "active"),
                Device(model = "Galaxy S24", androidVersion = "Android 14", status = "offline")
            ),
            sharedNotifications = emptyList(),
            consents = emptyList(),
            emails = emptyList(),
            securityLogs = emptyList(),
            window = "7d",
            nowSeconds = now,
            auditLogs = listOf(
                AdminAuditLog(action = "role_assigned", actorEmail = "irenajons75@gmail.com", createdAt = Timestamp(now - 600L, 0)),
                AdminAuditLog(action = "role_assigned", actorEmail = "irenajons75@gmail.com", createdAt = Timestamp(now - 1200L, 0)),
                AdminAuditLog(action = "retention_purge", actorEmail = "admin2@example.com", createdAt = Timestamp(now - 1800L, 0)),
                AdminAuditLog(action = "old_action", actorEmail = "irenajons75@gmail.com", createdAt = Timestamp(now - 30 * 86400L, 0))
            )
        )
        assertEquals(1, snapshot.userStatusBreakdown.first { it.label == "Active" }.count)
        assertEquals(1, snapshot.userStatusBreakdown.first { it.label == "Suspended" }.count)
        assertEquals(1, snapshot.userStatusBreakdown.first { it.label == "Other" }.count)
        assertEquals("Android 15", snapshot.osVersionBreakdown.first().label)
        assertEquals(2, snapshot.osVersionBreakdown.first().count)
        assertEquals(3, snapshot.totalAuditEvents)
        assertEquals("role assigned", snapshot.topAdminActions.first().label)
        assertEquals(2, snapshot.topAdminActions.first().count)
        assertEquals("irenajons75@gmail.com", snapshot.topAuditActors.first().label)

        val execReport = ExportHelper.executiveReportToText(
            snapshot = snapshot,
            settings = PlatformSetting(retentionDays = 30L, deviceLimitPerUser = 5L)
        )
        assertTrue(execReport.contains("Admin Audit Actions (Last 7d): 3"))
        assertTrue(execReport.contains("Android OS Mix:"))
        assertTrue(execReport.contains("Android 15: 2"))
        assertTrue(execReport.contains("Top Admin Actions:"))
        assertTrue(execReport.contains("role assigned: 2"))
    }

    @Test
    fun exportHelper_userAccountReportToText_includesQuotaAndDevices() {
        val text = ExportHelper.userAccountReportToText(
            profile = UserProfile(displayName = "Alex", email = "alex@example.com", role = "user", status = "active", mfaRequired = true),
            devices = listOf(
                Device(deviceName = "Alex Pixel", model = "Pixel 9", androidVersion = "Android 15", status = "active", sharingApproved = true),
                Device(deviceName = "Old Phone", model = "Pixel 6", androidVersion = "Android 13", status = "disconnected", sharingApproved = false)
            ),
            notifications = listOf(HubNotification(sharedWithAdmin = true), HubNotification(sharedWithAdmin = false)),
            consents = listOf(NotificationConsent(consentStatus = "approved")),
            sessions = listOf(UserSession(status = "active"), UserSession(status = "revoked")),
            settings = PlatformSetting(deviceLimitPerUser = 4L, retentionDays = 14L)
        )
        assertTrue(text.contains("Display Name: Alex"))
        assertTrue(text.contains("MFA Flag: Enabled"))
        assertTrue(text.contains("Device Quota: 1 / 4 connected (2 total records)"))
        assertTrue(text.contains("Logged Alerts: 2 (1 shared with admin)"))
        assertTrue(text.contains("Active Sessions: 1 / 2 total"))
        assertTrue(text.contains("Retention Policy: 14 days"))
        assertTrue(text.contains("Alex Pixel (Pixel 9, Android 15) [active] Sharing: On"))
    }

    @Test
    fun exportHelper_usersAndConsentsToCsv_neutralizeFormulaInjection() {
        val usersCsv = ExportHelper.usersToCsv(
            listOf(
                UserProfile(
                    displayName = "=AdminName",
                    email = "admin@example.com",
                    role = "admin",
                    status = "active",
                    mfaRequired = true,
                    consentGranted = false,
                    createdAt = Timestamp(1700000000L, 0)
                )
            )
        )
        assertTrue(usersCsv.startsWith("display_name,email,role,status"))
        assertTrue(usersCsv.contains("\"'=AdminName\""))
        assertTrue(usersCsv.contains("\"admin\""))

        val consentsCsv = ExportHelper.consentsToCsv(
            listOf(
                NotificationConsent(
                    deviceName = "+Phone",
                    grantedByEmail = "@owner@example.com",
                    consentStatus = "approved",
                    scope = "-Full",
                    updatedAt = Timestamp(1700000000L, 0)
                )
            )
        )
        assertTrue(consentsCsv.startsWith("device_name,owner_email,consent_status"))
        assertTrue(consentsCsv.contains("\"'+Phone\""))
        assertTrue(consentsCsv.contains("\"'@owner@example.com\""))
        assertTrue(consentsCsv.contains("\"'-Full\""))
    }

    @Test
    fun verificationEngine_generatesSixDigitOtpAndVerifiesSaltedHash() {
        val code = VerificationEngine.generateOtpCode()
        assertEquals(6, code.length)
        assertTrue(code.all { it.isDigit() })

        val salt = VerificationEngine.generateSalt()
        val otherSalt = VerificationEngine.generateSalt()
        assertEquals(32, salt.length)
        assertTrue(salt != otherSalt)

        val hash = VerificationEngine.hashOtp(code, salt)
        assertEquals(64, hash.length)
        assertTrue(VerificationEngine.verifyOtpHash(code, salt, hash))
        assertTrue(VerificationEngine.verifyOtpHash("  $code  ", salt, hash))

        val wrongCode = if (code == "000000") "000001" else "000000"
        assertFalse(VerificationEngine.verifyOtpHash(wrongCode, salt, hash))
        assertFalse(VerificationEngine.verifyOtpHash(code, otherSalt, hash))
        assertFalse(VerificationEngine.verifyOtpHash("12345", salt, hash))
        assertFalse(VerificationEngine.verifyOtpHash(code, "", hash))
        assertFalse(VerificationEngine.verifyOtpHash(code, salt, ""))
    }

    @Test
    fun verificationEngine_sliderAlignmentAndMathChallengeBehaveCorrectly() {
        val fixedChallenge = SliderHumanChallenge(targetPercent = 50, tolerancePercent = 7)
        assertTrue(VerificationEngine.isSliderAligned(50f, fixedChallenge))
        assertTrue(VerificationEngine.isSliderAligned(43f, fixedChallenge))
        assertTrue(VerificationEngine.isSliderAligned(57f, fixedChallenge))
        assertFalse(VerificationEngine.isSliderAligned(42.9f, fixedChallenge))
        assertFalse(VerificationEngine.isSliderAligned(57.1f, fixedChallenge))

        repeat(20) {
            val slider = VerificationEngine.generateSliderChallenge()
            assertTrue(slider.targetPercent in 22..83)
            val math = VerificationEngine.generateMathChallenge()
            assertEquals(4, math.options.size)
            assertEquals(4, math.options.toSet().size)
            assertTrue(math.options.contains(math.expectedAnswer))
            assertTrue(math.prompt.startsWith("What is "))
        }
    }
}
