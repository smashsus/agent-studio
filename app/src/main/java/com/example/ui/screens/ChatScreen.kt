package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Fill
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.Circle
import com.adamglin.phosphoricons.regular.CircleNotch
import com.adamglin.phosphoricons.fill.CheckCircle
import com.adamglin.phosphoricons.fill.PushPin
import com.adamglin.phosphoricons.regular.ArrowDown
import com.adamglin.phosphoricons.regular.ArrowLeft
import com.adamglin.phosphoricons.regular.CaretDown
import com.adamglin.phosphoricons.regular.ChatsCircle
import com.adamglin.phosphoricons.regular.Folder
import com.adamglin.phosphoricons.regular.Plus
import com.adamglin.phosphoricons.regular.Wrench
import com.example.authentication.ProviderMode
import com.example.database.ConversationSummary
import com.example.skills.ActivatedSkillInfo
import com.example.ui.MainViewModel
import com.example.ui.components.AgentManagerSheet
import com.example.ui.components.ApprovalCheckpointPanel
import com.example.ui.components.AssistantEditorialMessage
import com.example.ui.components.ChatHistorySheet
import com.example.ui.components.ContextMateSheet
import com.example.ui.components.GeminiChatInputArea
import com.example.live.LiveOverlayService
import com.example.ui.components.GlassDrawerToggleButton
import com.example.ui.components.LiveExecutionProgressCard
import com.example.ui.components.LocalContextWindowSheet
import com.example.ui.components.LocalGlassDrawerOpener
import com.example.ui.components.ModelSelectorSheet
import com.example.ui.components.SwarmConfigSheet
import com.example.ui.components.SwissDivider
import com.example.ui.components.SystemNoticeRow
import com.example.ui.components.ToolExecutionRow
import com.example.ui.components.UserMessageBubble
import com.example.ui.components.WebBridgePanel
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalSwissTokens
import com.example.ui.theme.liquidGlassSurface
import com.example.ui.theme.SwissGeometry
import com.example.ui.theme.SwissMotion
import com.example.ui.theme.glassChromeBlur
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

private class DraftHolder(var text: String)

