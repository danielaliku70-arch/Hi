package com.example.ui

import android.content.Context
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

enum class HubWorkspace { USER, ADMIN }

enum class UserTab(val label: String) {
    DASHBOARD("Dashboard"),
    DEVICES("My Devices"),
    NOTIFICATIONS("Alerts"),
    GMAIL("Gmail"),
    PERMISSIONS("Consent"),
    ACTIVITY("Activity"),
    SETTINGS("Settings")
}

enum class AdminTab(val label: String) {
    OVERVIEW("Overview"),
    USERS("Users"),
    DEVICES("Devices"),
    NOTIFICATIONS("Alerts"),
    EMAIL_CENTER("Email"),
    RESEND_API("Resend"),
    INTEGRATIONS("Gmail & Hooks"),
    PERMISSIONS("Permissions"),
    ANALYTICS("Analytics"),
    SECURITY("Security"),
    AUDIT_LOGS("Audit"),
    SETTINGS("Settings")
}

class HubViewModel(
    val hubRepo: NotificationHubRepository,
    val adminRepo: AdminRepository,
    val currentUserId: String
) : ViewModel() {

    private val _workspace = MutableStateFlow(HubWorkspace.USER)
    val workspace: StateFlow<HubWorkspace> = _workspace.asStateFlow()

    private val _userTab = MutableStateFlow(UserTab.DASHBOARD)
    val userTab: StateFlow<UserTab> = _userTab.asStateFlow()

    private val _adminTab = MutableStateFlow(AdminTab.OVERVIEW)
    val adminTab: StateFlow<AdminTab> = _adminTab.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _isBannerError = MutableStateFlow(false)
    val isBannerError: StateFlow<Boolean> = _isBannerError.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _pendingSharedText = MutableStateFlow<String?>(null)
    val pendingSharedText: StateFlow<String?> = _pendingSharedText.asStateFlow()

    private val _isSessionVerified = MutableStateFlow(false)
    val isSessionVerified: StateFlow<Boolean> = _isSessionVerified.asStateFlow()

    // Core user streams
    val myProfile: StateFlow<UserProfile?> = hubRepo.observeMyProfile(currentUserId)
        .safeState(null)
    val myRole: StateFlow<UserRole?> = hubRepo.observeMyRole(currentUserId)
        .safeState(null)
    val myDevices: StateFlow<UiState<List<Device>>> = hubRepo.observeMyDevices(currentUserId)
        .toUiStateFlow()
    val myPairings: StateFlow<UiState<List<DevicePairing>>> = hubRepo.observeMyPairings(currentUserId)
        .toUiStateFlow()
    val myNotifications: StateFlow<UiState<List<HubNotification>>> = hubRepo.observeMyNotifications(currentUserId)
        .toUiStateFlow()
    val myConsents: StateFlow<UiState<List<NotificationConsent>>> = hubRepo.observeMyConsents(currentUserId)
        .toUiStateFlow()
    val myOAuth: StateFlow<List<OAuthConnection>> = hubRepo.observeMyOAuthConnections(currentUserId)
        .safeState(emptyList())
    val myIntegrations: StateFlow<List<ConnectedIntegration>> = hubRepo.observeMyIntegrations(currentUserId)
        .safeState(emptyList())
    val mySessions: StateFlow<List<UserSession>> = hubRepo.observeMySessions(currentUserId)
        .safeState(emptyList())
    val mySecurityLogs: StateFlow<List<SecurityLog>> = hubRepo.observeMySecurityLogs(currentUserId)
        .safeState(emptyList())
    val platformSettings: StateFlow<PlatformSetting?> = hubRepo.observePlatformSettings()
        .safeState(null)

    val isSuperAdmin: StateFlow<Boolean> = combine(myRole, myProfile) { role, profile ->
        hubRepo.isVerifiedBootstrapEmail() || role?.role == "super_admin" || profile?.role == "super_admin"
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), hubRepo.isVerifiedBootstrapEmail())

    val isAdmin: StateFlow<Boolean> = combine(myRole, myProfile) { role, profile ->
        hubRepo.isVerifiedBootstrapEmail() ||
            role?.role in listOf("admin", "super_admin") ||
            profile?.role in listOf("admin", "super_admin")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), hubRepo.isVerifiedBootstrapEmail())

    // Admin streams (ONLY collected when verified admin!)
    private fun <T> adminFlow(source: () -> Flow<List<T>>): StateFlow<UiState<List<T>>> =
        isAdmin.flatMapLatest { allowed ->
            if (!allowed) flowOf(UiState.Success(emptyList()))
            else source().map<List<T>, UiState<List<T>>> { UiState.Success(it) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(UiState.Error((fsError ?: error).message ?: "Permission denied"))
                }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val allProfiles = adminFlow { adminRepo.observeAllProfiles() }
    val allDevices = adminFlow { adminRepo.observeAllDevices() }
    val allPairings = adminFlow { adminRepo.observeAllPairings() }
    val sharedNotifications = adminFlow { adminRepo.observeSharedNotifications() }
    val allConsents = adminFlow { adminRepo.observeAllConsents() }
    val emailLogs = adminFlow { adminRepo.observeEmailLogs() }
    val emailTemplates = adminFlow { adminRepo.observeEmailTemplates() }
    val allSecurityLogs = adminFlow { adminRepo.observeAllSecurityLogs() }
    val auditLogs = adminFlow { adminRepo.observeAuditLogs() }
    val allSessions = adminFlow { adminRepo.observeAllSessions() }
    val allIntegrations = adminFlow { adminRepo.observeAllIntegrations() }

    val resendSettings: StateFlow<ResendSetting?> = isAdmin.flatMapLatest { allowed ->
        if (!allowed) flowOf(null)
        else adminRepo.observeResendSettings().catch { emit(null) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val _proxyTestResult = MutableStateFlow<ProxyCheckResult?>(null)
    val proxyTestResult: StateFlow<ProxyCheckResult?> = _proxyTestResult.asStateFlow()

    init {
        viewModelScope.launch {
            Firebase.auth.currentUser?.let { user ->
                hubRepo.ensureUserBootstrap(user).onFailure { err ->
                    showMessage(err.localizedMessage ?: "Profile bootstrap warning", isError = true)
                }
            }
        }
    }

    fun switchWorkspace(target: HubWorkspace) {
        if (target == HubWorkspace.ADMIN && !isAdmin.value) {
            showMessage("Admin Console requires verified Super Admin ($SUPER_ADMIN_EMAIL) or assigned Admin role.", isError = true)
            return
        }
        _workspace.value = target
    }

    fun selectUserTab(tab: UserTab) { _userTab.value = tab }
    fun selectAdminTab(tab: AdminTab) { _adminTab.value = tab }

    fun setIncomingShare(text: String?) {
        if (!text.isNullOrBlank()) {
            _pendingSharedText.value = text.take(2000)
            _workspace.value = HubWorkspace.USER
            _userTab.value = UserTab.NOTIFICATIONS
        }
    }

    fun clearIncomingShare() { _pendingSharedText.value = null }

    fun clearBanner() { _bannerMessage.value = null }

    fun showMessage(msg: String, isError: Boolean = false) {
        _isBannerError.value = isError
        _bannerMessage.value = msg
    }

    fun lockAndReverifySession() {
        _isSessionVerified.value = false
    }

    fun recordHumanCheckPassed(method: String) {
        viewModelScope.launch {
            hubRepo.logSecurityEvent("human_check_passed", "info", "Passed on-device human verification ($method).")
        }
    }

    fun recordVerificationSuccess(channel: String) {
        _isSessionVerified.value = true
        viewModelScope.launch {
            hubRepo.logSecurityEvent("login_otp_verified", "info", "Completed step-up code verification via $channel.")
        }
    }

    fun recordVerificationFailure(reason: String) {
        viewModelScope.launch {
            hubRepo.logSecurityEvent("login_otp_failed", "warning", "Step-up verification attempt failed ($reason).")
        }
    }

    suspend fun sendVerificationEmailIfConfigured(recipientEmail: String, code: String): Result<String> {
        val cfg = resendSettings.value
        val proxyUrl = cfg?.proxyUrl.orEmpty()
        if (proxyUrl.isBlank()) {
            return Result.failure(IllegalStateException("No HTTPS Resend proxy configured."))
        }
        val senderEmail = cfg?.senderIdentities?.firstOrNull()
            ?: if (!cfg?.verifiedDomain.isNullOrBlank()) "alerts@${cfg!!.verifiedDomain}" else ""
        if (senderEmail.isBlank()) {
            return Result.failure(IllegalStateException("No verified sender identity configured."))
        }
        val token = try {
            Firebase.auth.currentUser?.getIdToken(false)?.await()?.token.orEmpty()
        } catch (_: Exception) {
            ""
        }
        if (token.isBlank()) {
            return Result.failure(IllegalStateException("Missing auth token for email proxy."))
        }
        return ResendProxyClient.sendViaProxy(
            proxyUrl = proxyUrl,
            bearerToken = token,
            senderName = "Notification Hub Security",
            senderEmail = senderEmail,
            recipientEmail = recipientEmail,
            subject = "Your Notification Hub verification code",
            body = "Your one-time 6-digit verification code is $code. It expires in 5 minutes."
        )
    }

    private fun runAction(successMessage: String, block: suspend () -> Result<*>) {
        viewModelScope.launch {
            _busy.value = true
            block()
                .onSuccess { showMessage(successMessage, isError = false) }
                .onFailure { showMessage(it.localizedMessage ?: "Action failed", isError = true) }
            _busy.value = false
        }
    }

    // --- User actions ---
    fun updateProfile(name: String, mfaRequired: Boolean) =
        runAction("Profile updated.") { hubRepo.updateMyProfile(name, mfaRequired) }

    fun registerDevice(name: String, syncMode: String, shareWithAdmin: Boolean) =
        runAction("Device registered.") { hubRepo.registerCurrentDevice(name, syncMode, shareWithAdmin) }

    fun toggleDeviceSharing(device: Device, approved: Boolean) =
        runAction(if (approved) "Sharing enabled for ${device.deviceName}." else "Admin access immediately revoked.") {
            hubRepo.toggleDeviceSharing(device, approved)
        }

    fun syncDeviceNow(device: Device) =
        runAction("${device.deviceName} synced.") { hubRepo.syncDeviceHeartbeat(device) }

    fun disconnectDevice(device: Device) =
        runAction("${device.deviceName} disconnected.") { hubRepo.disconnectDevice(device) }

    fun deleteDevice(deviceId: String) =
        runAction("Device removed.") { hubRepo.deleteDevice(deviceId) }

    fun generatePairingCode(label: String) =
        runAction("Temporary pairing code created (expires in 10 min).") {
            hubRepo.createPairingCode(label)
        }

    fun claimPairingCode(code: String) =
        runAction("Pairing code verified and approved.") {
            hubRepo.claimPairingCode(code)
        }

    fun logNotification(
        context: Context,
        sourceApp: String,
        title: String,
        content: String,
        shareWithAdmin: Boolean,
        sendLocalAlert: Boolean
    ) {
        val device = (myDevices.value as? UiState.Success)?.data?.firstOrNull()
        runAction("Notification logged securely.") {
            val res = hubRepo.logNotification(
                deviceId = device?.id ?: "local_android",
                deviceName = device?.deviceName ?: (Build.MODEL ?: "Android Device"),
                sourceApp = sourceApp,
                title = title,
                content = content,
                sharedWithAdmin = shareWithAdmin
            )
            if (res.isSuccess && sendLocalAlert) {
                LocalAlertHelper.showLocalNotification(context, "$sourceApp: $title", content)
            }
            res
        }
    }

    fun toggleNotificationShare(notification: HubNotification, share: Boolean) =
        runAction(if (share) "Shared with admin." else "Unshared — admin access blocked.") {
            hubRepo.updateNotificationSharing(notification.id, share)
        }

    fun deleteNotification(id: String) =
        runAction("Notification deleted.") { hubRepo.deleteNotification(id) }

    fun revokeConsent(consent: NotificationConsent) =
        runAction("Consent revoked.") { hubRepo.revokeConsent(consent) }

    fun revokeAllSharedAlerts() {
        viewModelScope.launch {
            _busy.value = true
            hubRepo.revokeAllSharedNotifications()
                .onSuccess { count ->
                    showMessage(
                        if (count == 0) "No notifications are currently shared with admin."
                        else "Revoked admin access on $count shared notification(s).",
                        isError = false
                    )
                }
                .onFailure { showMessage(it.localizedMessage ?: "Revoke failed", isError = true) }
            _busy.value = false
        }
    }

    fun connectGoogleAccount() {
        val email = Firebase.auth.currentUser?.email ?: return
        runAction("Google account identity synced (minimal scopes).") {
            hubRepo.registerGoogleConnection(email, "openid email profile (Gmail API scope requires OAuth server setup)")
        }
    }

    fun revokeOAuth(id: String) =
        runAction("OAuth connection revoked.") { hubRepo.revokeOAuthConnection(id) }

    fun saveIntegration(name: String, type: String, endpointUrl: String) =
        runAction("Integration saved.") { hubRepo.saveIntegration(name, type, endpointUrl) }

    fun deleteIntegration(id: String) =
        runAction("Integration removed.") { hubRepo.deleteIntegration(id) }

    fun revokeSession(id: String) =
        runAction("Session revoked.") { hubRepo.revokeSession(id) }

    fun eraseMyData() =
        runAction("Your devices, notifications, and consents have been erased.") {
            hubRepo.deleteAllMyUserData()
        }

    // --- Admin actions ---
    fun setUserStatus(profile: UserProfile, status: String) =
        runAction("Account updated to $status.") { adminRepo.setUserStatus(profile, status) }

    fun updateUserProfileAdmin(profile: UserProfile, displayName: String) =
        runAction("User profile updated.") { adminRepo.updateUserProfileAdmin(profile, displayName) }

    fun deleteUserProfileAdmin(profile: UserProfile) =
        runAction("User profile removed.") { adminRepo.deleteUserProfileAdmin(profile) }

    fun assignRole(profile: UserProfile, role: String) =
        runAction("Role updated to $role.") { adminRepo.updateUserRole(profile, role) }

    fun updatePairing(pairing: DevicePairing, status: String) =
        runAction("Pairing marked $status.") { adminRepo.updatePairingStatus(pairing, status) }

    fun updateDeviceAdmin(device: Device, status: String) =
        runAction("Device marked $status.") { adminRepo.updateDeviceStatusAdmin(device, status) }

    fun updateConsentAdmin(consent: NotificationConsent, status: String) =
        runAction("Consent request $status.") { adminRepo.updateConsentAdmin(consent, status) }

    fun saveTemplate(name: String, subject: String, body: String, category: String) =
        runAction("Email template saved.") { adminRepo.saveEmailTemplate(name, subject, body, category) }

    fun updateTemplate(id: String, name: String, subject: String, body: String, category: String) =
        runAction("Email template updated.") { adminRepo.updateEmailTemplate(id, name, subject, body, category) }

    fun deleteTemplate(id: String) =
        runAction("Email template deleted.") { adminRepo.deleteEmailTemplate(id) }

    fun saveEmailDraft(senderName: String, senderEmail: String, recipient: String, subject: String, body: String) =
        runAction("Draft saved to Firestore.") {
            adminRepo.saveEmailLog(senderName, senderEmail, recipient, subject, body, "draft")
        }

    fun sendEmailViaProxy(senderName: String, senderEmail: String, recipient: String, subject: String, body: String) {
        val cfg = resendSettings.value
        val proxyUrl = cfg?.proxyUrl.orEmpty()
        val verifiedDomain = cfg?.verifiedDomain?.trim()?.lowercase().orEmpty()
        val senderDomain = senderEmail.trim().substringAfter("@", "").lowercase()
        viewModelScope.launch {
            _busy.value = true
            if (verifiedDomain.isNotBlank() && senderDomain != verifiedDomain) {
                showMessage("Sender address must belong to your verified domain (@$verifiedDomain).", isError = true)
                _busy.value = false
                return@launch
            }
            if (proxyUrl.isBlank()) {
                adminRepo.saveEmailLog(
                    senderName, senderEmail, recipient, subject, body, "failed",
                    errorDetail = "No server-side Resend proxy URL configured. Keys are never stored inside the APK."
                )
                showMessage("Saved as failed — configure your HTTPS Resend proxy URL first.", isError = true)
                _busy.value = false
                return@launch
            }
            val token = try {
                Firebase.auth.currentUser?.getIdToken(false)?.await()?.token.orEmpty()
            } catch (_: Exception) {
                ""
            }
            val result = ResendProxyClient.sendViaProxy(proxyUrl, token, senderName, senderEmail, recipient, subject, body)
            result.onSuccess { msg ->
                adminRepo.saveEmailLog(senderName, senderEmail, recipient, subject, body, "sent")
                showMessage(msg, isError = false)
            }.onFailure { err ->
                adminRepo.saveEmailLog(senderName, senderEmail, recipient, subject, body, "failed", err.localizedMessage)
                showMessage(err.localizedMessage ?: "Send failed", isError = true)
            }
            _busy.value = false
        }
    }

    fun deleteEmailLog(logId: String) =
        runAction("Email record deleted.") { adminRepo.deleteEmailLog(logId) }

    fun updateEmailLogStatus(logId: String, status: String, errorDetail: String? = null) =
        runAction("Email marked $status.") { adminRepo.updateEmailLogStatus(logId, status, errorDetail) }

    fun retryEmailLog(log: EmailLog) {
        val cfg = resendSettings.value
        val proxyUrl = cfg?.proxyUrl.orEmpty()
        val verifiedDomain = cfg?.verifiedDomain?.trim()?.lowercase().orEmpty()
        val senderDomain = log.senderEmail.trim().substringAfter("@", "").lowercase()
        viewModelScope.launch {
            _busy.value = true
            if (verifiedDomain.isNotBlank() && senderDomain != verifiedDomain) {
                showMessage("Sender address must belong to your verified domain (@$verifiedDomain).", isError = true)
                _busy.value = false
                return@launch
            }
            if (proxyUrl.isBlank()) {
                adminRepo.updateEmailLogStatus(
                    log.id,
                    "failed",
                    "No server-side Resend proxy URL configured. Keys are never stored inside the APK."
                )
                showMessage("Retry failed — configure your HTTPS Resend proxy URL first.", isError = true)
                _busy.value = false
                return@launch
            }
            val token = try {
                Firebase.auth.currentUser?.getIdToken(false)?.await()?.token.orEmpty()
            } catch (_: Exception) {
                ""
            }
            val result = ResendProxyClient.sendViaProxy(
                proxyUrl, token, log.senderName, log.senderEmail, log.recipientEmail, log.subject, log.body
            )
            result.onSuccess { msg ->
                adminRepo.updateEmailLogStatus(log.id, "sent", "")
                showMessage(msg, isError = false)
            }.onFailure { err ->
                adminRepo.updateEmailLogStatus(log.id, "failed", err.localizedMessage)
                showMessage(err.localizedMessage ?: "Retry failed", isError = true)
            }
            _busy.value = false
        }
    }

    fun purgeExpiredNotifications() {
        val days = platformSettings.value?.retentionDays ?: 30L
        viewModelScope.launch {
            _busy.value = true
            adminRepo.purgeExpiredSharedNotifications(days)
                .onSuccess { count ->
                    showMessage(
                        if (count == 0) "No shared notifications older than $days days."
                        else "Purged $count expired shared notifications.",
                        isError = false
                    )
                }
                .onFailure { showMessage(it.localizedMessage ?: "Purge failed", isError = true) }
            _busy.value = false
        }
    }

    fun pingWebhook(url: String) {
        viewModelScope.launch {
            _busy.value = true
            val result = ResendProxyClient.testConnectivity(url)
            showMessage(result.message, isError = !result.reachable)
            _busy.value = false
        }
    }

    fun saveResendConfig(proxyUrl: String, verifiedDomain: String, senderListRaw: String, dailyLimit: Long) {
        val identities = senderListRaw.split(",").map { it.trim() }.filter { it.isNotBlank() }
        val existingStatus = resendSettings.value?.connectionStatus ?: "unconfigured"
        val status = if (proxyUrl.isBlank()) "unconfigured" else existingStatus
        runAction("Resend proxy settings saved.") {
            adminRepo.saveResendSettings(proxyUrl, verifiedDomain, identities, dailyLimit, status)
        }
    }

    fun testResendConnectivity(proxyUrl: String) {
        viewModelScope.launch {
            _busy.value = true
            val result = ResendProxyClient.testConnectivity(proxyUrl)
            _proxyTestResult.value = result
            val cfg = resendSettings.value
            if (cfg != null) {
                adminRepo.saveResendSettings(
                    proxyUrl = proxyUrl,
                    verifiedDomain = cfg.verifiedDomain,
                    senderIdentities = cfg.senderIdentities,
                    dailyLimit = cfg.dailyLimit,
                    connectionStatus = if (result.reachable) "connected" else "error"
                )
            }
            showMessage(result.message, isError = !result.reachable)
            _busy.value = false
        }
    }

    fun savePlatformSettings(settings: PlatformSetting) =
        runAction("Platform policy settings updated.") { adminRepo.savePlatformSettings(settings) }

    // Helpers
    private fun <T> Flow<List<T>>.toUiStateFlow(): StateFlow<UiState<List<T>>> =
        map<List<T>, UiState<List<T>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error((firestoreError ?: error).message ?: "Failed to load data"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private fun <T> Flow<T>.safeState(initial: T): StateFlow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(initial)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initial)
}
