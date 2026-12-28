package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Privileged administrator repository.
 * Every read and write is strictly protected server-side by Firestore security rules (isAdmin/isSuperAdmin).
 */
class AdminRepository(
    private val db: FirebaseFirestore,
    private val hubRepo: NotificationHubRepository
) {
    private fun <T> Flow<T>.handleAdminError(path: String): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && Firebase.auth.currentUser != null) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
        throw error
    }

    fun observeAllProfiles(): Flow<List<UserProfile>> =
        db.collection("profiles").snapshots()
            .map { snap ->
                snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }.handleAdminError("profiles")

    fun observeAllDevices(): Flow<List<Device>> =
        db.collection("devices").snapshots()
            .map { snap ->
                snap.toObjects(Device::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }.handleAdminError("devices")

    fun observeAllPairings(): Flow<List<DevicePairing>> =
        db.collection("device_pairing").snapshots()
            .map { snap ->
                snap.toObjects(DevicePairing::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }.handleAdminError("device_pairing")

    /**
     * Strictly aligns with Firestore rule: resource.data.sharedWithAdmin == true && isAdmin().
     * Revoking consent immediately excludes records from this stream.
     */
    fun observeSharedNotifications(): Flow<List<HubNotification>> =
        db.collection("notifications")
            .whereEqualTo("sharedWithAdmin", true)
            .snapshots()
            .map { snap ->
                snap.toObjects(HubNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }.handleAdminError("notifications")

    fun observeAllConsents(): Flow<List<NotificationConsent>> =
        db.collection("notification_consents").snapshots()
            .map { snap ->
                snap.toObjects(NotificationConsent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }.handleAdminError("notification_consents")

    fun observeEmailLogs(): Flow<List<EmailLog>> =
        db.collection("email_logs").snapshots()
            .map { snap ->
                snap.toObjects(EmailLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }.handleAdminError("email_logs")

    fun observeEmailTemplates(): Flow<List<EmailTemplate>> =
        db.collection("email_templates").snapshots()
            .map { snap ->
                snap.toObjects(EmailTemplate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }.handleAdminError("email_templates")

    fun observeResendSettings(): Flow<ResendSetting?> =
        db.collection("resend_settings").document("primary").snapshots()
            .map { snap -> snap.toObject(ResendSetting::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .handleAdminError("resend_settings/primary")

    fun observeAllSecurityLogs(): Flow<List<SecurityLog>> =
        db.collection("security_logs").snapshots()
            .map { snap ->
                snap.toObjects(SecurityLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }.handleAdminError("security_logs")

    fun observeAuditLogs(): Flow<List<AdminAuditLog>> =
        db.collection("admin_audit_logs").snapshots()
            .map { snap ->
                snap.toObjects(AdminAuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }.handleAdminError("admin_audit_logs")

    fun observeAllSessions(): Flow<List<UserSession>> =
        db.collection("user_sessions").snapshots()
            .map { snap ->
                snap.toObjects(UserSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }.handleAdminError("user_sessions")

    fun observeAllIntegrations(): Flow<List<ConnectedIntegration>> =
        db.collection("connected_integrations").snapshots()
            .map { snap ->
                snap.toObjects(ConnectedIntegration::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.handleAdminError("connected_integrations")

    // --- ADMIN ACTIONS ---
    suspend fun logAdminAction(action: String, targetType: String, targetId: String, detail: String): Result<Unit> =
        hubRepo.runCatchingFirestore(OperationType.CREATE, "admin_audit_logs") {
            val uid = hubRepo.requireUserId()
            db.collection("admin_audit_logs").document().set(
                mapOf(
                    "actorUid" to uid,
                    "actorEmail" to hubRepo.currentEmail().take(254),
                    "action" to action.take(80),
                    "targetType" to targetType.take(60),
                    "targetId" to targetId.take(128),
                    "detail" to detail.take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun setUserStatus(profile: UserProfile, status: String): Result<Unit> =
        hubRepo.runCatchingFirestore(OperationType.UPDATE, "profiles/${profile.id}") {
            require(profile.role != "super_admin") { "Super Administrator account is protected." }
            db.collection("profiles").document(profile.id).update(
                mapOf(
                    "status" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAdminAction("user_status_$status", "profile", profile.id, "Set ${profile.email} to $status")
        }

    suspend fun updateUserProfileAdmin(profile: UserProfile, displayName: String): Result<Unit> =
        hubRepo.runCatchingFirestore(OperationType.UPDATE, "profiles/${profile.id}") {
            require(profile.role != "super_admin") { "Super Administrator account is protected." }
            val cleanName = displayName.trim().take(120)
            require(cleanName.isNotEmpty()) { "Display name cannot be empty." }
            db.collection("profiles").document(profile.id).update(
                mapOf(
                    "displayName" to cleanName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAdminAction("profile_edited", "profile", profile.id, "Renamed ${profile.email} to $cleanName")
        }

    suspend fun deleteUserProfileAdmin(profile: UserProfile): Result<Unit> =
        hubRepo.runCatchingFirestore(OperationType.DELETE, "profiles/${profile.id}") {
            require(profile.role != "super_admin") { "Super Administrator account cannot be deleted." }
            db.collection("profiles").document(profile.id).delete().await()
            logAdminAction("profile_deleted", "profile", profile.id, "Deleted profile record for ${profile.email}")
        }

    suspend fun updateUserRole(profile: UserProfile, newRole: String): Result<Unit> =
        hubRepo.runCatchingFirestore(OperationType.WRITE, "user_roles/${profile.id}") {
            require(profile.role != "super_admin") { "Super Administrator role cannot be modified." }
            require(newRole in listOf("user", "admin")) { "Only user or admin role may be assigned." }
            val roleRef = db.collection("user_roles").document(profile.id)
            if (roleRef.get().await().exists()) {
                roleRef.update(
                    mapOf(
                        "role" to newRole,
                        "assignedBy" to hubRepo.currentEmail().take(254),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                roleRef.set(
                    mapOf(
                        "userId" to profile.userId,
                        "email" to profile.email,
                        "role" to newRole,
                        "assignedBy" to hubRepo.currentEmail().take(254),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            db.collection("profiles").document(profile.id).update(
                mapOf(
                    "role" to newRole,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAdminAction("role_assigned", "user_role", profile.id, "Assigned $newRole to ${profile.email}")
        }

    suspend fun updatePairingStatus(pairing: DevicePairing, status: String): Result<Unit> =
        hubRepo.runCatchingFirestore(OperationType.UPDATE, "device_pairing/${pairing.id}") {
            db.collection("device_pairing").document(pairing.id).update(
                mapOf(
                    "status" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAdminAction("pairing_$status", "device_pairing", pairing.id, "${pairing.deviceLabel} ($status)")
        }

    suspend fun updateDeviceStatusAdmin(device: Device, status: String): Result<Unit> =
        hubRepo.runCatchingFirestore(OperationType.UPDATE, "devices/${device.id}") {
            db.collection("devices").document(device.id).update(
                mapOf(
                    "status" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAdminAction("device_$status", "device", device.id, "${device.deviceName} set to $status")
        }

    suspend fun updateConsentAdmin(consent: NotificationConsent, status: String): Result<Unit> =
        hubRepo.runCatchingFirestore(OperationType.UPDATE, "notification_consents/${consent.id}") {
            db.collection("notification_consents").document(consent.id).update(
                mapOf(
                    "consentStatus" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAdminAction("consent_$status", "consent", consent.id, "${consent.deviceName} consent $status")
        }

    suspend fun saveEmailLog(
        senderName: String,
        senderEmail: String,
        recipientEmail: String,
        subject: String,
        body: String,
        status: String,
        errorDetail: String? = null
    ): Result<Unit> = hubRepo.runCatchingFirestore(OperationType.CREATE, "email_logs") {
        val uid = hubRepo.requireUserId()
        val payload = mutableMapOf<String, Any?>(
            "userId" to uid,
            "senderName" to senderName.trim().take(100),
            "senderEmail" to senderEmail.trim().take(254),
            "recipientEmail" to recipientEmail.trim().take(254),
            "subject" to subject.trim().take(200),
            "body" to body.trim().take(10000),
            "status" to status,
            "errorDetail" to errorDetail?.take(500),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>
        db.collection("email_logs").document().set(payload).await()
        logAdminAction("email_$status", "email_log", recipientEmail.take(60), "Subject: ${subject.take(80)}")
    }

    suspend fun saveEmailTemplate(name: String, subject: String, body: String, category: String): Result<Unit> =
        hubRepo.runCatchingFirestore(OperationType.CREATE, "email_templates") {
            val uid = hubRepo.requireUserId()
            db.collection("email_templates").document().set(
                mapOf(
                    "userId" to uid,
                    "name" to name.trim().take(100),
                    "subject" to subject.trim().take(200),
                    "body" to body.trim().take(10000),
                    "category" to category.trim().take(60),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAdminAction("template_created", "email_template", name.take(60), "Saved reusable template.")
        }

    suspend fun updateEmailLogStatus(logId: String, status: String, errorDetail: String? = null): Result<Unit> =
        hubRepo.runCatchingFirestore(OperationType.UPDATE, "email_logs/$logId") {
            require(status in listOf("draft", "queued", "sent", "delivered", "failed", "bounced")) {
                "Invalid email status."
            }
            val updates = mutableMapOf<String, Any>(
                "status" to status,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (errorDetail != null) {
                updates["errorDetail"] = errorDetail.take(500)
            }
            db.collection("email_logs").document(logId).update(updates).await()
            logAdminAction("email_status_$status", "email_log", logId, "Updated email status to $status")
        }

    suspend fun updateEmailTemplate(id: String, name: String, subject: String, body: String, category: String): Result<Unit> =
        hubRepo.runCatchingFirestore(OperationType.UPDATE, "email_templates/$id") {
            val cleanName = name.trim().take(100)
            require(cleanName.isNotEmpty()) { "Template name is required." }
            db.collection("email_templates").document(id).update(
                mapOf(
                    "name" to cleanName,
                    "subject" to subject.trim().take(200),
                    "body" to body.trim().take(10000),
                    "category" to category.trim().take(60),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAdminAction("template_updated", "email_template", id, "Updated template $cleanName.")
        }

    suspend fun deleteEmailTemplate(id: String): Result<Unit> =
        hubRepo.runCatchingFirestore(OperationType.DELETE, "email_templates/$id") {
            db.collection("email_templates").document(id).delete().await()
            logAdminAction("template_deleted", "email_template", id, "Deleted reusable email template.")
        }

    suspend fun saveResendSettings(
        proxyUrl: String,
        verifiedDomain: String,
        senderIdentities: List<String>,
        dailyLimit: Long,
        connectionStatus: String
    ): Result<Unit> = hubRepo.runCatchingFirestore(OperationType.WRITE, "resend_settings/primary") {
        val ref = db.collection("resend_settings").document("primary")
        val existing = ref.get().await()
        val cleanSenders = senderIdentities.map { it.trim() }.filter { it.isNotBlank() }.take(20)
        if (!existing.exists()) {
            ref.set(
                mapOf(
                    "proxyUrl" to proxyUrl.trim().take(500),
                    "verifiedDomain" to verifiedDomain.trim().take(200),
                    "senderIdentities" to cleanSenders,
                    "dailyLimit" to dailyLimit.coerceIn(1L, 100000L),
                    "connectionStatus" to connectionStatus,
                    "updatedBy" to hubRepo.currentEmail().take(254),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            ref.update(
                mapOf(
                    "proxyUrl" to proxyUrl.trim().take(500),
                    "verifiedDomain" to verifiedDomain.trim().take(200),
                    "senderIdentities" to cleanSenders,
                    "dailyLimit" to dailyLimit.coerceIn(1L, 100000L),
                    "connectionStatus" to connectionStatus,
                    "updatedBy" to hubRepo.currentEmail().take(254),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        logAdminAction("resend_config_updated", "resend_settings", "primary", "Status: $connectionStatus")
    }

    suspend fun savePlatformSettings(settings: PlatformSetting): Result<Unit> =
        hubRepo.runCatchingFirestore(OperationType.WRITE, "platform_settings/global") {
            val ref = db.collection("platform_settings").document("global")
            val existing = ref.get().await()
            val common = mapOf(
                "maintenanceMode" to settings.maintenanceMode,
                "mfaPolicyEnabled" to settings.mfaPolicyEnabled,
                "retentionDays" to settings.retentionDays.coerceIn(1L, 3650L),
                "deviceLimitPerUser" to settings.deviceLimitPerUser.coerceIn(1L, 100L),
                "rateLimitPerMinute" to settings.rateLimitPerMinute.coerceIn(1L, 10000L),
                "passwordPolicyMinLength" to settings.passwordPolicyMinLength.coerceIn(8L, 128L),
                "securityAlertsEnabled" to settings.securityAlertsEnabled,
                "updatedBy" to hubRepo.currentEmail().take(254),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!existing.exists()) {
                ref.set(common + ("createdAt" to FieldValue.serverTimestamp())).await()
            } else {
                ref.update(common).await()
            }
            logAdminAction("platform_settings_updated", "platform_settings", "global", "Updated platform policy controls.")
        }

    suspend fun deleteEmailLog(logId: String): Result<Unit> =
        hubRepo.runCatchingFirestore(OperationType.DELETE, "email_logs/$logId") {
            db.collection("email_logs").document(logId).delete().await()
            logAdminAction("email_log_deleted", "email_log", logId, "Removed email record.")
        }

    /**
     * Deletes authorized shared notification records older than the configured retention period.
     * Strictly filters sharedWithAdmin == true to stay aligned with Firestore security rules.
     */
    suspend fun purgeExpiredSharedNotifications(retentionDays: Long): Result<Int> =
        hubRepo.runCatchingFirestore(OperationType.DELETE, "notifications") {
            val cutoffSeconds = (System.currentTimeMillis() / 1000L) - (retentionDays.coerceAtLeast(1L) * 86400L)
            val snap = db.collection("notifications")
                .whereEqualTo("sharedWithAdmin", true)
                .get()
                .await()
            val expired = snap.documents.filter { doc ->
                val created = doc.getTimestamp("createdAt")?.seconds ?: Long.MAX_VALUE
                created < cutoffSeconds
            }
            if (expired.isNotEmpty()) {
                val batch = db.batch()
                expired.forEach { batch.delete(it.reference) }
                batch.commit().await()
                logAdminAction(
                    "retention_purge",
                    "notifications",
                    "bulk",
                    "Purged ${expired.size} shared records older than $retentionDays days."
                )
            }
            expired.size
        }
}

