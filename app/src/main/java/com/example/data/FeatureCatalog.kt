package com.example.data

import com.example.ui.AdminTab

enum class FeatureStatus(val label: String) {
    LIVE("Live"),
    EXTERNAL_API("External Setup"),
    COMPLIANT_ALT("Policy Alternative")
}

data class PlatformFeatureItem(
    val number: Int,
    val category: String,
    val title: String,
    val status: FeatureStatus,
    val targetTab: AdminTab
)

object FeatureCatalog {
    val all: List<PlatformFeatureItem> = listOf(
        // Account & User Management (1-10)
        PlatformFeatureItem(1, "Users", "View all registered users", FeatureStatus.LIVE, AdminTab.USERS),
        PlatformFeatureItem(2, "Users", "Create user accounts (via Google Sign-In)", FeatureStatus.LIVE, AdminTab.USERS),
        PlatformFeatureItem(3, "Users", "Edit user profiles", FeatureStatus.LIVE, AdminTab.USERS),
        PlatformFeatureItem(4, "Users", "Suspend user accounts", FeatureStatus.LIVE, AdminTab.USERS),
        PlatformFeatureItem(5, "Users", "Reactivate suspended accounts", FeatureStatus.LIVE, AdminTab.USERS),
        PlatformFeatureItem(6, "Users", "Delete accounts with super_admin safeguard", FeatureStatus.LIVE, AdminTab.USERS),
        PlatformFeatureItem(7, "Users", "Search users by email", FeatureStatus.LIVE, AdminTab.USERS),
        PlatformFeatureItem(8, "Users", "Filter users by status & registration", FeatureStatus.LIVE, AdminTab.USERS),
        PlatformFeatureItem(9, "Users", "View user registration history", FeatureStatus.LIVE, AdminTab.USERS),
        PlatformFeatureItem(10, "Users", "View individual user activity", FeatureStatus.LIVE, AdminTab.SECURITY),

        // Device Management (11-25)
        PlatformFeatureItem(11, "Devices", "View all connected devices", FeatureStatus.LIVE, AdminTab.DEVICES),
        PlatformFeatureItem(12, "Devices", "View active devices", FeatureStatus.LIVE, AdminTab.DEVICES),
        PlatformFeatureItem(13, "Devices", "View offline devices", FeatureStatus.LIVE, AdminTab.DEVICES),
        PlatformFeatureItem(14, "Devices", "Register devices", FeatureStatus.LIVE, AdminTab.DEVICES),
        PlatformFeatureItem(15, "Devices", "Review device pairing requests", FeatureStatus.LIVE, AdminTab.DEVICES),
        PlatformFeatureItem(16, "Devices", "Approve device pairing", FeatureStatus.LIVE, AdminTab.DEVICES),
        PlatformFeatureItem(17, "Devices", "Reject device pairing", FeatureStatus.LIVE, AdminTab.DEVICES),
        PlatformFeatureItem(18, "Devices", "Disconnect devices", FeatureStatus.LIVE, AdminTab.DEVICES),
        PlatformFeatureItem(19, "Devices", "View device models", FeatureStatus.LIVE, AdminTab.DEVICES),
        PlatformFeatureItem(20, "Devices", "View Android versions", FeatureStatus.LIVE, AdminTab.DEVICES),
        PlatformFeatureItem(21, "Devices", "View last synchronisation times", FeatureStatus.LIVE, AdminTab.DEVICES),
        PlatformFeatureItem(22, "Devices", "View device permission status", FeatureStatus.LIVE, AdminTab.DEVICES),
        PlatformFeatureItem(23, "Devices", "View device connection history", FeatureStatus.LIVE, AdminTab.SECURITY),
        PlatformFeatureItem(24, "Devices", "Set device connection limits", FeatureStatus.LIVE, AdminTab.SETTINGS),
        PlatformFeatureItem(25, "Devices", "Detect duplicate device registrations", FeatureStatus.LIVE, AdminTab.DEVICES),

        // Notification Management (26-40)
        PlatformFeatureItem(26, "Notifications", "View authorised shared notifications", FeatureStatus.LIVE, AdminTab.NOTIFICATIONS),
        PlatformFeatureItem(27, "Notifications", "Search notification history", FeatureStatus.LIVE, AdminTab.NOTIFICATIONS),
        PlatformFeatureItem(28, "Notifications", "Filter notifications by application", FeatureStatus.LIVE, AdminTab.NOTIFICATIONS),
        PlatformFeatureItem(29, "Notifications", "Filter notifications by device", FeatureStatus.LIVE, AdminTab.NOTIFICATIONS),
        PlatformFeatureItem(30, "Notifications", "Filter notifications by date window", FeatureStatus.LIVE, AdminTab.NOTIFICATIONS),
        PlatformFeatureItem(31, "Notifications", "View notification source", FeatureStatus.LIVE, AdminTab.NOTIFICATIONS),
        PlatformFeatureItem(32, "Notifications", "View notification delivery status", FeatureStatus.LIVE, AdminTab.NOTIFICATIONS),
        PlatformFeatureItem(33, "Notifications", "Monitor synchronisation activity", FeatureStatus.COMPLIANT_ALT, AdminTab.NOTIFICATIONS),
        PlatformFeatureItem(34, "Notifications", "View notification processing errors", FeatureStatus.LIVE, AdminTab.NOTIFICATIONS),
        PlatformFeatureItem(35, "Notifications", "View notification statistics", FeatureStatus.LIVE, AdminTab.ANALYTICS),
        PlatformFeatureItem(36, "Notifications", "Configure notification retention", FeatureStatus.LIVE, AdminTab.SETTINGS),
        PlatformFeatureItem(37, "Notifications", "Delete records per retention policy", FeatureStatus.LIVE, AdminTab.NOTIFICATIONS),
        PlatformFeatureItem(38, "Notifications", "Export authorised notification records (CSV)", FeatureStatus.LIVE, AdminTab.NOTIFICATIONS),
        PlatformFeatureItem(39, "Notifications", "View notification-sharing consent", FeatureStatus.LIVE, AdminTab.PERMISSIONS),
        PlatformFeatureItem(40, "Notifications", "Immediately revoke admin access on withdrawal", FeatureStatus.LIVE, AdminTab.PERMISSIONS),

        // Email Management (41-60)
        PlatformFeatureItem(41, "Email", "Configure Resend HTTPS proxy endpoint", FeatureStatus.EXTERNAL_API, AdminTab.RESEND_API),
        PlatformFeatureItem(42, "Email", "Test Resend proxy connectivity", FeatureStatus.LIVE, AdminTab.RESEND_API),
        PlatformFeatureItem(43, "Email", "View API connection status", FeatureStatus.LIVE, AdminTab.RESEND_API),
        PlatformFeatureItem(44, "Email", "Manage verified sender domains", FeatureStatus.LIVE, AdminTab.RESEND_API),
        PlatformFeatureItem(45, "Email", "Manage authorised sender identities", FeatureStatus.LIVE, AdminTab.RESEND_API),
        PlatformFeatureItem(46, "Email", "Compose custom emails", FeatureStatus.LIVE, AdminTab.EMAIL_CENTER),
        PlatformFeatureItem(47, "Email", "Send emails via verified proxy", FeatureStatus.EXTERNAL_API, AdminTab.EMAIL_CENTER),
        PlatformFeatureItem(48, "Email", "Set authorised sender display names", FeatureStatus.LIVE, AdminTab.EMAIL_CENTER),
        PlatformFeatureItem(49, "Email", "Configure email subjects", FeatureStatus.LIVE, AdminTab.EMAIL_CENTER),
        PlatformFeatureItem(50, "Email", "Create reusable email templates", FeatureStatus.LIVE, AdminTab.EMAIL_CENTER),
        PlatformFeatureItem(51, "Email", "Save email drafts", FeatureStatus.LIVE, AdminTab.EMAIL_CENTER),
        PlatformFeatureItem(52, "Email", "View sent email history", FeatureStatus.LIVE, AdminTab.EMAIL_CENTER),
        PlatformFeatureItem(53, "Email", "View delivered email records", FeatureStatus.LIVE, AdminTab.EMAIL_CENTER),
        PlatformFeatureItem(54, "Email", "View failed email records", FeatureStatus.LIVE, AdminTab.EMAIL_CENTER),
        PlatformFeatureItem(55, "Email", "View bounced emails", FeatureStatus.LIVE, AdminTab.EMAIL_CENTER),
        PlatformFeatureItem(56, "Email", "View email delivery events", FeatureStatus.LIVE, AdminTab.EMAIL_CENTER),
        PlatformFeatureItem(57, "Email", "View email sending statistics", FeatureStatus.LIVE, AdminTab.ANALYTICS),
        PlatformFeatureItem(58, "Email", "Set email sending limits", FeatureStatus.LIVE, AdminTab.RESEND_API),
        PlatformFeatureItem(59, "Email", "Configure email notifications", FeatureStatus.LIVE, AdminTab.SETTINGS),
        PlatformFeatureItem(60, "Email", "Export email activity reports (CSV)", FeatureStatus.LIVE, AdminTab.EMAIL_CENTER),

        // Gmail & Integrations (61-70)
        PlatformFeatureItem(61, "Integrations", "Configure Google OAuth identity", FeatureStatus.LIVE, AdminTab.INTEGRATIONS),
        PlatformFeatureItem(62, "Integrations", "Connect Gmail accounts (server scope)", FeatureStatus.EXTERNAL_API, AdminTab.INTEGRATIONS),
        PlatformFeatureItem(63, "Integrations", "Disconnect Google/Gmail connections", FeatureStatus.LIVE, AdminTab.INTEGRATIONS),
        PlatformFeatureItem(64, "Integrations", "View connected account status", FeatureStatus.LIVE, AdminTab.INTEGRATIONS),
        PlatformFeatureItem(65, "Integrations", "Manage minimal Google OAuth scopes", FeatureStatus.LIVE, AdminTab.INTEGRATIONS),
        PlatformFeatureItem(66, "Integrations", "Revoke OAuth connection records", FeatureStatus.LIVE, AdminTab.INTEGRATIONS),
        PlatformFeatureItem(67, "Integrations", "Manage supported integrations", FeatureStatus.LIVE, AdminTab.INTEGRATIONS),
        PlatformFeatureItem(68, "Integrations", "View integration connection status", FeatureStatus.LIVE, AdminTab.INTEGRATIONS),
        PlatformFeatureItem(69, "Integrations", "Configure & ping HTTPS webhooks", FeatureStatus.LIVE, AdminTab.INTEGRATIONS),
        PlatformFeatureItem(70, "Integrations", "View integration errors", FeatureStatus.LIVE, AdminTab.INTEGRATIONS),

        // Permissions & Security (71-90)
        PlatformFeatureItem(71, "Security", "View pending admin-sharing requests", FeatureStatus.LIVE, AdminTab.PERMISSIONS),
        PlatformFeatureItem(72, "Security", "Approve explicit sharing requests", FeatureStatus.LIVE, AdminTab.PERMISSIONS),
        PlatformFeatureItem(73, "Security", "Reject sharing requests", FeatureStatus.LIVE, AdminTab.PERMISSIONS),
        PlatformFeatureItem(74, "Security", "View consent records", FeatureStatus.LIVE, AdminTab.PERMISSIONS),
        PlatformFeatureItem(75, "Security", "View consent timestamps", FeatureStatus.LIVE, AdminTab.PERMISSIONS),
        PlatformFeatureItem(76, "Security", "View revoked permissions", FeatureStatus.LIVE, AdminTab.PERMISSIONS),
        PlatformFeatureItem(77, "Security", "Manage role-based access (RBAC)", FeatureStatus.LIVE, AdminTab.USERS),
        PlatformFeatureItem(78, "Security", "Configure MFA policy requirements", FeatureStatus.LIVE, AdminTab.SETTINGS),
        PlatformFeatureItem(79, "Security", "View login history", FeatureStatus.LIVE, AdminTab.SECURITY),
        PlatformFeatureItem(80, "Security", "Track failed login / error events", FeatureStatus.LIVE, AdminTab.SECURITY),
        PlatformFeatureItem(81, "Security", "Manage active sessions", FeatureStatus.LIVE, AdminTab.SECURITY),
        PlatformFeatureItem(82, "Security", "Revoke user sessions", FeatureStatus.LIVE, AdminTab.SECURITY),
        PlatformFeatureItem(83, "Security", "Configure password policies", FeatureStatus.LIVE, AdminTab.SETTINGS),
        PlatformFeatureItem(84, "Security", "View security audit logs", FeatureStatus.LIVE, AdminTab.SECURITY),
        PlatformFeatureItem(85, "Security", "Configure rate limits", FeatureStatus.LIVE, AdminTab.SETTINGS),
        PlatformFeatureItem(86, "Security", "Monitor suspicious access severity", FeatureStatus.LIVE, AdminTab.SECURITY),
        PlatformFeatureItem(87, "Security", "Configure data retention", FeatureStatus.LIVE, AdminTab.SETTINGS),
        PlatformFeatureItem(88, "Security", "Manage privacy settings & erasure", FeatureStatus.LIVE, AdminTab.SETTINGS),
        PlatformFeatureItem(89, "Security", "Configure security alert notifications", FeatureStatus.LIVE, AdminTab.SETTINGS),
        PlatformFeatureItem(90, "Security", "View immutable admin audit history", FeatureStatus.LIVE, AdminTab.AUDIT_LOGS),

        // Platform Management & Analytics (91-100)
        PlatformFeatureItem(91, "Platform", "View total platform users", FeatureStatus.LIVE, AdminTab.OVERVIEW),
        PlatformFeatureItem(92, "Platform", "View active account metrics", FeatureStatus.LIVE, AdminTab.ANALYTICS),
        PlatformFeatureItem(93, "Platform", "View engagement / monthly activity", FeatureStatus.LIVE, AdminTab.ANALYTICS),
        PlatformFeatureItem(94, "Platform", "View total registered devices", FeatureStatus.LIVE, AdminTab.OVERVIEW),
        PlatformFeatureItem(95, "Platform", "View notification statistics", FeatureStatus.LIVE, AdminTab.ANALYTICS),
        PlatformFeatureItem(96, "Platform", "View email usage statistics", FeatureStatus.LIVE, AdminTab.ANALYTICS),
        PlatformFeatureItem(97, "Platform", "Generate & export platform reports", FeatureStatus.LIVE, AdminTab.ANALYTICS),
        PlatformFeatureItem(98, "Platform", "Configure system maintenance mode", FeatureStatus.LIVE, AdminTab.SETTINGS),
        PlatformFeatureItem(99, "Platform", "Manage platform-wide settings", FeatureStatus.LIVE, AdminTab.SETTINGS),
        PlatformFeatureItem(100, "Platform", "View platform health & service status", FeatureStatus.LIVE, AdminTab.OVERVIEW)
    )
}
