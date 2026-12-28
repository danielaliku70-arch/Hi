package com.example.ui.auth

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.LocalAlertHelper
import com.example.data.VerificationEngine
import com.example.ui.HubViewModel
import com.example.ui.components.ComplianceCallout
import com.example.ui.components.StatusBadge
import com.example.ui.theme.*
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class OtpDeliveryChannel { NONE, EMAIL_PROXY, LOCAL_NOTIFICATION, LOCAL_FALLBACK }

@Composable
fun VerificationGateScreen(
    vm: HubViewModel,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val email = Firebase.auth.currentUser?.email.orEmpty().ifBlank { "your account" }
    val resendCfg by vm.resendSettings.collectAsStateWithLifecycle()

    // Human verification state
    var useMathChallenge by remember { mutableStateOf(false) }
    var sliderChallenge by remember { mutableStateOf(VerificationEngine.generateSliderChallenge()) }
    var sliderValue by remember { mutableFloatStateOf(0f) }
    var mathChallenge by remember { mutableStateOf(VerificationEngine.generateMathChallenge()) }
    var humanVerified by remember { mutableStateOf(false) }
    var humanError by remember { mutableStateOf<String?>(null) }

    // OTP state (stores only salted SHA-256 hash; fallback text shown ONLY if both proxy & notification unavailable)
    var otpSalt by remember { mutableStateOf("") }
    var otpHash by remember { mutableStateOf("") }
    var otpExpiresAtMs by remember { mutableLongStateOf(0L) }
    var resendAvailableAtMs by remember { mutableLongStateOf(0L) }
    var attemptsRemaining by remember { mutableIntStateOf(VerificationEngine.MAX_OTP_ATTEMPTS) }
    var deliveryChannel by remember { mutableStateOf(OtpDeliveryChannel.NONE) }
    var deliveryNote by remember { mutableStateOf<String?>(null) }
    var fallbackVisibleCode by remember { mutableStateOf<String?>(null) }
    var otpInput by remember { mutableStateOf("") }
    var otpError by remember { mutableStateOf<String?>(null) }
    var isSending by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(otpExpiresAtMs, resendAvailableAtMs) {
        while (otpExpiresAtMs > 0L) {
            nowMs = System.currentTimeMillis()
            if (nowMs > otpExpiresAtMs && nowMs > resendAvailableAtMs) break
            delay(1000L)
        }
    }

    val dispatchOtp: () -> Unit = {
        scope.launch {
            isSending = true
            otpError = null
            val code = VerificationEngine.generateOtpCode()
            val salt = VerificationEngine.generateSalt()
            otpSalt = salt
            otpHash = VerificationEngine.hashOtp(code, salt)
            val now = System.currentTimeMillis()
            otpExpiresAtMs = now + VerificationEngine.OTP_TTL_MS
            resendAvailableAtMs = now + VerificationEngine.RESEND_COOLDOWN_MS
            attemptsRemaining = VerificationEngine.MAX_OTP_ATTEMPTS
            otpInput = ""
            fallbackVisibleCode = null
            nowMs = now

            val hasProxy = !resendCfg?.proxyUrl.isNullOrBlank()
            if (hasProxy && email.contains("@")) {
                val proxyRes = vm.sendVerificationEmailIfConfigured(email, code)
                if (proxyRes.isSuccess) {
                    deliveryChannel = OtpDeliveryChannel.EMAIL_PROXY
                    deliveryNote = "A 6-digit verification code was sent to $email via your verified email proxy."
                    isSending = false
                    return@launch
                }
            }

            // Honest device delivery via Android local notification (no fake "email sent" claims)
            val notified = LocalAlertHelper.showLocalNotification(
                context,
                "Notification Hub Verification Code",
                "Your one-time code for $email is $code (expires in 5 minutes)."
            )
            if (notified) {
                deliveryChannel = OtpDeliveryChannel.LOCAL_NOTIFICATION
                deliveryNote = "Code delivered to this device's notification tray. Configure Admin → Resend proxy to deliver codes directly to Gmail."
            } else {
                deliveryChannel = OtpDeliveryChannel.LOCAL_FALLBACK
                fallbackVisibleCode = code
                deliveryNote = "Local notifications are blocked and no HTTPS email proxy is configured — showing your one-time code here so you aren't locked out."
            }
            isSending = false
        }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        dispatchOtp()
    }

    val triggerOtpSend: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !LocalAlertHelper.hasNotificationPermission(context) &&
            resendCfg?.proxyUrl.isNullOrBlank()
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            dispatchOtp()
        }
    }

    val secondsLeft = ((otpExpiresAtMs - nowMs) / 1000L).coerceAtLeast(0L)
    val resendCooldown = ((resendAvailableAtMs - nowMs) / 1000L).coerceAtLeast(0L)
    val isExpired = otpHash.isNotEmpty() && nowMs > otpExpiresAtMs
    val isLocked = otpHash.isNotEmpty() && attemptsRemaining <= 0

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(HubBackground, HubSidebar, HubBackground)))
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(HubPrimaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Outlined.Shield,
                        contentDescription = "Security verification",
                        tint = HubPrimaryLight,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column {
                    Text(
                        "Security Verification",
                        style = MaterialTheme.typography.titleLarge,
                        color = HubTextWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Signed in as $email",
                        style = MaterialTheme.typography.bodySmall,
                        color = HubPrimaryLight
                    )
                }
            }

            StatusBadge(
                text = if (humanVerified) "Step 2 of 2: Enter Code" else "Step 1 of 2: Human Check",
                color = if (humanVerified) HubCyan else HubWarning
            )

            // STEP 1: Human verification card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = HubCard,
                border = BorderStroke(1.dp, if (humanVerified) HubSuccess.copy(alpha = 0.55f) else HubBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                if (humanVerified) Icons.Outlined.CheckCircle else Icons.Outlined.VerifiedUser,
                                contentDescription = null,
                                tint = if (humanVerified) HubSuccess else HubPrimaryLight,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                "1. Verify you're human",
                                style = MaterialTheme.typography.titleMedium,
                                color = HubTextWhite
                            )
                        }
                        if (!humanVerified) {
                            IconButton(
                                onClick = {
                                    sliderChallenge = VerificationEngine.generateSliderChallenge()
                                    sliderValue = 0f
                                    mathChallenge = VerificationEngine.generateMathChallenge()
                                    humanError = null
                                },
                                modifier = Modifier.testTag("refresh_human_check_btn")
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "New challenge", tint = HubTextSlate)
                            }
                        }
                    }

                    if (humanVerified) {
                        Text(
                            "Human check passed. Request your 6-digit verification code below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = HubSuccess
                        )
                    } else if (!useMathChallenge) {
                        Text(
                            "Drag the slider into the highlighted target zone (${sliderChallenge.targetPercent}%).",
                            style = MaterialTheme.typography.bodySmall,
                            color = HubTextSlate
                        )
                        // Target zone visual track
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(HubSidebar)
                        ) {
                            val totalWidth = maxWidth
                            val zoneFraction = (sliderChallenge.tolerancePercent * 2f) / 100f
                            val startFraction = ((sliderChallenge.targetPercent - sliderChallenge.tolerancePercent) / 100f)
                                .coerceIn(0f, 1f - zoneFraction)
                            Box(
                                modifier = Modifier
                                    .offset(x = totalWidth * startFraction)
                                    .fillMaxWidth(zoneFraction)
                                    .fillMaxHeight()
                                    .background(HubPrimary.copy(alpha = 0.45f))
                            )
                            val markerFraction = (sliderValue / 100f).coerceIn(0f, 0.96f)
                            Box(
                                modifier = Modifier
                                    .offset(x = totalWidth * markerFraction)
                                    .width(8.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (VerificationEngine.isSliderAligned(sliderValue, sliderChallenge)) HubSuccess else HubTextWhite
                                    )
                            )
                        }
                        Slider(
                            value = sliderValue,
                            onValueChange = {
                                sliderValue = it
                                humanError = null
                            },
                            valueRange = 0f..100f,
                            modifier = Modifier.fillMaxWidth().testTag("human_slider_input")
                        )
                        Button(
                            onClick = {
                                if (VerificationEngine.isSliderAligned(sliderValue, sliderChallenge)) {
                                    humanVerified = true
                                    humanError = null
                                    vm.recordHumanCheckPassed("slider")
                                } else {
                                    humanError = "Not aligned yet — move the marker inside the blue zone (${sliderChallenge.targetPercent}%)."
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("verify_human_slider_btn")
                        ) {
                            Text("Confirm I'm Human")
                        }
                        TextButton(
                            onClick = {
                                useMathChallenge = true
                                humanError = null
                            },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text("Use quick math check instead", color = HubPrimaryLight)
                        }
                    } else {
                        Text(
                            mathChallenge.prompt,
                            style = MaterialTheme.typography.titleMedium,
                            color = HubTextWhite
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            mathChallenge.options.forEach { option ->
                                OutlinedButton(
                                    onClick = {
                                        if (option == mathChallenge.expectedAnswer) {
                                            humanVerified = true
                                            humanError = null
                                            vm.recordHumanCheckPassed("math")
                                        } else {
                                            humanError = "Incorrect answer — please try again."
                                            mathChallenge = VerificationEngine.generateMathChallenge()
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(option.toString(), fontFamily = JetBrainsMonoFontFamily)
                                }
                            }
                        }
                        TextButton(
                            onClick = {
                                useMathChallenge = false
                                humanError = null
                            },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text("Use slider check instead", color = HubPrimaryLight)
                        }
                    }

                    humanError?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = HubDanger)
                    }
                }
            }

            // STEP 2: One-time 6-digit code card
            AnimatedVisibility(visible = humanVerified) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = HubCard,
                    border = BorderStroke(1.dp, HubBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Pin, contentDescription = null, tint = HubCyan, modifier = Modifier.size(20.dp))
                            Text(
                                "2. Enter 6-digit verification code",
                                style = MaterialTheme.typography.titleMedium,
                                color = HubTextWhite
                            )
                        }

                        if (otpHash.isEmpty()) {
                            Text(
                                if (!resendCfg?.proxyUrl.isNullOrBlank()) {
                                    "We'll send a one-time 6-digit code to $email."
                                } else {
                                    "Tap below to generate a one-time 6-digit code delivered to this device's notification tray (configure Admin → Resend proxy to send directly to Gmail)."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = HubTextSlate
                            )
                            Button(
                                onClick = triggerOtpSend,
                                enabled = !isSending,
                                modifier = Modifier.fillMaxWidth().testTag("send_otp_code_btn")
                            ) {
                                if (isSending) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = HubTextWhite)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Sending Code...")
                                } else {
                                    Text(if (!resendCfg?.proxyUrl.isNullOrBlank()) "Send Code to Gmail" else "Send Verification Code")
                                }
                            }
                        } else {
                            deliveryNote?.let { note ->
                                Text(
                                    note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = when (deliveryChannel) {
                                        OtpDeliveryChannel.EMAIL_PROXY -> HubSuccess
                                        OtpDeliveryChannel.LOCAL_NOTIFICATION -> HubPrimaryLight
                                        else -> HubWarning
                                    }
                                )
                            }

                            fallbackVisibleCode?.let { code ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = HubWarning.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, HubWarning.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text("LOCAL ONE-TIME CODE", style = MaterialTheme.typography.labelSmall, color = HubWarning)
                                        Text(
                                            text = code,
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = HubTextWhite,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            letterSpacing = 6.sp
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = otpInput,
                                onValueChange = { raw ->
                                    otpInput = raw.filter(Char::isDigit).take(6)
                                    otpError = null
                                },
                                label = { Text("6-Digit Code") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                textStyle = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    letterSpacing = 6.sp,
                                    textAlign = TextAlign.Center
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("otp_code_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    if (isExpired) "Code expired" else "Expires in ${secondsLeft / 60}:${(secondsLeft % 60).toString().padStart(2, '0')}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isExpired) HubDanger else HubTextMuted,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                                Text(
                                    "$attemptsRemaining attempt(s) left",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (attemptsRemaining <= 2) HubWarning else HubTextMuted
                                )
                            }

                            otpError?.let { msg ->
                                Text(msg, style = MaterialTheme.typography.bodySmall, color = HubDanger)
                            }

                            Button(
                                onClick = {
                                    when {
                                        isExpired -> {
                                            otpError = "This code expired. Request a new code."
                                            vm.recordVerificationFailure("otp_expired")
                                        }
                                        isLocked -> {
                                            otpError = "Too many invalid attempts. Request a new code."
                                        }
                                        VerificationEngine.verifyOtpHash(otpInput, otpSalt, otpHash) -> {
                                            otpError = null
                                            vm.recordVerificationSuccess(deliveryChannel.name.lowercase())
                                        }
                                        else -> {
                                            attemptsRemaining = (attemptsRemaining - 1).coerceAtLeast(0)
                                            otpError = if (attemptsRemaining == 0) {
                                                "Too many invalid attempts. Please request a new code."
                                            } else {
                                                "Invalid code. Check your code and try again."
                                            }
                                            vm.recordVerificationFailure("invalid_otp")
                                        }
                                    }
                                },
                                enabled = otpInput.length == 6 && !isLocked && !isExpired,
                                modifier = Modifier.fillMaxWidth().testTag("verify_otp_code_btn")
                            ) {
                                Text("Verify & Enter Hub")
                            }

                            OutlinedButton(
                                onClick = triggerOtpSend,
                                enabled = resendCooldown == 0L && !isSending,
                                modifier = Modifier.fillMaxWidth().testTag("resend_otp_code_btn")
                            ) {
                                Text(
                                    if (resendCooldown > 0L) "Resend Code (${resendCooldown}s)" else "Send New Code"
                                )
                            }
                        }
                    }
                }
            }

            ComplianceCallout(
                title = "Honest Verification Scope",
                message = "For direct Gmail delivery and cryptographic server-side bot attestation, connect an HTTPS Resend proxy in Admin → Resend and enable Firebase App Check (Play Integrity / reCAPTCHA Enterprise) in production.",
                accent = HubPrimaryLight
            )

            TextButton(
                onClick = onSignOut,
                modifier = Modifier.testTag("verification_sign_out_btn")
            ) {
                Icon(Icons.Outlined.Logout, contentDescription = null, tint = HubTextSlate, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Sign out & switch account", color = HubTextSlate)
            }
        }
    }
}
