package com.example.ui.admin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.*
import com.example.ui.HubViewModel
import com.example.ui.components.*
import com.example.ui.theme.*
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun AdminEmailCenterScreen(vm: HubViewModel) {
    val logsState by vm.emailLogs.collectAsStateWithLifecycle()
    val templatesState by vm.emailTemplates.collectAsStateWithLifecycle()
    val logs = (logsState as? UiState.Success)?.data.orEmpty()
    val templates = (templatesState as? UiState.Success)?.data.orEmpty()
    val resendCfg by vm.resendSettings.collectAsStateWithLifecycle()
    val ctx = LocalContext.current

    var senderName by remember { mutableStateOf("Notification Hub") }
    var senderEmail by remember(resendCfg?.verifiedDomain) {
        mutableStateOf(
            resendCfg?.senderIdentities?.firstOrNull()
                ?: if (!resendCfg?.verifiedDomain.isNullOrBlank()) "alerts@${resendCfg!!.verifiedDomain}" else ""
        )
    }
    var recipient by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("All") }
    var editingTemplate by remember { mutableStateOf<EmailTemplate?>(null) }
    var editTplName by remember { mutableStateOf("") }
    var editTplSubject by remember { mutableStateOf("") }
    var editTplBody by remember { mutableStateOf("") }
    var editTplCategory by remember { mutableStateOf("General") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                "Email Center (Features 46–60)",
                "Compose, save drafts, templates, and send via verified Resend proxy",
                trailing = {
                    if (logs.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                ExportHelper.shareText(
                                    ctx,
                                    "Email Activity Report CSV",
                                    ExportHelper.emailsToCsv(logs),
                                    "text/csv"
                                )
                            }
                        ) {
                            Text("CSV")
                        }
                    }
                }
            )
        }
        item {
            StreamStatusNotice(states = listOf("Email Logs" to logsState, "Templates" to templatesState))
        }
        item {
            ComplianceCallout(
                title = "No Client API Keys",
                message = "Sender addresses must belong to a verified domain on your server-side Resend Edge/Cloud Function. Raw API keys are never stored inside this APK.",
                accent = HubPrimaryLight
            )
        }
        val dailyLimit = resendCfg?.dailyLimit ?: 500L
        val sentLast24h = logs.count {
            (it.status == "sent" || it.status == "delivered") &&
                ExportHelper.matchesDateRange(it.createdAt?.seconds, "24h")
        }
        if (sentLast24h >= dailyLimit) {
            item {
                ComplianceCallout(
                    title = "Daily Sending Limit Reached ($sentLast24h / $dailyLimit)",
                    message = "Sent volume in the past 24 hours has reached your configured daily limit. Increase the limit in Resend API settings or pause non-urgent dispatches.",
                    accent = HubWarning
                )
            }
        }
        item {
            HubCard {
                Text("Compose Email", style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                OutlinedTextField(value = senderName, onValueChange = { senderName = it }, label = { Text("Authorized Sender Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = senderEmail, onValueChange = { senderEmail = it }, label = { Text("Authorized Sender Email (verified domain)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (!resendCfg?.senderIdentities.isNullOrEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(resendCfg!!.senderIdentities) { identity ->
                            AssistChip(
                                onClick = { senderEmail = identity },
                                label = { Text(identity) }
                            )
                        }
                    }
                }
                OutlinedTextField(value = recipient, onValueChange = { recipient = it }, label = { Text("Recipient Gmail Address") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("email_recipient_input"))
                OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("email_subject_input"))
                OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Message Body") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            vm.sendEmailViaProxy(senderName, senderEmail.ifBlank { "unconfigured@example.com" }, recipient, subject, body)
                        },
                        enabled = recipient.isNotBlank() && subject.isNotBlank() && body.isNotBlank(),
                        modifier = Modifier.weight(1f).testTag("send_email_btn")
                    ) { Text("Send via Proxy") }
                    OutlinedButton(
                        onClick = {
                            vm.saveEmailDraft(senderName, senderEmail.ifBlank { "draft@example.com" }, recipient.ifBlank { "pending@example.com" }, subject.ifBlank { "Untitled Draft" }, body)
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Save Draft") }
                }
                TextButton(
                    onClick = {
                        if (subject.isNotBlank() && body.isNotBlank()) {
                            vm.saveTemplate(subject.take(40), subject, body, "General")
                        }
                    }
                ) { Text("Save as Reusable Template") }
            }
        }
        if (templates.isNotEmpty()) {
            item { Text("Templates (${templates.size})", style = MaterialTheme.typography.titleMedium, color = HubTextWhite) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    templates.forEach { t ->
                        HubCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(t.name, style = MaterialTheme.typography.titleSmall, color = HubTextWhite)
                                    Text("${t.category} • ${t.subject}", style = MaterialTheme.typography.bodySmall, color = HubTextMuted, maxLines = 1)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { subject = t.subject; body = t.body }) {
                                        Text("Use")
                                    }
                                    IconButton(
                                        onClick = {
                                            editingTemplate = t
                                            editTplName = t.name
                                            editTplSubject = t.subject
                                            editTplBody = t.body
                                            editTplCategory = t.category
                                        }
                                    ) {
                                        Icon(Icons.Outlined.Edit, contentDescription = "Edit template", tint = HubPrimaryLight)
                                    }
                                    IconButton(onClick = { vm.deleteTemplate(t.id) }) {
                                        Icon(Icons.Outlined.Delete, contentDescription = "Delete template", tint = HubDanger)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("All", "draft", "sent", "delivered", "failed", "bounced")) { s ->
                    FilterChip(selected = statusFilter == s, onClick = { statusFilter = s }, label = { Text(s.replaceFirstChar { it.uppercase() }) })
                }
            }
        }
        items(logs.filter { statusFilter == "All" || it.status == statusFilter }, key = { it.id }) { log ->
            HubCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(log.subject, style = MaterialTheme.typography.titleMedium, color = HubTextWhite, modifier = Modifier.weight(1f))
                    StatusBadge(log.status, color = statusColor(log.status))
                }
                Text("To: ${log.recipientEmail} • From: ${log.senderName} <${log.senderEmail}>", style = MaterialTheme.typography.bodySmall, color = HubTextSlate)
                if (!log.errorDetail.isNullOrBlank()) {
                    Text(log.errorDetail, style = MaterialTheme.typography.bodySmall, color = HubDanger)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(formatTimestamp(log.createdAt), style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (log.status == "failed" || log.status == "draft") {
                            TextButton(
                                onClick = { vm.retryEmailLog(log) },
                                modifier = Modifier.testTag("retry_email_btn_${log.id}")
                            ) {
                                Text("Retry")
                            }
                        }
                        if (log.status == "sent") {
                            TextButton(onClick = { vm.updateEmailLogStatus(log.id, "delivered", "") }) {
                                Text("Delivered", color = HubSuccess)
                            }
                            TextButton(onClick = { vm.updateEmailLogStatus(log.id, "bounced", "Recipient address bounced") }) {
                                Text("Bounced", color = HubWarning)
                            }
                        }
                        TextButton(onClick = { vm.deleteEmailLog(log.id) }) {
                            Text("Delete", color = HubDanger)
                        }
                    }
                }
            }
        }
    }

    editingTemplate?.let { tpl ->
        AlertDialog(
            onDismissRequest = { editingTemplate = null },
            containerColor = HubCard,
            title = { Text("Edit Email Template", color = HubTextWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editTplName, onValueChange = { editTplName = it }, label = { Text("Template Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editTplCategory, onValueChange = { editTplCategory = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editTplSubject, onValueChange = { editTplSubject = it }, label = { Text("Subject") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editTplBody, onValueChange = { editTplBody = it }, label = { Text("Body") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.updateTemplate(tpl.id, editTplName, editTplSubject, editTplBody, editTplCategory)
                        editingTemplate = null
                    },
                    enabled = editTplName.isNotBlank() && editTplSubject.isNotBlank()
                ) { Text("Save Template") }
            },
            dismissButton = {
                TextButton(onClick = { editingTemplate = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun AdminResendApiScreen(vm: HubViewModel) {
    val cfg by vm.resendSettings.collectAsStateWithLifecycle()
    val testResult by vm.proxyTestResult.collectAsStateWithLifecycle()

    var proxyUrl by remember(cfg?.proxyUrl) { mutableStateOf(cfg?.proxyUrl.orEmpty()) }
    var domain by remember(cfg?.verifiedDomain) { mutableStateOf(cfg?.verifiedDomain.orEmpty()) }
    var senders by remember(cfg?.senderIdentities) { mutableStateOf(cfg?.senderIdentities?.joinToString(", ").orEmpty()) }
    var limit by remember(cfg?.dailyLimit) { mutableStateOf((cfg?.dailyLimit ?: 500L).toString()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionHeader("Resend API Proxy (Features 41–45)", "Secure server-side email gateway configuration") }
        item {
            HubCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Connection Status", style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                    StatusBadge(cfg?.connectionStatus ?: "unconfigured", color = statusColor(cfg?.connectionStatus ?: "pending"))
                }
                OutlinedTextField(
                    value = proxyUrl,
                    onValueChange = { proxyUrl = it },
                    label = { Text("HTTPS Edge/Cloud Function Proxy URL") },
                    placeholder = { Text("https://your-project.cloudfunctions.net/sendEmail") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = domain, onValueChange = { domain = it }, label = { Text("Verified Sender Domain") }, placeholder = { Text("mail.yourdomain.com") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = senders, onValueChange = { senders = it }, label = { Text("Authorized Sender Identities (comma-separated)") }, placeholder = { Text("alerts@yourdomain.com, admin@yourdomain.com") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = limit, onValueChange = { limit = it.filter(Char::isDigit) }, label = { Text("Daily Sending Limit") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { vm.saveResendConfig(proxyUrl, domain, senders, limit.toLongOrNull() ?: 500L) },
                        modifier = Modifier.weight(1f)
                    ) { Text("Save Settings") }
                    OutlinedButton(
                        onClick = { vm.testResendConnectivity(proxyUrl) },
                        enabled = proxyUrl.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) { Text("Test HTTPS") }
                }
                testResult?.let {
                    ComplianceCallout(
                        title = if (it.reachable) "Proxy Reachable" else "Proxy Check Result",
                        message = it.message,
                        accent = if (it.reachable) HubSuccess else HubWarning
                    )
                }
            }
        }
        item {
            var showGuide by remember { mutableStateOf(false) }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ComplianceCallout(
                    title = "Required External Secret",
                    message = "Store your RESEND_API_KEY exclusively in your server-side Supabase Edge Function or Firebase Cloud Function environment secrets. This Android app authenticates requests with your Firebase ID token and never reads or embeds the raw API key.",
                    accent = HubWarning
                )
                OutlinedButton(
                    onClick = { showGuide = true },
                    modifier = Modifier.fillMaxWidth().testTag("resend_integration_guide_btn")
                ) {
                    Icon(Icons.Outlined.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("View Proxy Contract & Architecture Guide")
                }
            }
            if (showGuide) {
                IntegrationGuideDialog(
                    onDismiss = { showGuide = false },
                    onCopied = { vm.showMessage(it) }
                )
            }
        }
    }
}

@Composable
fun AdminIntegrationsScreen(vm: HubViewModel) {
    val integrationsState by vm.allIntegrations.collectAsStateWithLifecycle()
    val integrations = (integrationsState as? UiState.Success)?.data.orEmpty()
    var hookName by remember { mutableStateOf("") }
    var hookUrl by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionHeader("Gmail & Integrations (Features 61–70)", "Connected webhooks and OAuth dependency status") }
        item { StreamStatusNotice(states = listOf("Integrations" to integrationsState)) }
        item {
            HubCard {
                Text("Google OAuth (Gmail Read/Send)", style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                Text("Active sign-in uses minimal identity scopes. Full Gmail inbox API requires enabling Gmail API + OAuth consent verification in Google Cloud Console.", style = MaterialTheme.typography.bodySmall, color = HubTextSlate)
                StatusBadge("Identity Connected (${Firebase.auth.currentUser?.email.orEmpty()})", color = HubSuccess)
            }
        }
        item {
            HubCard {
                SectionHeader("Register Platform Webhook")
                OutlinedTextField(value = hookName, onValueChange = { hookName = it }, label = { Text("Webhook Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = hookUrl, onValueChange = { hookUrl = it }, label = { Text("HTTPS Endpoint URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        vm.saveIntegration(hookName, "webhook", hookUrl)
                        hookName = ""
                        hookUrl = ""
                    },
                    enabled = hookName.isNotBlank() && hookUrl.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().testTag("admin_add_webhook_btn")
                ) { Text("Add Webhook") }
            }
        }
        if (integrations.isEmpty()) {
            item { HubEmptyState(Icons.Outlined.Hub, "No webhooks registered", "Users and admins can register HTTPS webhook integrations.") }
        } else {
            items(integrations, key = { it.id }) { i ->
                HubCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(i.name, style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                            Text(i.endpointUrl, style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                            if (!i.errorDetail.isNullOrBlank()) {
                                Text(i.errorDetail, style = MaterialTheme.typography.bodySmall, color = HubDanger)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            StatusBadge(i.status, color = statusColor(i.status))
                            IconButton(onClick = { vm.pingWebhook(i.endpointUrl) }) {
                                Icon(Icons.Outlined.NetworkCheck, contentDescription = "Ping webhook", tint = HubPrimaryLight)
                            }
                            IconButton(onClick = { vm.deleteIntegration(i.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete webhook", tint = HubDanger)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminSecurityScreen(vm: HubViewModel) {
    val logsState by vm.allSecurityLogs.collectAsStateWithLifecycle()
    val sessionsState by vm.allSessions.collectAsStateWithLifecycle()
    val logs = (logsState as? UiState.Success)?.data.orEmpty()
    val sessions = (sessionsState as? UiState.Success)?.data.orEmpty()
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var severityFilter by remember { mutableStateOf("All") }
    var dateRange by remember { mutableStateOf("All") }

    val activeSessions = sessions.count { it.status == "active" }
    val revokedSessions = sessions.count { it.status == "revoked" }
    val windowedLogs = remember(logs, dateRange) {
        logs.filter { ExportHelper.matchesDateRange(it.createdAt?.seconds, dateRange) }
    }
    val criticalCount = windowedLogs.count { it.severity.equals("critical", ignoreCase = true) }

    val filteredLogs = remember(windowedLogs, query, severityFilter) {
        windowedLogs.filter { l ->
            (severityFilter == "All" || l.severity.equals(severityFilter, ignoreCase = true)) &&
                (query.isBlank() ||
                    l.eventType.contains(query, true) ||
                    l.actorEmail.contains(query, true) ||
                    l.detail.contains(query, true))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                "Security & Active Sessions (Features 78–89)",
                "Live login history, revocations, and alerts",
                trailing = {
                    if (filteredLogs.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                ExportHelper.shareText(
                                    ctx,
                                    "Security Logs CSV",
                                    ExportHelper.securityLogsToCsv(filteredLogs),
                                    "text/csv"
                                )
                            }
                        ) { Text("CSV") }
                    }
                }
            )
        }
        item {
            StreamStatusNotice(states = listOf("Security Logs" to logsState, "Sessions" to sessionsState))
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricTile(
                    title = "Active Sessions",
                    value = activeSessions.toString(),
                    subtitle = "$revokedSessions revoked",
                    icon = Icons.Outlined.Devices,
                    modifier = Modifier.weight(1f),
                    accent = HubSuccess
                )
                MetricTile(
                    title = "Critical Events",
                    value = criticalCount.toString(),
                    subtitle = if (dateRange == "All") "All Time" else "Last $dateRange",
                    icon = Icons.Outlined.Security,
                    modifier = Modifier.weight(1f),
                    accent = if (criticalCount > 0) HubDanger else HubPrimaryLight
                )
            }
        }
        item { Text("Sessions (${sessions.size})", style = MaterialTheme.typography.titleMedium, color = HubTextWhite) }
        items(sessions, key = { it.id }) { s ->
            HubCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(s.deviceLabel, style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                        Text("${s.platform} • ${formatTimestamp(s.updatedAt)}", style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                    }
                    StatusBadge(s.status, color = statusColor(s.status))
                }
                if (s.status == "active") {
                    OutlinedButton(onClick = { vm.revokeSession(s.id) }) { Text("Revoke Session", color = HubDanger) }
                }
            }
        }
        item {
            Text("Security Events (${filteredLogs.size})", style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ExportHelper.DATE_RANGE_OPTIONS) { range ->
                    FilterChip(
                        selected = dateRange == range,
                        onClick = { dateRange = range },
                        label = { Text(if (range == "All") "Any Time" else "Last $range") }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Filter by email, event, or detail...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_security_search")
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "info", "warning", "critical").forEach { sev ->
                    FilterChip(
                        selected = severityFilter == sev,
                        onClick = { severityFilter = sev },
                        label = { Text(sev.replaceFirstChar { it.uppercase() }) }
                    )
                }
            }
        }
        items(filteredLogs, key = { it.id }) { l ->
            HubCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(l.eventType.replace("_", " "), style = MaterialTheme.typography.labelLarge, color = HubTextWhite)
                    StatusBadge(l.severity, color = statusColor(l.severity))
                }
                Text("${l.actorEmail}: ${l.detail}", style = MaterialTheme.typography.bodySmall, color = HubTextSlate)
                Text(formatTimestamp(l.createdAt), style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
            }
        }
    }
}

@Composable
fun AdminAuditLogsScreen(vm: HubViewModel) {
    val auditState by vm.auditLogs.collectAsStateWithLifecycle()
    val audit = (auditState as? UiState.Success)?.data.orEmpty()
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var dateRange by remember { mutableStateOf("All") }
    var targetFilter by remember { mutableStateOf("All") }

    val windowed = remember(audit, dateRange) {
        audit.filter { ExportHelper.matchesDateRange(it.createdAt?.seconds, dateRange) }
    }
    val topActions = remember(windowed) {
        AnalyticsEngine.buildTopBreakdown(windowed.map { it.action.replace("_", " ") }, maxItems = 4)
    }
    val topActors = remember(windowed) {
        AnalyticsEngine.buildTopBreakdown(windowed.map { it.actorEmail }, maxItems = 3)
    }
    val filtered = remember(windowed, query, targetFilter) {
        windowed.filter { a ->
            val targetMatches = when (targetFilter) {
                "Users" -> a.targetType.contains("profile", true) || a.targetType.contains("role", true)
                "Devices" -> a.targetType.contains("device", true) || a.targetType.contains("pairing", true)
                "Consent" -> a.targetType.contains("consent", true) || a.targetType.contains("notif", true)
                "Email" -> a.targetType.contains("email", true) || a.targetType.contains("resend", true) || a.targetType.contains("template", true)
                "Settings" -> a.targetType.contains("setting", true)
                else -> true
            }
            targetMatches && (query.isBlank() ||
                a.action.contains(query, true) ||
                a.actorEmail.contains(query, true) ||
                a.targetType.contains(query, true) ||
                a.detail.contains(query, true))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                "Admin Audit Trail (Feature 90)",
                "Append-only immutable administrator activity log",
                trailing = {
                    if (filtered.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                ExportHelper.shareText(
                                    ctx,
                                    "Admin Audit Trail CSV",
                                    ExportHelper.auditLogsToCsv(filtered),
                                    "text/csv"
                                )
                            }
                        ) { Text("CSV") }
                    }
                }
            )
        }
        item {
            StreamStatusNotice(states = listOf("Audit Logs" to auditState))
        }
        if (windowed.isNotEmpty()) {
            item {
                HubCard {
                    SectionHeader("Audit Summary", "${windowed.size} privileged actions (${if (dateRange == "All") "All Time" else "Last $dateRange"})")
                    HorizontalDistributionList(
                        items = topActions,
                        barColor = HubPurple,
                        emptyMessage = "No admin actions recorded."
                    )
                    if (topActors.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("Top Administrators", style = MaterialTheme.typography.labelLarge, color = HubTextSlate)
                        HorizontalDistributionList(
                            items = topActors,
                            barColor = HubPrimaryLight,
                            emptyMessage = "No actors recorded."
                        )
                    }
                }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ExportHelper.DATE_RANGE_OPTIONS) { range ->
                    FilterChip(
                        selected = dateRange == range,
                        onClick = { dateRange = range },
                        label = { Text(if (range == "All") "Any Time" else "Last $range") }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("All", "Users", "Devices", "Consent", "Email", "Settings")) { cat ->
                    FilterChip(
                        selected = targetFilter == cat,
                        onClick = { targetFilter = cat },
                        label = { Text(cat) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search action, actor, or target...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_audit_search")
            )
        }
        if (filtered.isEmpty()) {
            item { HubEmptyState(Icons.Outlined.ReceiptLong, "No matching audit logs", "Admin mutations are recorded immutably here.") }
        } else {
            items(filtered, key = { it.id }) { a ->
                HubCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(a.action.replace("_", " "), style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
                        Text(formatTimestamp(a.createdAt), style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
                    }
                    Text("${a.actorEmail} → ${a.targetType}/${a.targetId}", style = MaterialTheme.typography.bodySmall, color = HubPrimaryLight)
                    Text(a.detail, style = MaterialTheme.typography.bodySmall, color = HubTextSlate)
                }
            }
        }
    }
}

@Composable
fun AdminSettingsScreen(vm: HubViewModel) {
    val current by vm.platformSettings.collectAsStateWithLifecycle()
    var maintenance by remember(current) { mutableStateOf(current?.maintenanceMode ?: false) }
    var mfaPolicy by remember(current) { mutableStateOf(current?.mfaPolicyEnabled ?: true) }
    var alertsEnabled by remember(current) { mutableStateOf(current?.securityAlertsEnabled ?: true) }
    var retentionDays by remember(current) { mutableStateOf((current?.retentionDays ?: 30L).toString()) }
    var deviceLimit by remember(current) { mutableStateOf((current?.deviceLimitPerUser ?: 5L).toString()) }
    var rateLimit by remember(current) { mutableStateOf((current?.rateLimitPerMinute ?: 60L).toString()) }
    var minPass by remember(current) { mutableStateOf((current?.passwordPolicyMinLength ?: 12L).toString()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionHeader("Platform Settings (Features 98–100)", "Global governance policies stored in Firestore") }
        item {
            HubCard {
                ToggleRow("Maintenance Mode", "Display platform maintenance notice to all users", maintenance) { maintenance = it }
                ToggleRow("Require MFA Policy", "Enforce MFA policy indicator across admin accounts", mfaPolicy) { mfaPolicy = it }
                ToggleRow("Security Alerts", "Track suspicious login and revocation alerts", alertsEnabled) { alertsEnabled = it }
                OutlinedTextField(value = retentionDays, onValueChange = { retentionDays = it.filter(Char::isDigit) }, label = { Text("Notification Retention (days)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = deviceLimit, onValueChange = { deviceLimit = it.filter(Char::isDigit) }, label = { Text("Device Limit per User") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = rateLimit, onValueChange = { rateLimit = it.filter(Char::isDigit) }, label = { Text("Rate Limit (req / min)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = minPass, onValueChange = { minPass = it.filter(Char::isDigit) }, label = { Text("Password Policy Min Length") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        vm.savePlatformSettings(
                            PlatformSetting(
                                maintenanceMode = maintenance,
                                mfaPolicyEnabled = mfaPolicy,
                                retentionDays = retentionDays.toLongOrNull() ?: 30L,
                                deviceLimitPerUser = deviceLimit.toLongOrNull() ?: 5L,
                                rateLimitPerMinute = rateLimit.toLongOrNull() ?: 60L,
                                passwordPolicyMinLength = minPass.toLongOrNull() ?: 12L,
                                securityAlertsEnabled = alertsEnabled
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("save_platform_settings_btn")
                ) { Text("Save Global Settings") }
                val ctx = LocalContext.current
                val profiles = (vm.allProfiles.collectAsStateWithLifecycle().value as? UiState.Success)?.data.orEmpty()
                val devices = (vm.allDevices.collectAsStateWithLifecycle().value as? UiState.Success)?.data.orEmpty()
                val shared = (vm.sharedNotifications.collectAsStateWithLifecycle().value as? UiState.Success)?.data.orEmpty()
                val emails = (vm.emailLogs.collectAsStateWithLifecycle().value as? UiState.Success)?.data.orEmpty()
                OutlinedButton(
                    onClick = {
                        ExportHelper.shareText(
                            ctx,
                            "Notification Hub Platform Summary Report",
                            ExportHelper.platformReportToText(
                                profiles = profiles,
                                deviceCount = devices.size,
                                activeDeviceCount = devices.count { it.status == "active" },
                                sharedNotifCount = shared.size,
                                emailCount = emails.size,
                                failedEmailCount = emails.count { it.status == "failed" },
                                settings = current
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("export_platform_report_btn")
                ) {
                    Icon(Icons.Outlined.Assessment, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export Platform Summary")
                }
                current?.let { cfg ->
                    if (cfg.updatedBy.isNotBlank()) {
                        Text(
                            "Last updated by ${cfg.updatedBy} • ${formatTimestamp(cfg.updatedAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = HubTextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = HubTextWhite)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