@Composable
fun ChatScreen(
    viewModel: MainViewModel,
    initialDraft: String,
    onBack: (() -> Unit)? = null,
    onNavigateToAuth: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSwissTokens.current
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val summaries by viewModel.conversationSummaries.collectAsStateWithLifecycle()
    val activeId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val executionState by viewModel.executionState.collectAsStateWithLifecycle()
    val todos by viewModel.todos.collectAsStateWithLifecycle()
    val preferredMode by viewModel.preferredMode.collectAsStateWithLifecycle()
    val toolDefinitions by viewModel.toolDefinitions.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val pendingAttachment by viewModel.pendingAttachment.collectAsStateWithLifecycle()
    val savedProviders by viewModel.savedProviders.collectAsStateWithLifecycle()
    val activeProviderId by viewModel.activeProviderId.collectAsStateWithLifecycle()
    val isFetchingModels by viewModel.isFetchingModels.collectAsStateWithLifecycle()
    val agentProfiles by viewModel.agentProfiles.collectAsStateWithLifecycle()
    val activeAgentId by viewModel.activeAgentId.collectAsStateWithLifecycle()
    val swarmConfig by viewModel.swarmConfig.collectAsStateWithLifecycle()
    val contextMateBundle by viewModel.contextMateBundle.collectAsStateWithLifecycle()
    val contextStageState by viewModel.contextStageState.collectAsStateWithLifecycle()
    val contextFiles by viewModel.contextFiles.collectAsStateWithLifecycle()
    val lastActivatedSkills by viewModel.lastActivatedSkills.collectAsStateWithLifecycle()
    val gitHubContextAttachments by viewModel.gitHubContextAttachments.collectAsStateWithLifecycle()

    val draftHolder = remember(initialDraft) { DraftHolder(initialDraft) }
    var externalDraftUpdate by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var forceScrollTrigger by remember { mutableIntStateOf(0) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showAgentSheet by remember { mutableStateOf(false) }
    var showModelSheet by remember { mutableStateOf(false) }
    var showSwarmSheet by remember { mutableStateOf(false) }
    var showContextMateSheet by remember { mutableStateOf(false) }
    var showLocalContextSheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val chatHazeState = remember { HazeState() }
    val density = LocalDensity.current
    var topChromeHeightPx by remember { mutableIntStateOf(0) }
    var bottomChromeHeightPx by remember { mutableIntStateOf(0) }
    val topChromeDp = with(density) { topChromeHeightPx.toDp() }
    val bottomChromeDp = with(density) { bottomChromeHeightPx.toDp() }

    val isNearBottom by remember {
        derivedStateOf {
            !listState.canScrollForward ||
                (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= (messages.lastIndex - 1)
        }
    }

    val showScrollToBottom by remember {
        derivedStateOf {
            messages.isNotEmpty() && listState.canScrollForward
        }
    }

    LaunchedEffect(activeId) {
        if (messages.isNotEmpty()) {
            val targetIdx = if (executionState.isRunning) messages.size else messages.lastIndex
            listState.scrollToItem(targetIdx.coerceAtLeast(0))
        }
    }

    LaunchedEffect(messages.size, executionState.isRunning) {
        if (messages.isNotEmpty() && isNearBottom) {
            val targetIdx = if (executionState.isRunning) messages.size else messages.lastIndex
            listState.animateScrollToItem(targetIdx.coerceAtLeast(0))
        }
    }

    LaunchedEffect(forceScrollTrigger) {
        if (forceScrollTrigger > 0 && messages.isNotEmpty()) {
            val targetIdx = if (executionState.isRunning) messages.size else messages.lastIndex
            listState.animateScrollToItem(targetIdx.coerceAtLeast(0))
        }
    }

    val attachLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.attachUri(uri)
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                val updated = if (draftHolder.text.isBlank()) spoken else "${draftHolder.text} $spoken"
                draftHolder.text = updated
                externalDraftUpdate = System.nanoTime() to updated
            }
        }
    }

    val launchVoiceRecognizer = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your prompt")
        }
        runCatching { speechLauncher.launch(intent) }.onFailure {
            viewModel.postMessage("Speech recognition unavailable on this device.")
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchVoiceRecognizer()
        else viewModel.postMessage("Microphone permission is required for voice input.")
    }

    var pendingLiveStart by remember { mutableStateOf(false) }
    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        if (pendingLiveStart) {
            pendingLiveStart = false
            if (Settings.canDrawOverlays(context)) {
                LiveOverlayService.start(context)
            } else {
                viewModel.postMessage("Display over other apps permission is required for Live overlay.")
            }
        }
    }
    val liveMicLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Live starts either way; voice input just stays off if the mic is denied.
        LiveOverlayService.start(context)
    }
    val startLiveMode = {
        when {
            !settings.accessibilityUserConsent -> {
                viewModel.postMessage("Enable On-Demand Screen Interaction in Settings before starting Live.")
            }
            !Settings.canDrawOverlays(context) -> {
                pendingLiveStart = true
                runCatching {
                    overlayPermissionLauncher.launch(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                    )
                }.onFailure {
                    pendingLiveStart = false
                    viewModel.postMessage("Open Settings > Apps > Special access > Display over other apps and allow Agent Studio.")
                }
            }
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED -> {
                liveMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
            else -> {
                LiveOverlayService.start(context)
            }
        }
        Unit
    }

    val activeSummary = remember(summaries, activeId) {
        summaries.firstOrNull { it.id == activeId }
    }

    val activeAgent = remember(agentProfiles, activeAgentId) {
        agentProfiles.firstOrNull { it.id == activeAgentId } ?: agentProfiles.firstOrNull()
    }
    val effectiveModelId = activeAgent?.preferredModelId?.takeIf { it.isNotBlank() } ?: settings.modelId

    val runtimeLabel = if (preferredMode == ProviderMode.WEB_SESSION) {
        "Web Session"
    } else {
        effectiveModelId.ifBlank { "Pick Model" }
    }

    val stagedContextCount = contextStageState.includedExcerpts.size
    val githubAttachmentLabel = remember(gitHubContextAttachments) {
        when (gitHubContextAttachments.size) {
            0 -> null
            1 -> gitHubContextAttachments.first().let { "${it.repoFullName}: ${it.path}" }
            else -> "${gitHubContextAttachments.size} files (${gitHubContextAttachments.first().repoFullName})"
        }
    }
    val lastUserContent = remember(messages) {
        messages.lastOrNull { it.role == "USER" }?.content
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .imePadding()
    ) {
        // Dedicated Scrollable Message Viewport (hazeSource sits behind floating top bar & composer)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(chatHazeState)
        ) {
            if (messages.isEmpty() && !executionState.isRunning) {
                EmptyChatConversationState(
                    runtimeLabel = runtimeLabel,
                    rawChatMode = settings.rawChatMode,
                    stagedContextCount = stagedContextCount,
                    onOpenLocalContextWindow = {
                        viewModel.refreshLocalContext()
                        showLocalContextSheet = true
                    },
                    onSelectSuggestion = { suggestion ->
                        draftHolder.text = suggestion
                        externalDraftUpdate = System.nanoTime() to suggestion
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = SwissGeometry.screenPadding,
                            end = SwissGeometry.screenPadding,
                            top = topChromeDp,
                            bottom = bottomChromeDp
                        )
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .drawWithContent {
                            drawContent()
                            val fadePx = 16.dp.toPx()
                            val h = size.height
                            if (h > fadePx * 3f) {
                                val topStop = (fadePx / h).coerceIn(0.01f, 0.2f)
                                val bottomStop = (1f - (fadePx / h)).coerceIn(0.8f, 0.99f)
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        topStop to Color.Black,
                                        bottomStop to Color.Black,
                                        1f to Color.Transparent
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                            }
                        }
                        .testTag("chat_message_list"),
                    contentPadding = PaddingValues(
                        start = SwissGeometry.screenPadding,
                        end = SwissGeometry.screenPadding,
                        top = topChromeDp + 12.dp,
                        bottom = bottomChromeDp + 12.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        when (msg.role) {
                            "USER" -> UserMessageBubble(
                                message = msg,
                                onCopy = { viewModel.copyToClipboard("Prompt", msg.content) },
                                onEdit = {
                                    draftHolder.text = msg.content
                                    externalDraftUpdate = System.nanoTime() to msg.content
                                }
                            )
                            "TOOL" -> ToolExecutionRow(
                                message = msg,
                                onCopy = { viewModel.copyToClipboard("Tool Output", msg.content) },
                                onPreviewArtifact = { path -> viewModel.openHtmlPreviewFromPath(path) }
                            )
                            "SYSTEM" -> SystemNoticeRow(message = msg)
                            else -> AssistantEditorialMessage(
                                message = msg,
                                modelLabel = settings.modelId,
                                onCopy = { viewModel.copyToClipboard("Agent Output", msg.content) },
                                onCopyCode = { code -> viewModel.copyToClipboard("Code", code) },
                                onShare = { viewModel.shareText(msg.content) },
                                onRegenerate = lastUserContent?.let { prompt ->
                                    {
                                        forceScrollTrigger++
                                        viewModel.sendPrompt(prompt)
                                    }
                                },
                                onPreviewArtifact = { path -> viewModel.openHtmlPreviewFromPath(path) }
                            )
                        }
                    }

                    if (executionState.isRunning) {
                        item(key = "live_progress") {
                            LiveExecutionProgressCard(executionState = executionState)
                        }
                    }
                }
            }
        }

        // Subtle Floating Scroll-to-Bottom Pill Button
        AnimatedVisibility(
            visible = showScrollToBottom,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomChromeDp + 10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(SwissGeometry.minTouchTarget)
                    .clip(CircleShape)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        scope.launch {
                            if (messages.isNotEmpty()) {
                                listState.animateScrollToItem(messages.lastIndex)
                            }
                        }
                    }
                    .testTag("chat_scroll_to_bottom_button")
            ) {
                Surface(
                    shape = CircleShape,
                    color = tokens.surface1,
                    border = BorderStroke(SwissGeometry.borderWidth, tokens.border),
                    shadowElevation = if (tokens.isDark) 0.dp else 6.dp,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = PhosphorIcons.Regular.ArrowDown,
                            contentDescription = "Scroll to latest message",
                            tint = tokens.primaryAccent,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }

        // Floating Top Chrome (Blurred Top Bar + Optional Approval/Bridge/Skill Strips)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .onSizeChanged { topChromeHeightPx = it.height }
        ) {
            ChatTopBar(
                activeSummary = activeSummary,
                agentHandle = activeAgent?.handle ?: "@build",
                runtimeLabel = runtimeLabel,
                modelMissing = preferredMode != ProviderMode.WEB_SESSION && effectiveModelId.isBlank(),
                rawChatMode = settings.rawChatMode,
                planMode = settings.planMode,
                stagedContextCount = stagedContextCount,
                swarmEnabled = swarmConfig.enabled,
                swarmAgentCount = swarmConfig.members.size,
                contextMateEnabled = settings.contextMateEnabled,
                contextMateLinkedCount = contextMateBundle?.matchedChats?.size ?: 0,
                contextMateTargetCount = settings.contextMateChatCount,
                hazeState = chatHazeState,
                onBack = onBack,
                onToggleRawChatMode = {
                    // OpenCode-style cycle: Build -> Plan -> Chat -> Build
                    when {
                        settings.planMode -> {
                            viewModel.setPlanMode(false)
                            viewModel.setRawChatMode(true)
                        }
                        settings.rawChatMode -> {
                            viewModel.setRawChatMode(false)
                            viewModel.setPlanMode(false)
                        }
                        else -> viewModel.setPlanMode(true)
                    }
                },
                onOpenLocalContextWindow = {
                    val currentDraft = draftHolder.text
                    if (currentDraft.isNotBlank() && settings.localContextAutoRetrieve) {
                        viewModel.prepareLocalContextForDraft(currentDraft)
                    } else {
                        viewModel.refreshLocalContext()
                    }
                    showLocalContextSheet = true
                },
                onOpenHistory = { showHistorySheet = true },
                onOpenAgents = { showAgentSheet = true },
                onOpenModels = { showModelSheet = true },
                onOpenSwarm = { showSwarmSheet = true },
                onOpenContextMate = {
                    viewModel.refreshContextMate()
                    showContextMateSheet = true
                },
                onNewThread = { viewModel.createNewConversation() },
                onStartLive = startLiveMode
            )

            AnimatedVisibility(
                visible = lastActivatedSkills.isNotEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                ActivatedSkillsStrip(skills = lastActivatedSkills)
            }

            AnimatedVisibility(
                visible = executionState.pendingApproval != null,
                enter = fadeIn(tween(SwissMotion.fadeDurationMs, easing = SwissMotion.standardEasing)) +
                    expandVertically(tween(SwissMotion.expandDurationMs)),
                exit = fadeOut(tween(SwissMotion.fadeDurationMs)) +
                    shrinkVertically(tween(SwissMotion.expandDurationMs))
            ) {
                executionState.pendingApproval?.let { pending ->
                    ApprovalCheckpointPanel(
                        toolName = pending.toolCall.toolName,
                        argumentsJson = pending.toolCall.argumentsJson,
                        reason = pending.reason,
                        onApprove = { viewModel.resolveApproval(true) },
                        onDecline = { viewModel.resolveApproval(false) },
                        modifier = Modifier.padding(horizontal = SwissGeometry.screenPadding, vertical = 8.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = executionState.pendingWebBridge != null,
                enter = fadeIn(tween(SwissMotion.fadeDurationMs, easing = SwissMotion.standardEasing)) +
                    expandVertically(tween(SwissMotion.expandDurationMs)),
                exit = fadeOut(tween(SwissMotion.fadeDurationMs)) +
                    shrinkVertically(tween(SwissMotion.expandDurationMs))
            ) {
                executionState.pendingWebBridge?.let { bridge ->
                    WebBridgePanel(
                        preparedPrompt = bridge.preparedPrompt,
                        explanation = bridge.explanation,
                        hasSuggestedLocalTools = bridge.hasSuggestedLocalTools,
                        onCopyAndOpenAuth = {
                            viewModel.copyToClipboard("Agent Bridge Prompt", bridge.preparedPrompt)
                            onNavigateToAuth()
                        },
                        onRunLocalTools = { viewModel.runWebBridgeLocalTools() },
                        onSubmitWebReply = { reply -> viewModel.submitWebBridgeReply(reply) },
                        modifier = Modifier.padding(horizontal = SwissGeometry.screenPadding, vertical = 8.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = todos.isNotEmpty(),
                enter = fadeIn(tween(SwissMotion.fadeDurationMs)) + expandVertically(tween(SwissMotion.expandDurationMs)),
                exit = fadeOut(tween(SwissMotion.fadeDurationMs)) + shrinkVertically(tween(SwissMotion.expandDurationMs))
            ) {
                TodoChecklistPanel(
                    todos = todos,
                    onClear = { viewModel.clearTodos() },
                    modifier = Modifier.padding(horizontal = SwissGeometry.screenPadding, vertical = 6.dp)
                )
            }
        }

        // Isolated Frosted Glass Material 3 Input Area (typing here does not recompose ChatScreen or LazyColumn)
        IsolatedChatComposer(
            initialDraft = initialDraft,
            draftHolder = draftHolder,
            externalDraftUpdate = externalDraftUpdate,
            placeholder = when {
                preferredMode == ProviderMode.WEB_SESSION -> "Message Web Session..."
                settings.rawChatMode -> "Message ${effectiveModelId.ifBlank { "Model" }} (Raw Chat)..."
                settings.planMode -> "Plan a change (read-only investigation)..."
                swarmConfig.enabled -> "Ask ${swarmConfig.members.size}-agent Swarm..."
                else -> "Ask ${effectiveModelId.ifBlank { activeAgent?.name ?: "Agent" }} to build..."
            },
            isRunning = executionState.isRunning,
            pendingAttachment = pendingAttachment,
            onClearAttachment = { viewModel.clearAttachment() },
            onAttach = {
                attachLauncher.launch(
                    arrayOf("application/pdf", "text/plain", "text/markdown", "application/json", "text/*")
                )
            },
            onVoice = {
                if (viewModel.hasRecordAudioPermission()) launchVoiceRecognizer()
                else audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            onSendPrompt = { prompt ->
                forceScrollTrigger++
                viewModel.sendPrompt(prompt)
            },
            onScheduleBackground = { prompt ->
                viewModel.scheduleBackgroundMission(prompt)
            },
            onStop = { viewModel.stopExecution() },
            githubAttachmentLabel = githubAttachmentLabel,
            onClearGitHubAttachment = { viewModel.clearGitHubAttachment() },
            rawChatMode = settings.rawChatMode,
            hazeState = chatHazeState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .onSizeChanged { bottomChromeHeightPx = it.height }
        )
    }

    if (showLocalContextSheet) {
        LocalContextWindowSheet(
            draftQuery = draftHolder.text,
            stageState = contextStageState,
            contextFiles = contextFiles,
            autoRetrieveEnabled = settings.localContextAutoRetrieve,
            tokenBudget = settings.localContextTokenBudget,
            maxDocs = settings.localContextMaxDocs,
            onDismiss = { showLocalContextSheet = false },
            onUpdatePreferences = { auto, budget, max ->
                viewModel.setLocalContextPreferences(auto, budget, max)
            },
            onRefreshForDraft = { query -> viewModel.prepareLocalContextForDraft(query) },
            onEditExcerpt = { id, content -> viewModel.editStagedExcerpt(id, content) },
            onSaveExcerptToDisk = { id -> viewModel.saveStagedExcerptToDisk(id) },
            onToggleIncludeExcerpt = { id -> viewModel.toggleIncludeStagedExcerpt(id) },
            onRemoveExcerpt = { id -> viewModel.removeStagedExcerpt(id) },
            onTogglePinFile = { path -> viewModel.togglePinContextFile(path) },
            onSearchSections = { query -> viewModel.searchContextSections(query) },
            onAddSection = { section -> viewModel.addContextSectionToStage(section) },
            onAddFile = { path -> viewModel.addContextFileToStage(path) },
            onClearStaged = { viewModel.clearStagedContext() }
        )
    }

    if (showHistorySheet) {
        ChatHistorySheet(
            summaries = summaries,
            activeConversationId = activeId,
            onDismiss = { showHistorySheet = false },
            onSelectConversation = { id -> viewModel.selectConversation(id) },
            onNewConversation = { viewModel.createNewConversation() },
            onRenameConversation = { id, title -> viewModel.renameConversation(id, title) },
            onTogglePinConversation = { id, pinned -> viewModel.togglePinConversation(id, pinned) },
            onClearConversation = { id -> viewModel.clearConversationMessages(id) },
            onExportConversation = { id -> viewModel.exportConversationMarkdown(id) },
            onDeleteConversation = { id -> viewModel.deleteConversation(id) }
        )
    }

    if (showAgentSheet) {
        AgentManagerSheet(
            agents = agentProfiles,
            activeAgentId = activeAgentId,
            allTools = toolDefinitions,
            providers = savedProviders,
            onDismiss = { showAgentSheet = false },
            onSelectAgent = { id -> viewModel.selectAgent(id) },
            onInstallCatalogAgent = { id -> viewModel.installCatalogAgent(id, activate = true) },
            onSaveAgent = { existingId, name, handle, desc, prompt, modelId, provId, tools, disableAll ->
                viewModel.saveOrUpdateAgent(
                    existingId = existingId,
                    name = name,
                    handle = handle,
                    description = desc,
                    systemPrompt = prompt,
                    preferredModelId = modelId,
                    allowedTools = tools,
                    disableAllTools = disableAll,
                    activate = true,
                    preferredProviderId = provId
                )
            },
            onInstallFromSpec = { raw -> viewModel.installAgentFromSpec(raw) },
            onUninstallAgent = { id -> viewModel.uninstallAgent(id) }
        )
    }

    if (showModelSheet) {
        ModelSelectorSheet(
            providers = savedProviders,
            activeProviderId = activeProviderId,
            activeModelId = effectiveModelId,
            isFetchingModels = isFetchingModels,
            onDismiss = { showModelSheet = false },
            onActivateProvider = { id -> viewModel.activateSavedProvider(id) },
            onFetchModels = { id -> viewModel.fetchModelsForProvider(id) },
            onSelectModel = { provId, mId -> viewModel.selectModelIdForProvider(provId, mId) },
            onRemoveModel = { provId, mId -> viewModel.removeModelIdFromProvider(provId, mId) },
            onOpenEndpoints = onNavigateToAuth
        )
    }

    if (showSwarmSheet) {
        SwarmConfigSheet(
            swarmConfig = swarmConfig,
            agents = agentProfiles,
            providers = savedProviders,
            onDismiss = { showSwarmSheet = false },
            onSetEnabled = { viewModel.setSwarmEnabled(it) },
            onSetAgentCount = { viewModel.setSwarmAgentCount(it) },
            onSetCritiqueRounds = { viewModel.setSwarmCritiqueRounds(it) },
            onAddMember = { agentId, provId, modelOv, roleNote ->
                viewModel.addSwarmMember(agentId, provId, modelOv, roleNote)
            },
            onUpdateMember = { slotId, agentId, provId, modelOv, roleNote ->
                viewModel.updateSwarmMember(slotId, agentId, provId, modelOv, roleNote)
            },
            onRemoveMember = { viewModel.removeSwarmMember(it) },
            onResetDefaults = { viewModel.resetSwarmDefaults() }
        )
    }

    if (showContextMateSheet) {
        ContextMateSheet(
            enabled = settings.contextMateEnabled,
            chatDepth = settings.contextMateChatCount,
            activeModelId = effectiveModelId,
            bundle = contextMateBundle,
            onDismiss = { showContextMateSheet = false },
            onToggleEnabled = { viewModel.setContextMatePreferences(it, settings.contextMateChatCount) },
            onSelectChatDepth = { depth -> viewModel.setContextMatePreferences(true, depth) },
            onOpenConversation = { convId -> viewModel.selectConversation(convId) }
        )
    }
}

@Composable
private fun ChatTopBar(
    activeSummary: ConversationSummary?,
    agentHandle: String,
    runtimeLabel: String,
    modelMissing: Boolean,
    rawChatMode: Boolean,
    planMode: Boolean,
    stagedContextCount: Int,
    swarmEnabled: Boolean,
    swarmAgentCount: Int,
    contextMateEnabled: Boolean,
    contextMateLinkedCount: Int,
    contextMateTargetCount: Int,
    hazeState: HazeState? = null,
    onBack: (() -> Unit)?,
    onToggleRawChatMode: () -> Unit,
    onOpenLocalContextWindow: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenAgents: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenSwarm: () -> Unit,
    onOpenContextMate: () -> Unit,
    onNewThread: () -> Unit,
    onStartLive: () -> Unit
) {
    val tokens = LocalSwissTokens.current
    val openDrawer = LocalGlassDrawerOpener.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassChromeBlur(hazeState = hazeState, useSurface2 = false)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(SwissGeometry.minTouchTarget)
                            .testTag("chat_back_button")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.Regular.ArrowLeft,
                            contentDescription = "Back",
                            tint = tokens.primaryText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                } else if (openDrawer != null) {
                    GlassDrawerToggleButton(
                        onClick = openDrawer,
                        testTag = "chat_drawer_toggle_button"
                    )
                    Spacer(Modifier.width(4.dp))
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(horizontal = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onOpenHistory)
                            .padding(vertical = 2.dp)
                            .testTag("chat_thread_title_button")
                    ) {
                        Text(
                            text = activeSummary?.title ?: "New Chat",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (activeSummary?.isPinned == true) {
                            Icon(
                                imageVector = PhosphorIcons.Fill.PushPin,
                                contentDescription = "Pinned",
                                tint = tokens.primaryAccent,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        Icon(
                            imageVector = PhosphorIcons.Regular.CaretDown,
                            contentDescription = "Switch Thread",
                            tint = tokens.secondaryText,
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    // Interactive Mode, Local Context Window, Agent & Model Strip
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        Surface(
                            color = tokens.brandTint,
                            shape = CircleShape,
                            border = BorderStroke(SwissGeometry.borderWidth, tokens.brandBorder),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onToggleRawChatMode)
                                .testTag("chat_raw_mode_toggle")
                        ) {
                            Text(
                                text = when {
                                    rawChatMode -> "Raw Chat"
                                    planMode -> "Plan Mode"
                                    else -> "Build Mode"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.primaryAccent,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }

                        Surface(
                            color = if (stagedContextCount > 0) {
                                tokens.success.copy(alpha = 0.12f)
                            } else {
                                tokens.surface2
                            },
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(
                                SwissGeometry.borderWidth,
                                if (stagedContextCount > 0) tokens.success.copy(alpha = 0.4f) else tokens.border
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onOpenLocalContextWindow)
                                .testTag("chat_local_context_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Regular.Folder,
                                    contentDescription = null,
                                    tint = if (stagedContextCount > 0) tokens.success else tokens.secondaryText,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = if (stagedContextCount > 0) "Local Ctx ($stagedContextCount)" else "Local Ctx",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    fontWeight = if (stagedContextCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (stagedContextCount > 0) tokens.success else tokens.secondaryText,
                                    maxLines = 1
                                )
                            }
                        }

                        Surface(
                            color = if (modelMissing) tokens.warning.copy(alpha = 0.12f) else tokens.primaryAccent.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onOpenModels)
                                .testTag("chat_model_picker_button")
                        ) {
                            Text(
                                text = runtimeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = if (modelMissing) tokens.warning else tokens.primaryAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }

                        if (!rawChatMode) {
                            Surface(
                                color = tokens.secondaryAccent.copy(alpha = 0.10f),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onOpenAgents)
                                    .testTag("chat_agent_picker_button")
                            ) {
                                Text(
                                    text = agentHandle,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.secondaryAccent,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }

                            Surface(
                                color = if (swarmEnabled) tokens.success.copy(alpha = 0.12f) else tokens.surface2,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onOpenSwarm)
                                    .testTag("chat_swarm_picker_button")
                            ) {
                                Text(
                                    text = if (swarmEnabled) "Swarm x$swarmAgentCount" else "Swarm",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    fontWeight = if (swarmEnabled) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (swarmEnabled) tokens.success else tokens.secondaryText,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Surface(
                            color = if (contextMateEnabled) tokens.primaryAccent.copy(alpha = 0.10f) else tokens.surface2,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onOpenContextMate)
                                .testTag("chat_context_mate_button")
                        ) {
                            val label = if (contextMateEnabled) {
                                "Mate $contextMateLinkedCount/$contextMateTargetCount"
                            } else {
                                "Mate Off"
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                fontWeight = if (contextMateEnabled) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (contextMateEnabled) tokens.primaryAccent else tokens.secondaryText,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Surface(
                    color = tokens.primaryAccent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onStartLive)
                        .testTag("chat_live_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(tokens.primaryAccent)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "LIVE",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = tokens.primaryAccent,
                            maxLines = 1
                        )
                    }
                }
                IconButton(
                    onClick = onOpenHistory,
                    modifier = Modifier
                        .size(SwissGeometry.minTouchTarget)
                        .testTag("chat_threads_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.Regular.ChatsCircle,
                        contentDescription = "Threads",
                        tint = tokens.primaryText,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onNewThread,
                    modifier = Modifier
                        .size(SwissGeometry.minTouchTarget)
                        .testTag("chat_new_thread_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.Regular.Plus,
                        contentDescription = "New Chat",
                        tint = tokens.primaryText,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        SwissDivider()
    }
}

@Composable
private fun ActivatedSkillsStrip(
    skills: List<ActivatedSkillInfo>
) {
    val tokens = LocalSwissTokens.current
    Surface(
        color = tokens.surface2,
        border = BorderStroke(SwissGeometry.borderWidth, tokens.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_activated_skills_strip")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = PhosphorIcons.Regular.Wrench,
                contentDescription = null,
                tint = tokens.primaryAccent,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = "Skills active:",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.secondaryText
            )
            skills.forEach { sk ->
                Surface(
                    color = tokens.primaryAccent.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "${sk.name} (${sk.reason})",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = tokens.primaryAccent,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyChatConversationState(
    runtimeLabel: String,
    rawChatMode: Boolean,
    stagedContextCount: Int,
    onOpenLocalContextWindow: () -> Unit,
    onSelectSuggestion: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSwissTokens.current
    val suggestions = if (rawChatMode) {
        listOf(
            "Explain a technical concept clearly",
            "Review or refactor a code snippet",
            "Compare two architectural approaches",
            "Draft clean technical documentation"
        )
    } else {
        listOf(
            "Summarize workspace files",
            "Inspect shell & system tools",
            "Draft a Markdown plan",
            "Build a quick HTML tool"
        )
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (rawChatMode) "New Chat" else "Agent Tools",
            style = MaterialTheme.typography.headlineMedium,
            color = tokens.primaryText,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(6.dp))

        Text(
            text = if (rawChatMode) runtimeLabel else "$runtimeLabel, Tools & Swarm",
            style = MaterialTheme.typography.bodySmall,
            color = tokens.secondaryText,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp)
        )

        Spacer(Modifier.height(14.dp))

        Surface(
            color = tokens.surface1,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(SwissGeometry.borderWidth, tokens.border),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onOpenLocalContextWindow)
                .testTag("empty_open_local_context_button")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = PhosphorIcons.Regular.Folder,
                    contentDescription = null,
                    tint = tokens.primaryAccent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (stagedContextCount > 0) {
                        "Local Context ($stagedContextCount)"
                    } else {
                        "Local Context"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.primaryText
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            suggestions.forEach { suggestion ->
                Surface(
                    color = tokens.surface1,
                    shape = RoundedCornerShape(SwissGeometry.radiusStandard),
                    border = BorderStroke(SwissGeometry.borderWidth, tokens.border),
                    shadowElevation = if (tokens.isDark) 0.dp else 1.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(SwissGeometry.radiusStandard))
                        .clickable { onSelectSuggestion(suggestion) }
                ) {
                    Text(
                        text = suggestion,
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.primaryText,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun IsolatedChatComposer(
    initialDraft: String,
    draftHolder: DraftHolder,
    externalDraftUpdate: Pair<Long, String>?,
    placeholder: String,
    isRunning: Boolean,
    pendingAttachment: com.example.ui.PendingAttachment?,
    onClearAttachment: () -> Unit,
    onAttach: () -> Unit,
    onVoice: () -> Unit,
    onSendPrompt: (String) -> Unit,
    onScheduleBackground: (String) -> Unit,
    onStop: () -> Unit,
    githubAttachmentLabel: String?,
    onClearGitHubAttachment: () -> Unit,
    rawChatMode: Boolean,
    hazeState: HazeState,
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable(initialDraft) { mutableStateOf(initialDraft) }

    LaunchedEffect(externalDraftUpdate) {
        externalDraftUpdate?.let { (_, next) ->
            inputText = next
            draftHolder.text = next
        }
    }

    GeminiChatInputArea(
        inputText = inputText,
        onInputChange = {
            inputText = it
            draftHolder.text = it
        },
        placeholder = placeholder,
        isRunning = isRunning,
        pendingAttachment = pendingAttachment,
        onClearAttachment = onClearAttachment,
        onAttach = onAttach,
        onVoice = onVoice,
        onSend = {
            if (inputText.isNotBlank() || pendingAttachment != null) {
                val prompt = inputText
                inputText = ""
                draftHolder.text = ""
                onSendPrompt(prompt)
            }
        },
        onScheduleBackground = {
            if (inputText.isNotBlank()) {
                val prompt = inputText
                inputText = ""
                draftHolder.text = ""
                onScheduleBackground(prompt)
            }
        },
        onStop = onStop,
        applyNavigationBarsPadding = false,
        inputTestTag = "chat_prompt_input",
        githubAttachmentLabel = githubAttachmentLabel,
        onClearGitHubAttachment = onClearGitHubAttachment,
        rawChatMode = rawChatMode,
        hazeState = hazeState,
        modifier = modifier
    )
}


@Composable
private fun TodoChecklistPanel(
    todos: List<com.example.agent.TodoItem>,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSwissTokens.current
    val done = todos.count { it.status == com.example.agent.TodoStatus.COMPLETED }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassSurface(shape = RoundedCornerShape(22.dp), highlightAlpha = 0.45f)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "TASKS  $done/${todos.size}",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.primaryAccent
            )
            Text(
                text = "Clear",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.secondaryText,
                modifier = Modifier.clickable(onClick = onClear)
            )
        }
        todos.take(8).forEach { item ->
            val doneItem = item.status == com.example.agent.TodoStatus.COMPLETED
            val active = item.status == com.example.agent.TodoStatus.IN_PROGRESS
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = when {
                        doneItem -> PhosphorIcons.Fill.CheckCircle
                        active -> PhosphorIcons.Regular.CircleNotch
                        else -> PhosphorIcons.Regular.Circle
                    },
                    contentDescription = item.status.label,
                    tint = when {
                        doneItem -> tokens.success
                        active -> tokens.primaryAccent
                        else -> tokens.mutedText
                    },
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = item.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (doneItem) tokens.mutedText else tokens.primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (todos.size > 8) {
            Text(
                text = "+${todos.size - 8} more",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.mutedText
            )
        }
    }
}
