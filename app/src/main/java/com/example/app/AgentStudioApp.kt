package com.example.app

import android.app.Application
import android.content.Context
import com.example.agent.AgentController
import com.example.agent.AgentProfileStore
import com.example.agent.ConversationManager
import com.example.agent.SwarmConfigStore
import com.example.agent.SubagentRunner
import com.example.agent.SwarmOrchestrator
import com.example.authentication.AuthManager
import com.example.authentication.KeystoreVault
import com.example.context.LocalContextSearchEngine
import com.example.context.LocalContextStagingManager
import com.example.context.LocalContextStorage
import com.example.database.AppDatabase
import com.example.execution.ErrorRecoveryManager
import com.example.execution.ExecutionMonitor
import com.example.execution.TaskPlanner
import com.example.github.GitHubApiClient
import com.example.github.GitHubAuthManager
import com.example.live.LiveSessionManager
import com.example.mcp.McpClient
import com.example.mcp.McpManager
import com.example.memory.ContextMateManager
import com.example.memory.MemoryManager
import com.example.model.OpenAiCompatibleModelProvider
import com.example.model.WebBridgeProvider
import com.example.permissions.PermissionManager
import com.example.settings.ProviderRegistryStore
import com.example.settings.SettingsStore
import com.example.settings.TokenUsageStore
import com.example.skills.SkillManager
import com.example.tools.AccessibilityTool
import com.example.tools.TaskTool
import com.example.tools.TodoReadTool
import com.example.tools.TodoWriteTool
import com.example.tools.AnalyzePdfTool
import com.example.tools.ClipboardTool
import com.example.tools.CreateFileTool
import com.example.tools.FetchWebpageTool
import com.example.tools.GenerateHtmlAppTool
import com.example.tools.GenerateReportTool
import com.example.tools.GitHubCreateBranchTool
import com.example.tools.GitHubCreatePullRequestTool
import com.example.tools.GitHubListFilesTool
import com.example.tools.GitHubListReposTool
import com.example.tools.GitHubPullRepoTool
import com.example.tools.GitHubPushCommitTool
import com.example.tools.GitHubReadFileTool
import com.example.tools.GitHubRepoActivityTool
import com.example.tools.HttpCurlTool
import com.example.tools.IpLookupTool
import com.example.tools.ListWorkspaceFilesTool
import com.example.tools.ManageTaskListTool
import com.example.tools.NotificationTool
import com.example.tools.ObscuraFetchEngine
import com.example.tools.ObscuraScrapeTool
import com.example.tools.OcrExtractTool
import com.example.tools.OcrHelper
import com.example.tools.OpenAppTool
import com.example.tools.OpenUrlTool
import com.example.tools.ReadDocumentTool
import com.example.tools.RunJavaScriptTool
import com.example.tools.RunShellTool
import com.example.tools.SaveMemoryTool
import com.example.tools.ShareContentTool
import com.example.tools.ToolExecutor
import com.example.tools.ToolRegistry
import com.example.tools.WebSearchTool
import com.example.tools.WorkspaceFileManager
import com.example.tools.ZipArchiveTool

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database = AppDatabase.getInstance(appContext)
    val settingsStore = SettingsStore(appContext)
    val keystoreVault = KeystoreVault(appContext)
    val authManager = AuthManager(appContext, keystoreVault)
    val providerRegistryStore = ProviderRegistryStore(appContext, keystoreVault)
    val agentProfileStore = AgentProfileStore(appContext)
    val tokenUsageStore = TokenUsageStore(appContext)
    val swarmConfigStore = SwarmConfigStore(appContext)
    val permissionManager = PermissionManager(appContext)
    val memoryManager = MemoryManager(database)
    val contextMateManager = ContextMateManager(database)
    val conversationManager = ConversationManager(database)
    val ocrHelper = OcrHelper(appContext)
    val fileManager = WorkspaceFileManager(appContext, ocrHelper)
    val taskPlanner = TaskPlanner(database)
    val executionMonitor = ExecutionMonitor()
    val errorRecoveryManager = ErrorRecoveryManager()

    // Local Markdown Context, Modular SKILL.md, and Native GitHub integrations
    val localContextStorage = LocalContextStorage(appContext)
    val localContextSearchEngine = LocalContextSearchEngine(appContext, localContextStorage)
    val localContextStagingManager = LocalContextStagingManager(
        context = appContext,
        storage = localContextStorage,
        searchEngine = localContextSearchEngine
    )
    val skillManager = SkillManager(appContext)
    val gitHubAuthManager = GitHubAuthManager(appContext, keystoreVault)
    val gitHubApiClient = GitHubApiClient(gitHubAuthManager)

    val obscuraFetchEngine = ObscuraFetchEngine(appContext, permissionManager, keystoreVault)
    val mcpClient = McpClient()

    /** Assigned right after the tool executor exists; TaskTool reads it lazily at call time. */
    lateinit var subagentRunner: SubagentRunner

    val toolRegistry = ToolRegistry(
        listOf(
            WebSearchTool(permissionManager),
            FetchWebpageTool(obscuraFetchEngine),
            ObscuraScrapeTool(obscuraFetchEngine),
            GenerateReportTool(fileManager),
            ReadDocumentTool(fileManager),
            AnalyzePdfTool(fileManager),
            OcrExtractTool(appContext, fileManager, ocrHelper),
            CreateFileTool(fileManager),
            ListWorkspaceFilesTool(fileManager),
            ZipArchiveTool(fileManager),
            IpLookupTool(permissionManager),
            HttpCurlTool(permissionManager, fileManager),
            RunJavaScriptTool(appContext),
            RunShellTool(appContext, fileManager, permissionManager),
            GenerateHtmlAppTool(fileManager),
            OpenUrlTool(appContext, permissionManager),
            OpenAppTool(appContext),
            ShareContentTool(appContext, fileManager),
            ClipboardTool(appContext),
            NotificationTool(appContext, permissionManager),
            AccessibilityTool(appContext),
            ManageTaskListTool(database),
            TodoWriteTool(),
            TodoReadTool(),
            TaskTool { subagentRunner },
            SaveMemoryTool(memoryManager),
            GitHubListReposTool(gitHubAuthManager, gitHubApiClient),
            GitHubListFilesTool(gitHubAuthManager, gitHubApiClient),
            GitHubReadFileTool(gitHubApiClient),
            GitHubPullRepoTool(gitHubApiClient, fileManager),
            GitHubPushCommitTool(gitHubAuthManager, gitHubApiClient, fileManager),
            GitHubCreateBranchTool(gitHubAuthManager, gitHubApiClient),
            GitHubCreatePullRequestTool(gitHubAuthManager, gitHubApiClient),
            GitHubRepoActivityTool(gitHubApiClient)
        )
    )

    val mcpManager = McpManager(
        context = appContext,
        vault = keystoreVault,
        mcpClient = mcpClient,
        toolRegistry = toolRegistry
    )

    val toolExecutor = ToolExecutor(toolRegistry)
    private val webBridgeProvider = WebBridgeProvider()
    private val apiProvider = OpenAiCompatibleModelProvider(authManager)

    init {
        subagentRunner = SubagentRunner(
            authManager = authManager,
            providerRegistryStore = providerRegistryStore,
            agentProfileStore = agentProfileStore,
            settingsStore = settingsStore,
            toolRegistry = toolRegistry,
            toolExecutor = toolExecutor,
            permissionManager = permissionManager,
            errorRecoveryManager = errorRecoveryManager,
            executionMonitor = executionMonitor,
            apiProvider = apiProvider
        )
    }

    val swarmOrchestrator = SwarmOrchestrator(
        authManager = authManager,
        providerRegistryStore = providerRegistryStore,
        agentProfileStore = agentProfileStore,
        conversationManager = conversationManager,
        taskPlanner = taskPlanner,
        toolRegistry = toolRegistry,
        toolExecutor = toolExecutor,
        permissionManager = permissionManager,
        memoryManager = memoryManager,
        executionMonitor = executionMonitor,
        errorRecoveryManager = errorRecoveryManager,
        tokenUsageStore = tokenUsageStore,
        modelInvoker = { req -> apiProvider.generateNextStep(req) }
    )

    val agentController = AgentController(
        db = database,
        authManager = authManager,
        conversationManager = conversationManager,
        taskPlanner = taskPlanner,
        toolRegistry = toolRegistry,
        toolExecutor = toolExecutor,
        memoryManager = memoryManager,
        contextMateManager = contextMateManager,
        permissionManager = permissionManager,
        executionMonitor = executionMonitor,
        errorRecoveryManager = errorRecoveryManager,
        settingsStore = settingsStore,
        webBridgeProvider = webBridgeProvider,
        apiProvider = apiProvider,
        agentProfileStore = agentProfileStore,
        providerRegistryStore = providerRegistryStore,
        tokenUsageStore = tokenUsageStore,
        swarmConfigStore = swarmConfigStore,
        swarmOrchestrator = swarmOrchestrator,
        localContextStagingManager = localContextStagingManager,
        skillManager = skillManager,
        projectInstructionsProvider = {
            val agentsFile = java.io.File(fileManager.rootDir, "AGENTS.md")
            if (agentsFile.isFile) agentsFile.readText().take(24_000) else ""
        }
    )

    val liveSessionManager = LiveSessionManager(
        context = appContext,
        authManager = authManager,
        providerRegistryStore = providerRegistryStore,
        agentProfileStore = agentProfileStore,
        settingsStore = settingsStore
    )
}

class AgentStudioApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        if (isMainAppProcess()) {
            container = AppContainer(this)
        }
    }

    private fun isMainAppProcess(): Boolean {
        val procName = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            getProcessName()
        } else {
            runCatching {
                java.io.File("/proc/self/cmdline").readText().trim('\u0000').trim()
            }.getOrNull()
        }
        return procName.isNullOrBlank() || procName == packageName
    }
}
