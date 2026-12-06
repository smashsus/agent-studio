package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.ArrowsClockwise
import com.adamglin.phosphoricons.regular.Browser
import com.adamglin.phosphoricons.regular.CaretDown
import com.adamglin.phosphoricons.regular.CaretUp
import com.adamglin.phosphoricons.regular.CheckCircle
import com.adamglin.phosphoricons.regular.Key
import com.adamglin.phosphoricons.regular.LockSimple
import com.adamglin.phosphoricons.regular.PencilSimple
import com.adamglin.phosphoricons.regular.Play
import com.adamglin.phosphoricons.regular.PlugsConnected
import com.adamglin.phosphoricons.regular.Plus
import com.adamglin.phosphoricons.regular.ShieldCheck
import com.adamglin.phosphoricons.regular.Trash
import com.adamglin.phosphoricons.regular.Wrench
import com.example.mcp.McpManager
import com.example.mcp.McpServerConfig
import com.example.mcp.McpServerPreset
import com.example.mcp.McpTransport
import com.example.settings.ObscuraMode
import com.example.tools.ObscuraFetchEngine
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalSwissTokens
import com.example.ui.theme.SwissGeometry

@Composable
fun McpManagerSheet(
    servers: List<McpServerConfig>,
    isSyncing: Boolean,
    hasTokenForServer: (String) -> Boolean,
    onDismiss: () -> Unit,
    onSaveServer: (
        existingId: String?,
        name: String,
        url: String,
        transport: McpTransport,
        authHeaderName: String,
        authToken: String?,
        enabled: Boolean
    ) -> Unit,
    onToggleServer: (String, Boolean) -> Unit,
    onSyncServer: (String) -> Unit,
    onDeleteServer: (String) -> Unit
) {
    val tokens = LocalSwissTokens.current
    var editingServer by remember { mutableStateOf<McpServerConfig?>(null) }
    var presetForNew by remember { mutableStateOf<McpServerPreset?>(null) }
    var showServerDialog by remember { mutableStateOf(false) }

    Fluent2BottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SwissGeometry.screenPadding)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MCP Servers",
                        style = MaterialTheme.typography.headlineSmall,
                        color = tokens.primaryText
                    )
                    val totalTools = servers.filter { it.enabled }.sumOf { it.tools.size }
                    Text(
                        text = "${servers.count { it.enabled }} enabled, $totalTools tools",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.secondaryText
                    )
                }
                SwissPrimaryButton(
                    text = "Add MCP",
                    icon = PhosphorIcons.Regular.Plus,
                    onClick = {
                        editingServer = null
                        presetForNew = null
                        showServerDialog = true
                    },
                    modifier = Modifier.testTag("mcp_add_server_button")
                )
            }

            // Quick Presets Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                McpManager.builtInPresets.forEach { preset ->
                    Fluent2Chip(
                        label = preset.name,
                        selected = false,
                        onClick = {
                            editingServer = null
                            presetForNew = preset
                            showServerDialog = true
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = PhosphorIcons.Regular.PlugsConnected,
                                contentDescription = null,
                                tint = tokens.secondaryText,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    )
                }
            }

            if (servers.isEmpty()) {
                SwissSurfaceCard {
                    Text(
                        text = "No MCP Servers Configured",
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.primaryText
                    )
                    Text(
                        text = "Connect any Streamable HTTP or SSE Model Context Protocol server (such as Obscura MCP, GitHub MCP, or self-hosted endpoints) to give agents external tools & resources.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.secondaryText
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 430.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(servers, key = { it.id }) { server ->
                        McpServerCard(
                            server = server,
                            hasToken = hasTokenForServer(server.id),
                            isSyncing = isSyncing,
                            onToggle = { enabled -> onToggleServer(server.id, enabled) },
                            onSync = { onSyncServer(server.id) },
                            onEdit = {
                                editingServer = server
                                presetForNew = null
                                showServerDialog = true
                            },
                            onDelete = { onDeleteServer(server.id) }
                        )
                    }
                }
            }
        }
    }

    if (showServerDialog) {
        McpServerEditorDialog(
            initial = editingServer,
            preset = presetForNew,
            hasStoredToken = editingServer?.let { hasTokenForServer(it.id) } ?: false,
            onDismiss = { showServerDialog = false },
            onSave = { name, url, transport, headerName, token, enabled ->
                onSaveServer(
                    editingServer?.id,
                    name,
                    url,
                    transport,
                    headerName,
                    token,
                    enabled
                )
                showServerDialog = false
            }
        )
    }
}

