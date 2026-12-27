<div align="center">

# Agent Studio

**An Android workspace where AI can do more than answer.**

A provider-neutral AI agent and chat workspace for Android. Connect any OpenAI-compatible model or web session, stage local Markdown context, activate modular skills, connect MCP servers, browse GitHub repositories, and run multi-step workflows with native device tools.

[![Platform](https://img.shields.io/badge/Platform-Android_7.0+-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://www.android.com/)
[![Language](https://img.shields.io/badge/Kotlin-Native-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![UI](https://img.shields.io/badge/UI-Jetpack_Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)

[![Latest Release](https://img.shields.io/github/v/release/smashsus/agent-studio?style=flat-square)](https://github.com/smashsus/agent-studio/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/smashsus/agent-studio/total?style=flat-square)](https://github.com/smashsus/agent-studio/releases)
[![Stars](https://img.shields.io/github/stars/smashsus/agent-studio?style=flat-square)](https://github.com/smashsus/agent-studio/stargazers)
[![Issues](https://img.shields.io/github/issues/smashsus/agent-studio?style=flat-square)](https://github.com/smashsus/agent-studio/issues)

<br/>

[![Download APK](https://img.shields.io/badge/Download_for_Android-Latest_APK-2ea44f?style=for-the-badge&logo=android&logoColor=white)](https://github.com/smashsus/agent-studio/releases/latest)

<sub>No source build required. Download and install the APK directly from GitHub Releases.</sub>

</div>

---

## Overview

Most mobile AI apps stop at a basic chat screen. **Agent Studio** gives you a full **agentic runtime** on Android with **Build** (autonomous, unlimited steps), **Plan** (read-only investigation), and **Raw Chat** modes, plus OpenCode-style workflows: live todo checklists, subagent delegation, automatic context compaction, and AGENTS.md project instructions. Models run multi-step work with 34 built-in tools plus external MCP tools, inspect results, and recover from errors — with no artificial cap on how many steps a mission may take.

You bring your own OpenAI-compatible model endpoint (or embedded web session) and define your privacy, context, and approval boundaries; the app manages encrypted credentials, local Markdown knowledge, modular skills, GitHub workflows, and sandboxed execution.

---

## Core Capabilities

<table>
<tr>
<td width="50%" valign="top">

### Build / Plan / Chat Modes and Unlimited Agent Work
New conversations launch in **Build Mode** with an uncapped agent loop: the model works until the task is finished or you tap Stop. **Plan Mode** restricts tools to read-only research and produces an implementation plan first; **Raw Chat** disables tools entirely. Multi-agent **Swarm** supports up to 64 agents.

</td>
<td width="50%" valign="top">

### Local Markdown Context and FTS5 Index
Persistent `/local_context/` Markdown workspace indexed with SQLite FTS5/4. Inspect, edit, pin, exclude, budget, or save retrieved excerpts back to `.md` files inside the **Local Context Window**.

</td>
</tr>
<tr>
<td width="50%" valign="top">

### Modular `SKILL.md` System and Native GitHub
Discover, import, export, edit, and selectively activate `/skills/*/SKILL.md` modules. Connect GitHub via PAT or OAuth Device Flow to browse repos, attach code to chat, pull files, and push commits or PRs.

</td>
<td width="50%" valign="top">

### Obscura Web Engine and MCP Support
Replace static HTTP fetching with **Obscura** JS-rendered stealth extraction and DOM-to-Markdown conversion, and connect **Model Context Protocol (MCP)** servers over Streamable HTTP or HTTP+SSE.

</td>
</tr>
</table>

---

## Getting Started

### 1. Requirements
- **OS:** Android 7.0 (API 24) or higher (target SDK 36).
- **Network:** Internet access for remote LLM endpoints, GitHub, MCP servers, and web tools (or localhost / LAN access for local gateways).
- **Credentials:** An OpenAI-compatible API endpoint and key, a local gateway (such as FreeLLMAPI), or a web-session login.

### 2. Installation
1. Go to [**Latest Releases**](https://github.com/smashsus/agent-studio/releases/latest) and download the `.apk` asset.
2. Open the APK on your device and approve "Install unknown apps" for your browser or file manager if prompted.

### 3. Quick Setup
1. Open **Agent Studio** and open the top-left **Glass Navigation Drawer** (or tap the **Settings** tab / **Providers & Endpoints**).
2. Open **AI Providers & Web Auth** and add a provider preset (OpenAI, OpenRouter, Groq, Together AI, Gemini Compat, Fasfas AI, or FreeLLMAPI) or enter a custom **Base URL**, **Model ID**, and **API Key**.
3. Tap **Save** or **Fetch Models** to populate available model IDs.
4. Return to **Chats**, keep **Raw Chat** enabled for clean direct replies, or tap the **Raw Chat** pill in the top bar to switch to **Agent Tools**.

---

## How to Use Each Feature

### 1. Providers, Models, and Web Session Bridge
Agent Studio supports multiple saved API profiles plus an embedded WebView session bridge.

- **Add a Provider Profile:** Open **Drawer > AI Providers & Web Auth** (or **Settings > AI Providers & Web Auth**), tap **+**, choose a preset or enter a custom **Name**, **Base URL**, **Model ID**, and **API Key**.
- **Switch Active Model Quickly:** In **Chats**, tap the model pill in the top bar (for example `Pick Model` or your active model ID) to open the **Model Selector Sheet**, switch saved providers, fetch live `/models` lists, or select a specific model ID.
- **Local Gateways (FreeLLMAPI / Self-Hosted):** HTTPS is recommended. For a gateway on the same phone, emulator, or Wi-Fi network, HTTP endpoints on `localhost`, `127.0.0.1`, `10.0.2.2`, `host.docker.internal`, `192.168.*`, `10.*`, `172.16.*`–`172.31.*`, and `.local` are supported. Example: `http://192.168.0.174:18500/v1`. The gateway should be protected by your LAN and should not be exposed to the public internet.
- **Embedded Web Session Bridge:** In **Providers & Endpoints**, switch mode to **Web Session** and open the embedded portal URL to sign in via WebView when using a web-only portal instead of a direct API key.

### 2. Build / Plan / Raw Chat Modes (OpenCode-style)
- **Build Mode (Default):** Full agent loop with no step cap by default (`Max Steps = 0` means unlimited — it runs until the model finishes or you tap Stop). Optional positive values in **Settings > Execution** impose a limit; the tool timeout is configurable up to 3600s and retries up to 10.
- **Plan Mode:** Tap the mode pill in the chat top bar (Build → Plan → Raw Chat) or toggle **Settings > Plan Mode**. Only read-only tools (file/PDF reading, workspace listing, web search/fetch, GitHub reads, todo list) stay enabled; the model investigates and returns a concrete implementation plan without modifying anything. Switch back to Build to execute it.
- **Raw Chat:** Sends only your prompt (plus any context or GitHub files you explicitly stage) with zero hidden system prompts, no memory injection, and no tool-calling overhead.
- **Live Todo Checklist:** In Build and Plan modes the model maintains a task list through `todowrite`/`todoread`. It appears as a glass card above the composer with progress and a Clear action.
- **Subagent Delegation (`task` tool):** The main agent can hand self-contained subtasks to a fresh subagent context. `explore` subagents are read-only researchers; `general` subagents have the full toolset (minus `task`, so they cannot nest). Only the final report returns to the main thread, keeping the transcript clean.
- **Context Compaction:** When a long run's working transcript grows past ~18k estimated tokens, older turns are summarized into one dense recap (goal, decisions, files/tools touched, checklist) and the recent tail is kept verbatim. Toggle under **Settings > Context Compaction**.
- **AGENTS.md Support:** Drop an `AGENTS.md` in the workspace root; its project instructions are loaded into the agent system prompt in Build/Plan modes (and `AGENTS.md` files referenced by skills are unaffected).
- **Swarm:** Multi-agent orchestration configurable up to 64 members.
- **Autonomy Policies (Settings > Autonomy Policy):**
  - **Autonomous:** Runs all permitted tools in multi-step loops without pausing.
  - **Balanced:** Auto-runs safe read/search tools and requests approval before file writes, Intents, or UI automation.
  - **Strict:** Prompts for explicit user approval before every tool call.

### 3. Chat Workspace, Markdown Tables, and Message Actions
- **Rich Markdown Rendering:** Assistant replies render separated headings (`H1` to `H6`), syntax-styled code blocks with copy buttons, blockquotes, task lists (`- [x]` / `- [ ]`), nested lists, horizontal rules, and horizontally scrollable Markdown tables.
- **Threads and History:** Tap the thread title or the chat threads icon in the top-right to open **Chat History**, where you can create new chats, pin threads, rename, clear messages, export conversations as Markdown, or delete threads.
- **Attachments and Voice Input:** In the bottom composer, tap the paperclip button to attach PDF, Markdown, JSON, or text files, or tap the microphone icon for speech-to-text dictation.
- **Background Missions:** Tap the clock icon in the composer (when a prompt is entered) to enqueue a task via Android WorkManager so it can run in the background.
- **Message Actions:** Tap or long-press a user message bubble to copy or edit/resend it; assistant responses include copy, retry/regenerate, and reasoning-trace inspection when provided by the model.

### 4. Local Context System and Local Context Window
The Local Context system keeps a persistent Markdown knowledge base in `/local_context/` (`INDEX.md`, `PROFILE.md`, `PREFERENCES.md`, `PROJECTS/`, `KNOWLEDGE/`, `HISTORY/`, `SKILLS/`, `TEMP/`), indexed locally using SQLite FTS5/4.

- **Manage Files (`Drawer > Local Context`):**
  - Search across all Markdown files and sections using full-text search.
  - Filter by directory category (`All`, `Profile`, `Preferences`, `Projects`, `Knowledge`, `History`, `Skills`, `Temp`).
  - Tap **+** to create a new Markdown file, tap any file to edit its Markdown content, pin/unpin priority files, or rebuild the FTS index.
- **Inspect Before Sending (`Chats > Local Ctx` pill):**
  - Open the **Local Context Window** directly from the chat top bar before sending a message.
  - Enable or disable **Auto-Retrieve** and adjust your **Token Budget** (`400` to `4000` tokens) and **Max Excerpts** (`1` to `12`).
  - Review every staged Markdown excerpt, toggle individual excerpts on or off, remove irrelevant items, search and add sections or files manually, edit excerpt text inline, and save edits back to the original `.md` file on disk.
  - Only the excerpts you keep enabled are injected into the next API request (the full `/local_context/` directory is never dumped blindly).

### 5. Modular `SKILL.md` System
Skills live under `/skills/` with starter packs (`coding/SKILL.md`, `research/SKILL.md`, `github/SKILL.md`) plus a `custom/` folder for your own skills.

- **Browse and Manage (`Drawer > Skills Library`):**
  - Search skills by name, description, or trigger keywords.
  - Toggle individual skills **Enabled / Disabled** without affecting tool permissions.
  - Tap **Arm** on a skill to manually attach its instructions to your next chat request, or enable **Auto-Match SKILL.md** in **Settings** so matching skills activate automatically when your prompt matches their `triggers` list.
  - Tap **+** to create a custom `SKILL.md`, edit existing skills in Markdown, import a `.md` skill file from device storage, or export any skill to Markdown.
- **Chat Indicator:** When skills activate for a turn, an `Skills active:` strip appears directly under the chat top bar showing why each skill matched.

### 6. Agent Profiles and Multi-Agent Swarm
Available when **Agent Tools** mode is active:

- **Switch or Customize Agents (`Chats > @build` pill):**
  - Built-in profiles include `@build` (General Builder), `@code` (Code and Shell Engineer), `@research` (Web Research Analyst), `@studio` (HTML5 Artifact Studio), `@android` (Device and UI Operator), and `@chat` (Direct Chat with tools disabled).
  - Tap **Install** on catalog agents, create new profiles with custom system prompts, preferred provider/model overrides, and tool allowlists, or import an agent spec from Markdown/JSON frontmatter.
- **Multi-Agent Swarm (`Chats > Swarm` pill):**
  - Enable **Swarm** to collaborate across multiple agents (configurable agent count and critique/equalization rounds).
  - Add or edit Swarm slots with specific agent profiles, provider profiles, model overrides, and role notes so agents draft, critique, and converge on a final answer.

### 7. Context Mate and Legacy Room Memory
- **Context Mate (`Chats > Mate Off / Mate` pill):**
  - Disabled by default so chats remain isolated. When enabled, Context Mate searches past chats using the same model ID (configurable minimum chat depth) and links relevant prior thread summaries into the prompt.
  - Tap the **Mate** pill to toggle it on/off, adjust chat depth, inspect matched threads, or jump directly to a linked conversation.
- **Long-Term Memory (`Settings > Room Memory Store`):**
  - Optional Room-backed fact and task-summary store. In **Agent Tools** mode, the agent can persist approved facts with `save_memory`, or you can inspect and clear stored facts manually in the Memory screen.

### 8. GitHub Repository Browser and Direct Push/Pull
- **Sign In (`GitHub` tab):**
  - Connect using a **Personal Access Token (PAT)** (stored encrypted in Android Keystore) or **OAuth Device Flow** (requires a GitHub OAuth Client ID; copy the one-time code and authorize in your browser).
- **Browse Repositories and Attach Code to Context:**
  - Search and open any public or private repository you have access to.
  - Switch branches from the branch dropdown and navigate folders/files.
  - Check files in the directory browser (or open a file and tap attach) to stage them as **GitHub Context** for your next chat prompt, then tap **Use in Chat**.
  - Inspect **README**, **Commits**, **Issues**, **Pull Requests**, and run **Code Search** across the repository.
- **Pull, Commit, Branch, and Open PRs:**
  - Tap **Pull to Workspace** to download repository files into `Agent Studio/github/<owner>_<repo>/` inside the local sandbox.
  - Create new files, edit existing remote files, create branches, or open pull requests directly from the GitHub browser UI.
  - Toggle **Direct Agent Push & Pull** (on the GitHub screen or in **Settings**) to let the AI agent run `github_pull_repo`, `github_push_commit`, `github_create_branch`, and `github_create_pull_request` without extra confirmation prompts when running in Agent Tools mode.

### 9. Obscura Web Extraction Engine
Obscura replaces basic static HTTP fetching for `fetch_webpage` and batch `obscura_scrape` so JavaScript-heavy pages extract cleanly into readable Markdown.

- **Configure Obscura (`Settings > Obscura Web Engine`):**
  - **Engine Mode:**
    - `Auto (Remote -> Local Stealth)`: Uses your configured remote Obscura endpoint first and falls back to on-device stealth rendering if remote is unconfigured or unreachable.
    - `On-Device Stealth V8`: Renders pages locally in an ephemeral, isolated WebView that clears cookies/cache, applies stealth fingerprint masking, blocks known tracker/ad hosts, checks redirects, and converts the live DOM to clean Markdown.
    - `Remote Obscura CDP`: Connects directly over WebSocket or HTTP to Obscura Cloud (`wss://api.obscura.sh/cdp`) or a self-hosted Obscura instance (`ws://10.0.2.2:9222`, etc.).
  - **Remote URL & Token:** Optionally enter your remote CDP/HTTP URL and Obscura API token (stored encrypted in Android Keystore).
  - **Privacy Toggles:** Enable or disable **Stealth Fingerprint Masking** and **Block Trackers & Ads**.
  - **Live Verification:** Enter any URL in **Verify Obscura Fetch URL** and tap **Test Fetch** to preview extracted Markdown before using it in an agent run.

### 10. Model Context Protocol (MCP) Servers
Connect external MCP tool and resource servers directly into Agent Studio's live tool registry.

- **Add and Sync a Server (`Settings > MCP Servers > Manage`):**
  - Tap **Add MCP** or pick a quick preset (**Obscura MCP**, **Remote MCP (HTTPS)**, or **Local Dev MCP** at `http://10.0.2.2:8080/mcp`).
  - Enter the server **Name**, **URL**, **Transport** (`Auto`, `Streamable HTTP`, or `HTTP + SSE`), optional **Auth Header Name** (default `Authorization`), and **Bearer / API Token** (stored encrypted in Keystore).
  - Save the server to run `initialize` and discover tools (`tools/list`) and resources (`resources/list`).
- **Use MCP Tools in Agent Runs:**
  - Enabled server tools are automatically registered as `mcp__<server>__<tool>` with their full JSON Schema parameters preserved.
  - When at least one MCP server is enabled, the `mcp_read_resource` tool is also registered so agents can list and read exposed MCP resources by URI.
  - Toggle any server on/off, trigger **Sync**, or delete it at any time without restarting the app.

### 11. Files, Shell Sandbox, JS Runner, HTML5 Preview, and OCR
Open **Drawer > Files & Shell Sandbox** (or **Settings > Files & Shell Sandbox**):

- **Workspace File Manager:** Filter and search workspace, report, HTML app, download, and GitHub-pulled files; preview contents; export via Android Storage Access Framework; share; or delete files.
- **JavaScript Sandbox:** Run standalone JavaScript expressions/scripts directly on-device and inspect console/return output.
- **Shell Sandbox:** Execute shell commands scoped strictly inside the app's `Agent Studio` workspace directory (with guardrails blocking external system/sdcard paths and dynamic code loading).
- **HTML5 Micro-App Preview:** Any interactive HTML/CSS/JS app created by `generate_html_app` (or saved as `.html`) can be previewed directly inside the app's sandboxed WebView dialog.
- **On-Device OCR:** Pick an image using Android's zero-permission Photo Picker to extract text locally with ML Kit Text Recognition (`ocr_extract`).

### 12. Glass UI Appearance and Navigation
- **Navigation Drawer & Adaptive Layout:** Swipe from the left or tap the drawer button to jump between top-level panels (**Chats**, **Workspace**, **GitHub**, **Settings**) and utility screens (**Local Context**, **Skills Library**, **Files & Shell Sandbox**, **Activity & Execution Logs**, **AI Providers & Web Auth**). Screens wider than `700dp` automatically switch to a side `NavigationRail`.
- **Theme Palettes (`Settings > Glass UI & Appearance`):** Choose between **Follow System**, **Light**, **Dark**, and **Pure Black** (OLED).
- **Liquid Glass Material (Square engine):** Floating glass tab bar, cards, composer, and dialogs use a vendored Square Liquid Glass engine with real backdrop sampling, refraction, specular rim lighting, and a frosted-film fallback on older devices.
- **Glass Controls:** Toggle **Ambient Glass Blur** and adjust the **Surface Translucency** slider (`10%` to `90%`). The backdrop renders two slowly drifting lilac/cyan colour fields for the glass to refract.

### 13. Activity Logs and Token Usage Accounting
- **Activity Screen (`Drawer > Activity & Execution Logs`):** Inspect active task plans, step statuses, tool timelines, and execution logs across runs.
- **Token Usage (`Providers & Endpoints` or `Settings > Token Usage`):** Track API-reported and estimated input, thinking/reasoning, and output tokens broken down per provider and per model.

---

## Architecture and Internals

### Integrated Tools (34 Built-In + Dynamic MCP Tools)

| Category | Available Tools |
| :--- | :--- |
| **Shell and System** | `run_shell`, `zip_archive`, `ip_lookup`, `http_curl` |
| **Web and Obscura Research** | `web_search`, `fetch_webpage`, `obscura_scrape`, `generate_report` |
| **File System and OCR** | `read_document`, `analyze_pdf`, `ocr_extract`, `create_file`, `list_workspace_files` |
| **Code and Preview** | `run_javascript`, `generate_html_app` |
| **GitHub** | `github_list_repos`, `github_list_files`, `github_read_file`, `github_pull_repo`, `github_push_commit`, `github_create_branch`, `github_create_pull_request`, `github_repo_activity` |
| **Android OS** | `open_url`, `open_app`, `share_content`, `clipboard_access`, `create_notification`, `accessibility_interact` |
| **Productivity and Memory** | `manage_task_list`, `save_memory` |
| **Agent Workflow** | `todowrite`, `todoread`, `task` (subagent delegation) |
| **MCP (Dynamic)** | `mcp_read_resource`, plus `mcp__<server>__<tool>` for all synced MCP servers |

*Note: Tool availability depends on Raw Chat vs. Agent Tools mode, active Agent profile allowlists, granted Android permissions, and whether your chosen model supports tool/function calling.*

### Agent Execution Loop
1. **Stage Context & Skills:** Injects only user-approved Local Context excerpts, matched/armed `SKILL.md` instructions, workspace `AGENTS.md` project instructions, attached GitHub files, and optional Context Mate links.
2. **Mode & Plan:** Applies Build or Plan tool policy. In Build mode the model tracks multi-step work with a live todo checklist and can delegate to subagents through `task`.
3. **Act:** Invokes built-in Android tools or connected MCP server tools and captures structured results.
4. **Compact:** Summarizes older turns automatically when the transcript nears the context budget, preserving goals, decisions and tool findings.
5. **Evaluate & Recover:** Inspects tool output, handles errors with configurable retries, and updates execution logs.
6. **Checkpoint or Finish:** Pauses for human approval when required by policy, runs uncapped until the model delivers its final response or the user stops it, and enforces an optional step limit only if one is configured.

### Storage and Memory Layers

| Layer | Scope and Persistence |
| :--- | :--- |
| **Local Context (`/local_context/`)** | User-owned Markdown files indexed with SQLite FTS5/4 for selective excerpt staging. |
| **Skills (`/skills/`)** | Local `SKILL.md` modules with YAML-style frontmatter triggers and instructions. |
| **Short-Term Memory** | Active conversation thread messages and immediate tool outputs in Room. |
| **Task Memory** | Multi-step plans, subtasks, and execution logs stored in Room. |
| **Context Mate & Long-Term Memory** | Opt-in cross-chat linking for the active model ID plus Room-persisted long-term facts. |

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Language** | Kotlin |
| **UI and Design** | Jetpack Compose + Material 3 + Haze (Glass Blur) + Phosphor Icons |
| **Networking** | OkHttp (REST, SSE, WebSockets/CDP) |
| **Serialization** | `kotlinx.serialization` |
| **Local Storage** | Room Database, DataStore Preferences, SQLite FTS5/4, File Storage |
| **Background Execution** | WorkManager |
| **Security** | Android Keystore (`AES-GCM`) |
| **Web, OCR, and Automation** | Ephemeral WebView (Obscura Local Stealth & Web Bridge), ML Kit Text Recognition, Android Accessibility Service |

---

## Security, Privacy, and Permissions

Safety controls are built into the runtime:

- **Encrypted Credentials:** Provider API keys, GitHub tokens, Obscura tokens, and MCP server tokens are encrypted at rest with **Android Keystore (`AES-GCM`)** and are never exposed in model prompts or tool output.
- **Sandboxed Shell & Files:** `run_shell` runs under the app's unprivileged Android UID inside its scoped workspace directory, blocking external `/sdcard` or `/system` traversal and dynamic code loading.
- **Opt-In Accessibility:** UI automation requires explicit user activation in Android Accessibility Settings and excludes password-masked fields.
- **Transport Guardrails:** External API, Obscura, and MCP connections require HTTPS/WSS, permitting plaintext `http://` or `ws://` only for explicit local/LAN development hosts (`localhost`, `127.0.0.1`, `10.0.2.2`, `host.docker.internal`, `192.168.*`, private `10.*` and `172.16.*`–`172.31.*`, `.local`). Android cannot represent the whole LAN range in its XML policy, so the app transport permits cleartext and these endpoint validators enforce the host allowlist.
- **Least-Privilege Media & Storage:** Document and skill import/export uses Android's Storage Access Framework, and OCR image selection uses the zero-permission Android Photo Picker.

> **Best Practice:** Autonomous agents can modify workspace files, call external MCP tools, and push GitHub changes when enabled. Start with **Balanced** or **Strict** autonomy and review staged context when testing new models or MCP servers.

---

<div align="center">

**Agent Studio** | *Give your model tools.*

[Latest APK](https://github.com/smashsus/agent-studio/releases/latest) · [All Releases](https://github.com/smashsus/agent-studio/releases) · [Report an Issue](https://github.com/smashsus/agent-studio/issues)

</div>
