package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.*

/**
 * Reference architecture documentation for external integrations and platform boundaries.
 * NOTE: Strictly documentation text only. Does not declare prohibited permissions or services.
 */
@Composable
fun IntegrationGuideDialog(
    onDismiss: () -> Unit,
    onCopied: (String) -> Unit
) {
    val ctx = LocalContext.current
    val webhookPayloadSample = """
        {
          "sourceApp": "Order Alerts",
          "title": "Invoice #1042 Paid",
          "content": "Payment received via Stripe.",
          "deviceName": "Server Webhook",
          "sharedWithAdmin": false
        }
    """.trimIndent()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HubCard,
        title = {
            Text(
                "Integration Architecture Guide",
                style = MaterialTheme.typography.titleLarge,
                color = HubTextWhite
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GuideBlock(
                    title = "1. Compliant Android Share Intake",
                    body = "Notification Hub registers a standard zero-permission ACTION_SEND (text/plain) receiver so users explicitly forward alerts from messaging or productivity apps into their workspace without background screen/notification scraping."
                )
                GuideBlock(
                    title = "2. HTTPS Webhook Payload Schema",
                    body = "Send JSON alerts to your HTTPS endpoint or backend bridge using this structure:\n\n$webhookPayloadSample",
                    isMono = true
                )
                OutlinedButton(
                    onClick = {
                        ExportHelper.copyToClipboard(ctx, "Webhook JSON Sample", webhookPayloadSample)
                        onCopied("Copied webhook JSON sample.")
                    },
                    modifier = Modifier.fillMaxWidth().testTag("copy_webhook_sample_btn")
                ) {
                    Text("Copy Webhook JSON Schema")
                }
                GuideBlock(
                    title = "3. Resend Server-Side Proxy Contract",
                    body = "Store RESEND_API_KEY exclusively in your Cloud Function or Edge Function environment secrets. Your HTTPS proxy endpoint should verify the Firebase ID token from the Authorization: Bearer header, confirm the sender address belongs to your verified domain, and respond with HTTP 2xx JSON."
                )
                GuideBlock(
                    title = "4. Gmail OAuth Expansion Steps",
                    body = "Current sign-in requests minimal identity scopes (openid, email, profile). To add Gmail inbox sync, enable the Gmail API in Google Cloud Console, complete OAuth consent screen verification for gmail.readonly, and exchange tokens strictly on your server."
                )
                ComplianceCallout(
                    title = "5. Play Creator Program Boundary",
                    message = "Automatic background NotificationListenerService interception and SMS/Call Log permissions are intentionally excluded from this Android build to comply with Google Play Creator Program rules. Enterprise/private-MDM deployments requiring OS-level listener access must maintain a separate non-Creator build with explicit user consent.",
                    accent = HubWarning
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_integration_guide_btn")
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun GuideBlock(title: String, body: String, isMono: Boolean = false) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = HubSidebar,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = HubPrimaryLight)
            Text(
                body,
                style = if (isMono) MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily)
                else MaterialTheme.typography.bodySmall,
                color = HubTextSlate
            )
        }
    }
}
