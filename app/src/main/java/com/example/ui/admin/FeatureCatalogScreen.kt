package com.example.ui.admin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.FeatureCatalog
import com.example.data.FeatureStatus
import com.example.ui.AdminTab
import com.example.ui.components.HubCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.*

@Composable
fun FeatureCatalogDialog(
    onDismiss: () -> Unit,
    onJumpToTab: (AdminTab) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedStatus by remember { mutableStateOf<FeatureStatus?>(null) }

    val categories = remember { listOf("All", "Users", "Devices", "Notifications", "Email", "Integrations", "Security", "Platform") }
    val filtered = remember(query, selectedCategory, selectedStatus) {
        FeatureCatalog.all.filter { item ->
            (selectedCategory == "All" || item.category == selectedCategory) &&
                (selectedStatus == null || item.status == selectedStatus) &&
                (query.isBlank() ||
                    item.title.contains(query, ignoreCase = true) ||
                    item.number.toString() == query.trim())
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HubSidebar,
        title = {
            Column {
                Text("100-Feature Control Matrix", style = MaterialTheme.typography.titleLarge, color = HubTextWhite)
                Text(
                    "${FeatureCatalog.all.count { it.status == FeatureStatus.LIVE }} live • " +
                        "${FeatureCatalog.all.count { it.status == FeatureStatus.EXTERNAL_API }} external setup • " +
                        "${FeatureCatalog.all.count { it.status == FeatureStatus.COMPLIANT_ALT }} policy alt",
                    style = MaterialTheme.typography.bodySmall,
                    color = HubTextSlate
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search #1–100 or feature...") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(categories) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) }
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedStatus == null,
                            onClick = { selectedStatus = null },
                            label = { Text("All Statuses") }
                        )
                    }
                    items(FeatureStatus.entries) { status ->
                        FilterChip(
                            selected = selectedStatus == status,
                            onClick = { selectedStatus = status },
                            label = { Text(status.label) }
                        )
                    }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    items(filtered, key = { it.number }) { item ->
                        val color = when (item.status) {
                            FeatureStatus.LIVE -> HubSuccess
                            FeatureStatus.EXTERNAL_API -> HubWarning
                            FeatureStatus.COMPLIANT_ALT -> HubPrimaryLight
                        }
                        HubCard(containerColor = HubCard) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = "#${item.number} · ${item.title}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = HubTextWhite
                                    )
                                    StatusBadge(item.status.label, color = color)
                                }
                                IconButton(
                                    onClick = {
                                        onJumpToTab(item.targetTab)
                                        onDismiss()
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                        contentDescription = "Open ${item.targetTab.label}",
                                        tint = HubPrimaryLight
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