@Composable
private fun McpServerCard(
    server: McpServerConfig,
    hasToken: Boolean,
    isSyncing: Boolean,
    onToggle: (Boolean) -> Unit,
    onSync: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = LocalSwissTokens.current
    var expanded by rememberSaveable(server.id) { mutableStateOf(false) }

    Surface(
        color = if (server.enabled) tokens.surface1 else tokens.surface2,
        shape = RoundedCornerShape(SwissGeometry.radiusStandard),
        border = BorderStroke(
            width = SwissGeometry.borderWidth,
            color = when {
                server.lastError != null -> tokens.error.copy(alpha = 0.55f)
                server.enabled -> tokens.primaryAccent.copy(alpha = 0.45f)
                else -> tokens.border
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = server.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        SwissBadge(
                            text = server.transport.label,
                            textColor = tokens.secondaryAccent
                        )
                    }
                    Text(
                        text = server.url,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = tokens.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Fluent2Switch(
                    checked = server.enabled,
                    onCheckedChange = onToggle
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SwissBadge(
                        text = "${server.tools.size} tools",
                        textColor = if (server.tools.isNotEmpty()) tokens.success else tokens.mutedText
                    )
                    if (server.resources.isNotEmpty()) {
                        SwissBadge(
                            text = "${server.resources.size} res",
                            textColor = tokens.primaryAccent
                        )
                    }
                    Icon(
                        imageVector = if (hasToken) PhosphorIcons.Regular.LockSimple else PhosphorIcons.Regular.Key,
                        contentDescription = if (hasToken) "Token saved" else "No token",
                        tint = if (hasToken) tokens.success else tokens.mutedText,
                        modifier = Modifier.size(14.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onSync,
                        enabled = !isSyncing,
                        modifier = Modifier.size(36.dp)
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = tokens.primaryAccent
                            )
                        } else {
                            Icon(
                                imageVector = PhosphorIcons.Regular.ArrowsClockwise,
                                contentDescription = "Sync MCP tools",
                                tint = tokens.primaryAccent,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = PhosphorIcons.Regular.PencilSimple,
                            contentDescription = "Edit MCP server",
                            tint = tokens.secondaryText,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = PhosphorIcons.Regular.Trash,
                            contentDescription = "Delete MCP server",
                            tint = tokens.error,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    if (server.tools.isNotEmpty() || server.resources.isNotEmpty()) {
                        IconButton(onClick = { expanded = !expanded }, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = if (expanded) PhosphorIcons.Regular.CaretUp else PhosphorIcons.Regular.CaretDown,
                                contentDescription = "Toggle discovered MCP capabilities",
                                tint = tokens.secondaryText,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }

            if (!server.lastError.isNullOrBlank()) {
                Text(
                    text = server.lastError,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.error
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SwissDivider()
                    if (server.serverName.isNotBlank()) {
                        Text(
                            text = "Remote: ${server.serverName} ${server.serverVersion} (${server.protocolVersion})",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.mutedText
                        )
                    }
                    server.tools.forEach { tool ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Regular.Wrench,
                                contentDescription = null,
                                tint = tokens.primaryAccent,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(13.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tool.qualifiedName,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                    color = tokens.primaryText
                                )
                                Text(
                                    text = tool.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.secondaryText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun McpServerEditorDialog(
    initial: McpServerConfig?,
    preset: McpServerPreset?,
    hasStoredToken: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        url: String,
        transport: McpTransport,
        authHeaderName: String,
        authToken: String?,
        enabled: Boolean
    ) -> Unit
) {
    val tokens = LocalSwissTokens.current
    var name by rememberSaveable { mutableStateOf(initial?.name ?: preset?.name.orEmpty()) }
    var url by rememberSaveable { mutableStateOf(initial?.url ?: preset?.url ?: "https://") }
    var transport by rememberSaveable { mutableStateOf(initial?.transport ?: preset?.transport ?: McpTransport.AUTO) }
    var headerName by rememberSaveable {
        mutableStateOf(initial?.authHeaderName ?: preset?.authHeaderName ?: "Authorization")
    }
    var authToken by rememberSaveable { mutableStateOf("") }
    var enabled by rememberSaveable { mutableStateOf(initial?.enabled ?: true) }

    Fluent2Dialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initial != null) "Edit MCP Server" else "Connect MCP Server",
                style = MaterialTheme.typography.titleLarge,
                color = tokens.primaryText
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Fluent2TextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Server Name",
                    placeholder = "Obscura MCP",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Fluent2TextField(
                    value = url,
                    onValueChange = { url = it },
                    label = "MCP Endpoint URL",
                    placeholder = "https://mcp.example.com/mcp",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Transport", style = MaterialTheme.typography.labelMedium, color = tokens.secondaryText)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    McpTransport.entries.forEach { t ->
                        Fluent2Chip(
                            label = t.label,
                            selected = transport == t,
                            onClick = { transport = t }
                        )
                    }
                }
                Fluent2TextField(
                    value = headerName,
                    onValueChange = { headerName = it },
                    label = "Auth Header Name",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Fluent2TextField(
                    value = authToken,
                    onValueChange = { authToken = it },
                    label = if (hasStoredToken) "Bearer / API Token (leave blank to keep)" else "Bearer / API Token (Optional)",
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Enable Server Tools", style = MaterialTheme.typography.bodyMedium, color = tokens.primaryText)
                    Fluent2Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
            }
        },
        confirmButton = {
            SwissPrimaryButton(
                text = if (initial != null) "Save & Sync" else "Connect & Sync",
                enabled = url.trim().length > 8,
                onClick = {
                    onSave(
                        name,
                        url,
                        transport,
                        headerName,
                        authToken.takeIf { it.isNotBlank() },
                        enabled
                    )
                },
                modifier = Modifier.testTag("mcp_save_server_confirm")
            )
        },
        dismissButton = {
            SwissOutlinedButton(text = "Cancel", onClick = onDismiss)
        }
    )
}

@Composable
fun ObscuraConfigDialog(
    currentMode: ObscuraMode,
    currentEndpointUrl: String,
    currentStealth: Boolean,
    currentBlockTrackers: Boolean,
    hasStoredToken: Boolean,
    isTesting: Boolean,
    testOutput: String?,
    onDismiss: () -> Unit,
    onSave: (
        mode: ObscuraMode,
        endpointUrl: String,
        token: String?,
        stealth: Boolean,
        blockTrackers: Boolean
    ) -> Unit,
    onTestFetch: (url: String) -> Unit
) {
    val tokens = LocalSwissTokens.current
    var mode by rememberSaveable { mutableStateOf(currentMode) }
    var endpointUrl by rememberSaveable { mutableStateOf(currentEndpointUrl) }
    var tokenInput by rememberSaveable { mutableStateOf("") }
    var stealth by rememberSaveable { mutableStateOf(currentStealth) }
    var blockTrackers by rememberSaveable { mutableStateOf(currentBlockTrackers) }
    var testTargetUrl by rememberSaveable { mutableStateOf("https://example.com") }

    Fluent2Dialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = PhosphorIcons.Regular.Browser,
                    contentDescription = null,
                    tint = tokens.primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Obscura Web Engine",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.primaryText
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "JS-rendered DOM-to-Markdown extraction with optional stealth masking and tracker blocking.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.secondaryText
                )

                Text("Engine Mode", style = MaterialTheme.typography.labelMedium, color = tokens.primaryText)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ObscuraMode.entries.forEach { item ->
                        Fluent2Chip(
                            label = item.label,
                            selected = mode == item,
                            onClick = { mode = item }
                        )
                    }
                }
                Text(
                    text = mode.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.mutedText
                )

                Fluent2TextField(
                    value = endpointUrl,
                    onValueChange = { endpointUrl = it },
                    label = "Remote Obscura CDP / HTTP URL (Optional)",
                    placeholder = ObscuraFetchEngine.DEFAULT_OBSCURA_CLOUD_CDP,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Fluent2TextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = if (hasStoredToken) "Obscura Token (saved; enter to replace)" else "Obscura API Token (Optional)",
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.Regular.ShieldCheck,
                            contentDescription = null,
                            tint = tokens.primaryAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text("Stealth Fingerprint Masking", style = MaterialTheme.typography.bodySmall, color = tokens.primaryText)
                    }
                    Fluent2Switch(checked = stealth, onCheckedChange = { stealth = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Block Trackers & Ads", style = MaterialTheme.typography.bodySmall, color = tokens.primaryText)
                    Fluent2Switch(checked = blockTrackers, onCheckedChange = { blockTrackers = it })
                }

                SwissDivider()
                Fluent2TextField(
                    value = testTargetUrl,
                    onValueChange = { testTargetUrl = it },
                    label = "Verify Obscura Fetch URL",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    SwissOutlinedButton(
                        text = if (isTesting) "Fetching..." else "Test Fetch",
                        icon = PhosphorIcons.Regular.Play,
                        onClick = {
                            onSave(mode, endpointUrl, tokenInput.takeIf { it.isNotBlank() }, stealth, blockTrackers)
                            onTestFetch(testTargetUrl)
                        }
                    )
                }

                if (!testOutput.isNullOrBlank()) {
                    Surface(
                        color = tokens.surface2,
                        shape = RoundedCornerShape(SwissGeometry.radiusSmall),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = testOutput.take(600),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = tokens.secondaryText,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            SwissPrimaryButton(
                text = "Save",
                icon = PhosphorIcons.Regular.CheckCircle,
                onClick = {
                    onSave(mode, endpointUrl, tokenInput.takeIf { it.isNotBlank() }, stealth, blockTrackers)
                    onDismiss()
                }
            )
        },
        dismissButton = {
            SwissOutlinedButton(text = "Close", onClick = onDismiss)
        }
    )
}
