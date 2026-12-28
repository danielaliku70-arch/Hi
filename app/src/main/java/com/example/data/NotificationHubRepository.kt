package com.example.data

import android.content.Context
import android.os.Build
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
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
import java.security.SecureRandom

class NotificationHubRepository(
    val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val random = SecureRandom()

    fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to continue.")

    fun currentEmail(): String =
        auth.currentUser?.email ?: "unknown@user"

    fun isVerifiedBootstrapEmail(user: FirebaseUser? = auth.currentUser): Boolean {
        return user != null &&
            user.email.equals(SUPER_ADMIN_EMAIL, ignoreCase = true) &&
            user.isEmailVerified
    }

    private fun <T> Flow<T>.handleStreamError(path: String): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser != null) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
        throw error
    }

    // --- BOOTSTRAP & PROFILE ---
    suspend fun ensureUserBootstrap(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val email = user.email?.take(254)?.ifBlank { "unknown@example.com" } ?: "unknown@example.com"
        val displayName = user.displayName?.take(120)?.ifBlank { email.substringBefore("@") }
            ?: email.substringBefore("@")
        val bootstrapAdmin = isVerifiedBootstrapEmail(user)
        val deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(120).ifBlank { "Android Device" }

        val profileResult = runCatchingFirestore(OperationType.WRITE, "profiles/$uid") {
            val profileRef = db.collection("profiles").document(uid)
            val existing = profileRef.get().await()

            if (!existing.exists()) {
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "email" to email,
                    "displayName" to displayName,
                    "photoUrl" to user.photoUrl?.toString()?.take(500),
                    "role" to if (bootstrapAdmin) "super_admin" else "user",
                    "status" to "active",
                    "mfaRequired" to bootstrapAdmin,
                    "consentGranted" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "lastActiveAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                profileRef.set(payload).await()
            } else {
                profileRef.update(
                    mapOf(
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
        if (profileResult.isFailure) return Result.failure(profileResult.exceptionOrNull() ?: IllegalStateException("Profile bootstrap failed."))

        if (bootstrapAdmin) {
            runCatchingFirestore(OperationType.WRITE, "user_roles/$uid") {
                val roleRef = db.collection("user_roles").document(uid)
                if (!roleRef.get().await().exists()) {
                    roleRef.set(
                        mapOf(
                            "userId" to uid,
                            "email" to email,
                            "role" to "super_admin",
                            "assignedBy" to email,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
        }

        // Record active session using a userId-scoped list query so non-existent docs never trigger
        // existing().userId evaluation errors on Firestore rules.
        val sessionId = "android_${uid.take(12)}"
        runCatchingFirestore(OperationType.WRITE, "user_sessions/$sessionId") {
            val existingSessions = db.collection("user_sessions")
                .whereEqualTo("userId", uid)
                .get()
                .await()
            val sessionExists = existingSessions.documents.any { it.id == sessionId }
            val sessionRef = db.collection("user_sessions").document(sessionId)
            val platform = "Android ${Build.VERSION.RELEASE ?: "14"}".take(60)
            if (!sessionExists) {
                sessionRef.set(
                    mapOf(
                        "userId" to uid,
                        "deviceLabel" to deviceLabel,
                        "platform" to platform,
                        "status" to "active",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                sessionRef.update(
                    mapOf(
                        "status" to "active",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }

        // Log sign-in security event
        logSecurityEvent(
            eventType = if (bootstrapAdmin) "super_admin_login" else "user_login",
            severity = "info",
            detail = "Authenticated via Google Sign-In on $deviceLabel"
        )
        return Result.success(Unit)
    }

    fun observeMyProfile(uid: String): Flow<UserProfile?> =
        db.collection("profiles").document(uid)
            .snapshots()
            .map { snap -> snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .handleStreamError("profiles/$uid")

    fun observeMyRole(uid: String): Flow<UserRole?> =
        db.collection("user_roles").document(uid)
            .snapshots()
            .map { snap -> snap.toObject(UserRole::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .handleStreamError("user_roles/$uid")

    suspend fun updateMyProfile(displayName: String, mfaRequired: Boolean): Result<Unit> =
        runCatchingFirestore(OperationType.UPDATE, "profiles/${auth.currentUser?.uid}") {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(120)
            require(cleanName.isNotEmpty()) { "Display name cannot be empty." }
            db.collection("profiles").document(uid).update(
                mapOf(
                    "displayName" to cleanName,
                    "mfaRequired" to mfaRequired,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    // --- DEVICES ---
    fun observeMyDevices(uid: String): Flow<List<Device>> =
        db.collection("devices")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Device::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }
            .handleStreamError("devices")

    suspend fun registerCurrentDevice(
        deviceName: String,
        syncMode: String,
        sharingApproved: Boolean
    ): Result<String> = runCatchingFirestore(OperationType.CREATE, "devices") {
        val uid = requireUserId()
        val cleanName = deviceName.trim().take(100)
        require(cleanName.isNotEmpty()) { "Device name is required." }

        val limit = try {
            db.collection("platform_settings").document("global").get().await()
                .getLong("deviceLimitPerUser") ?: 5L
        } catch (_: Exception) {
            5L
        }.coerceIn(1L, 100L)
        val existingDevices = db.collection("devices")
            .whereEqualTo("userId", uid)
            .get()
            .await()
        val connectedCount = existingDevices.documents.count {
            it.getString("status") != "disconnected"
        }
        require(connectedCount < limit) {
            "Device limit reached ($connectedCount/$limit). Disconnect or remove a device before registering another."
        }

        val docRef = db.collection("devices").document()
        val model = Build.MODEL.orEmpty().take(100).ifBlank { "Android Device" }
        val manufacturer = Build.MANUFACTURER.orEmpty().take(100).ifBlank { "Unknown" }
        val androidVersion = "Android ${Build.VERSION.RELEASE ?: "14"}".take(40)
        val isDuplicateModel = existingDevices.documents.any {
            it.getString("status") != "disconnected" &&
                it.getString("model").equals(model, ignoreCase = true)
        }

        val payload = mapOf(
            "userId" to uid,
            "deviceName" to cleanName,
            "model" to model,
            "manufacturer" to manufacturer,
            "androidVersion" to androidVersion,
            "status" to "active",
            "syncMode" to syncMode.take(20),
            "permissionGranted" to true,
            "sharingApproved" to sharingApproved,
            "duplicateFlag" to isDuplicateModel,
            "lastSyncAt" to FieldValue.serverTimestamp(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        docRef.set(payload).await()

        // Create matching explicit consent record
        db.collection("notification_consents").document().set(
            mapOf(
                "userId" to uid,
                "deviceId" to docRef.id,
                "deviceName" to cleanName,
                "scope" to if (sharingApproved) "Share Sheet & Admin Review" else "Private Local Only",
                "consentStatus" to if (sharingApproved) "approved" else "revoked",
                "grantedByEmail" to currentEmail().take(254),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        logSecurityEvent("device_registered", "info", "Registered $cleanName ($model) in $syncMode mode.")
        docRef.id
    }

    suspend fun toggleDeviceSharing(device: Device, approved: Boolean): Result<Unit> =
        runCatchingFirestore(OperationType.UPDATE, "devices/${device.id}") {
            val uid = requireUserId()
            db.collection("devices").document(device.id).update(
                mapOf(
                    "sharingApproved" to approved,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Propagate revocation immediately to shared notifications for this device
            val notifSnap = db.collection("notifications")
                .whereEqualTo("userId", uid)
                .get()
                .await()
            val batch = db.batch()
            notifSnap.documents
                .filter { it.getString("deviceId") == device.id }
                .forEach { doc ->
                    batch.update(
                        doc.reference,
                        mapOf(
                            "sharedWithAdmin" to approved,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            batch.commit().await()

            db.collection("notification_consents").document().set(
                mapOf(
                    "userId" to uid,
                    "deviceId" to device.id,
                    "deviceName" to device.deviceName.take(100),
                    "scope" to if (approved) "Owner-Approved Admin Sharing" else "Admin Access Revoked",
                    "consentStatus" to if (approved) "approved" else "revoked",
                    "grantedByEmail" to currentEmail().take(254),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            logSecurityEvent(
                if (approved) "consent_granted" else "consent_revoked",
                if (approved) "info" else "warning",
                "${if (approved) "Granted" else "Revoked"} admin notification access for ${device.deviceName}."
            )
        }

    suspend fun syncDeviceHeartbeat(device: Device): Result<Unit> =
        runCatchingFirestore(OperationType.UPDATE, "devices/${device.id}") {
            db.collection("devices").document(device.id).update(
                mapOf(
                    "status" to "active",
                    "lastSyncAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logSecurityEvent("device_synced", "info", "Manual sync check completed for ${device.deviceName}.")
        }

    suspend fun disconnectDevice(device: Device): Result<Unit> =
        runCatchingFirestore(OperationType.UPDATE, "devices/${device.id}") {
            db.collection("devices").document(device.id).update(
                mapOf(
                    "status" to "disconnected",
                    "sharingApproved" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logSecurityEvent("device_disconnected", "warning", "Disconnected ${device.deviceName}.")
        }

    suspend fun deleteDevice(deviceId: String): Result<Unit> =
        runCatchingFirestore(OperationType.DELETE, "devices/$deviceId") {
            db.collection("devices").document(deviceId).delete().await()
        }

    // --- PAIRING ---
    fun observeMyPairings(uid: String): Flow<List<DevicePairing>> =
        db.collection("device_pairing")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(DevicePairing::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .handleStreamError("device_pairing")

    suspend fun createPairingCode(deviceLabel: String): Result<DevicePairing> =
        runCatchingFirestore(OperationType.CREATE, "device_pairing") {
            val uid = requireUserId()
            val label = deviceLabel.trim().take(100)
            require(label.isNotEmpty()) { "Enter a device label." }
            val code = (1..6).joinToString("") { "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"[random.nextInt(32)].toString() }
            val expiresAt = System.currentTimeMillis() + 10 * 60 * 1000L // 10 minutes
            val docRef = db.collection("device_pairing").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "code" to code,
                    "deviceLabel" to label,
                    "status" to "pending",
                    "expiresAtEpochMs" to expiresAt,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logSecurityEvent("pairing_code_generated", "info", "Generated expiring pairing code for $label.")
            DevicePairing(id = docRef.id, userId = uid, code = code, deviceLabel = label, status = "pending", expiresAtEpochMs = expiresAt)
        }

    suspend fun claimPairingCode(rawCode: String): Result<DevicePairing> =
        runCatchingFirestore(OperationType.UPDATE, "device_pairing") {
            val uid = requireUserId()
            val normalized = rawCode.trim().uppercase()
            require(normalized.length >= 4) { "Enter a valid pairing code." }
            val snap = db.collection("device_pairing")
                .whereEqualTo("userId", uid)
                .get()
                .await()
            val matchDoc = snap.documents.firstOrNull {
                it.getString("code").equals(normalized, ignoreCase = true)
            } ?: throw IllegalArgumentException("No pairing request found for code $normalized on your account.")

            val pairing = matchDoc.toObject(DevicePairing::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: throw IllegalStateException("Pairing record could not be read.")
            val expired = System.currentTimeMillis() > pairing.expiresAtEpochMs
            if (expired) {
                matchDoc.reference.update(
                    mapOf(
                        "status" to "expired",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                throw IllegalStateException("Pairing code $normalized has expired. Generate a new code.")
            }
            require(pairing.status == "pending") {
                "Pairing code $normalized is already ${pairing.status}."
            }
            matchDoc.reference.update(
                mapOf(
                    "status" to "approved",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logSecurityEvent("pairing_code_claimed", "info", "Verified and claimed pairing code for ${pairing.deviceLabel}.")
            pairing.copy(status = "approved")
        }

    // --- NOTIFICATIONS (Compliant Share Sheet / Manual / Local Ingestion) ---
    fun observeMyNotifications(uid: String): Flow<List<HubNotification>> =
        db.collection("notifications")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(HubNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .handleStreamError("notifications")

    suspend fun logNotification(
        deviceId: String,
        deviceName: String,
        sourceApp: String,
        title: String,
        content: String,
        sharedWithAdmin: Boolean
    ): Result<Unit> = runCatchingFirestore(OperationType.CREATE, "notifications") {
        val uid = requireUserId()
        val cleanTitle = title.trim().take(200)
        require(cleanTitle.isNotEmpty()) { "Title is required." }
        db.collection("notifications").document().set(
            mapOf(
                "userId" to uid,
                "deviceId" to deviceId.ifBlank { "this_device" }.take(128),
                "deviceName" to deviceName.ifBlank { Build.MODEL ?: "Android Device" }.take(100),
                "sourceApp" to sourceApp.ifBlank { "Android Share" }.take(80),
                "title" to cleanTitle,
                "content" to content.trim().take(2000),
                "syncStatus" to "synced",
                "sharedWithAdmin" to sharedWithAdmin,
                "deliveryStatus" to "delivered",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun updateNotificationSharing(notificationId: String, share: Boolean): Result<Unit> =
        runCatchingFirestore(OperationType.UPDATE, "notifications/$notificationId") {
            db.collection("notifications").document(notificationId).update(
                mapOf(
                    "sharedWithAdmin" to share,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun deleteNotification(notificationId: String): Result<Unit> =
        runCatchingFirestore(OperationType.DELETE, "notifications/$notificationId") {
            db.collection("notifications").document(notificationId).delete().await()
        }

    // --- CONSENTS ---
    fun observeMyConsents(uid: String): Flow<List<NotificationConsent>> =
        db.collection("notification_consents")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(NotificationConsent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .handleStreamError("notification_consents")

    suspend fun revokeConsent(consent: NotificationConsent): Result<Unit> =
        runCatchingFirestore(OperationType.UPDATE, "notification_consents/${consent.id}") {
            db.collection("notification_consents").document(consent.id).update(
                mapOf(
                    "consentStatus" to "revoked",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logSecurityEvent("consent_revoked", "warning", "Revoked consent record for ${consent.deviceName}.")
        }

    suspend fun revokeAllSharedNotifications(): Result<Int> =
        runCatchingFirestore(OperationType.UPDATE, "notifications") {
            val uid = requireUserId()
            val snap = db.collection("notifications")
                .whereEqualTo("userId", uid)
                .get()
                .await()
            val sharedDocs = snap.documents.filter { it.getBoolean("sharedWithAdmin") == true }
            if (sharedDocs.isNotEmpty()) {
                val batch = db.batch()
                sharedDocs.forEach { doc ->
                    batch.update(
                        doc.reference,
                        mapOf(
                            "sharedWithAdmin" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
                logSecurityEvent(
                    "bulk_consent_revoked",
                    "warning",
                    "Owner revoked admin sharing across ${sharedDocs.size} notification(s)."
                )
            }
            sharedDocs.size
        }

    // --- OAUTH / GMAIL ---
    fun observeMyOAuthConnections(uid: String): Flow<List<OAuthConnection>> =
        db.collection("oauth_connections")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(OAuthConnection::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }
            .handleStreamError("oauth_connections")

    suspend fun registerGoogleConnection(email: String, scopes: String): Result<Unit> =
        runCatchingFirestore(OperationType.WRITE, "oauth_connections") {
            val uid = requireUserId()
            val id = "google_${uid.take(18)}"
            db.collection("oauth_connections").document(id).set(
                mapOf(
                    "userId" to uid,
                    "provider" to "Google",
                    "accountEmail" to email.take(254),
                    "status" to "connected",
                    "grantedScopes" to scopes.take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logSecurityEvent("oauth_connected", "info", "Connected Google identity ($email) with minimal scopes.")
        }

    suspend fun revokeOAuthConnection(connectionId: String): Result<Unit> =
        runCatchingFirestore(OperationType.UPDATE, "oauth_connections/$connectionId") {
            db.collection("oauth_connections").document(connectionId).update(
                mapOf(
                    "status" to "revoked",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logSecurityEvent("oauth_revoked", "warning", "Revoked OAuth connection metadata ($connectionId).")
        }

    // --- INTEGRATIONS ---
    fun observeMyIntegrations(uid: String): Flow<List<ConnectedIntegration>> =
        db.collection("connected_integrations")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(ConnectedIntegration::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .handleStreamError("connected_integrations")

    suspend fun saveIntegration(name: String, type: String, endpointUrl: String): Result<Unit> =
        runCatchingFirestore(OperationType.CREATE, "connected_integrations") {
            val uid = requireUserId()
            val cleanName = name.trim().take(100)
            require(cleanName.isNotEmpty()) { "Integration name is required." }
            val validatedUrl = ResendProxyClient.validateHttpsUrl(endpointUrl).getOrThrow()
            db.collection("connected_integrations").document().set(
                mapOf(
                    "userId" to uid,
                    "name" to cleanName,
                    "integrationType" to type,
                    "status" to "connected",
                    "endpointUrl" to validatedUrl.take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun deleteIntegration(id: String): Result<Unit> =
        runCatchingFirestore(OperationType.DELETE, "connected_integrations/$id") {
            db.collection("connected_integrations").document(id).delete().await()
        }

    // --- SESSIONS & SECURITY LOGS ---
    fun observeMySessions(uid: String): Flow<List<UserSession>> =
        db.collection("user_sessions")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(UserSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }
            .handleStreamError("user_sessions")

    suspend fun revokeSession(sessionId: String): Result<Unit> =
        runCatchingFirestore(OperationType.UPDATE, "user_sessions/$sessionId") {
            db.collection("user_sessions").document(sessionId).update(
                mapOf(
                    "status" to "revoked",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logSecurityEvent("session_revoked", "warning", "Revoked session $sessionId.")
        }

    fun observeMySecurityLogs(uid: String): Flow<List<SecurityLog>> =
        db.collection("security_logs")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(SecurityLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .handleStreamError("security_logs")

    suspend fun logSecurityEvent(eventType: String, severity: String, detail: String): Result<Unit> =
        runCatchingFirestore(OperationType.CREATE, "security_logs") {
            val uid = requireUserId()
            db.collection("security_logs").document().set(
                mapOf(
                    "userId" to uid,
                    "actorEmail" to currentEmail().take(254),
                    "eventType" to eventType.take(80),
                    "severity" to severity.take(20),
                    "detail" to detail.take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    fun observePlatformSettings(): Flow<PlatformSetting?> =
        db.collection("platform_settings").document("global")
            .snapshots()
            .map { snap -> snap.toObject(PlatformSetting::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .handleStreamError("platform_settings/global")

    suspend fun deleteAllMyUserData(): Result<Unit> =
        runCatchingFirestore(OperationType.DELETE, "user_data_export") {
            val uid = requireUserId()
            val collections = listOf("notifications", "devices", "device_pairing", "notification_consents", "oauth_connections", "connected_integrations")
            for (col in collections) {
                val snap = db.collection(col).whereEqualTo("userId", uid).get().await()
                val batch = db.batch()
                snap.documents.forEach { batch.delete(it.reference) }
                if (!snap.isEmpty) batch.commit().await()
            }
            logSecurityEvent("user_data_erased", "warning", "Owner erased personal devices, notifications, and consents.")
        }

    internal suspend fun <T> runCatchingFirestore(
        op: OperationType,
        path: String,
        block: suspend () -> T
    ): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, op, path)
        Result.failure(e)
    }
}
