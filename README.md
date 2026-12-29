# Agent Studio

**An Android computer-use agent in the spirit of [BUADive](https://github.com/AliSharjeell/BUADive).**

> **Project purpose has changed.** Agent Studio began as a general AI chat and workspace app. It has been rebuilt from scratch as a focused on-device Android computer-use agent: you give it a task in plain text, it reads the current screen through Android Accessibility, and it taps, scrolls, types and navigates apps to get the job done. The old chat, workspace, GitHub, MCP, skills and multi-agent code has been removed.

[![Platform](https://img.shields.io/badge/Platform-Android_8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://www.android.com/)
[![Language](https://img.shields.io/badge/Language-Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![UI](https://img.shields.io/badge/UI-Jetpack_Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)

---

## What it does

- **Reads the screen as a compact accessibility tree.** Every visible control gets a numbered ID, its text, type, state, bounds and supported actions. Password fields are skipped.
- **Acts through a small, fixed action set.** Tap, long-press, type, submit, scroll, Back, Home, Recents, Notifications, open an installed app, open a URL and wait. The model returns JSON; it never runs code on the phone.
- **Batches safe moves, then re-reads the screen.** For example: tap a search box, type a query, submit it. Screen-changing actions such as scroll, Back, Home or opening an app end the batch so the next decision uses fresh node IDs.
- **Stores multiple providers.** Keep any number of OpenAI-compatible endpoints (OpenAI, OpenRouter, a local Ollama/llama.cpp server, a proxy) on-device, name them, edit them, and switch the active one with one tap. API keys are encrypted individually with Android Keystore AES-GCM.
- **The floating console wears the model's colours.** Each provider maps to a palette: white/silver for OpenAI (ChatGPT), orange for Anthropic Claude, a rainbow gradient for Gemini, blue for DeepSeek, and distinct palettes for open-weight families (Llama, Mistral, Qwen, Gemma, Phi, GLM, Kimi, Cohere), with a teal-green fallback for local or unrecognised endpoints. The floating console's gradient, status label, send button and Gooey Plus mark follow the active provider and restyle live when you switch. The app itself stays black and white.
- **Gooey Plus mark, only on the floating console.** The console header carries an animated Gooey Plus: a soft plus with filleted arms and orbiting droplets filled with the model's gradient. It is not used in the app chrome; the Overlay tab's preview mock shows it so you can see what the console will look like.
- **Lets you customise the floating console.** Width, opacity, corner radius, accent colour, auto-collapse while working, start-at-bottom, and drag-anywhere positioning — all with a live preview and applied to the running overlay without restarting it. By default the console matches the active model's palette; turn off **Match active model** to pick a fixed accent swatch instead.
- **Toasts on open and close.** A short confirmation appears when the floating console opens and when it closes, in addition to the persistent notification and the in-app status capsule.
- **Optional embedding model for memory (default pick: `nomic-embed-text`).** Each provider can carry a separate OpenAI-compatible embedding model — endpoint, model ID and key all fall back to the chat ones, so a LAN Ollama setup only needs `nomic-embed-text` as the model name. Embeddings never plan actions; they do two jobs around the planner:
  - **Loop detection.** After each step the screen labels are embedded and compared with the previous screen (cosine similarity). Near-identical screens (≥ 0.975) add a "Note from the engine" telling the model its last actions had little effect, and three in a row stop the run as stuck.
  - **Routine recall.** When a run finishes, its command embedding and action trace are saved on-device as a routine. A later, similar command (≥ 0.72) gets the old trace as a strategy hint in its first user message, so repeat tasks take fewer steps.
  Embeddings are optional: leave the embedding model blank and the agent runs exactly as before, with only the prompt rules. Embedding calls time out after 8 seconds and any failure is ignored.
- **Shows the exact system prompt.** The **Prompt** tab displays the full system message sent before every step, with a copy button, the step and memory limits, the action loop and the privacy boundaries.
- **Stays out of the way.** A floating dark console shows status and recent actions, collapses to a slim top bar while the agent works, and only takes keyboard focus while you are typing a command.
- **Stops when you say so.** Press `×` on the console, use **Stop agent** in the notification, or press **Stop agent** in the app. Sending a new command while one is running cancels the old run and starts fresh.

### First release scope

This APK is **screen control with text commands**. Voice input, local speech recognition, screenshots/vision and subscription-CLI sign-in are not included yet.

## Interface

The app is **black and white on white**: pure white background, near-black primary (`#0F1214`), grey secondary, hairline rules, soft grey fills, and no cards, gradients or coloured chrome. Model colours appear only inside the floating console and the Overlay tab's live preview of it. The status and navigation bars use dark icons on white.

### Motion

- Switching tabs uses a short cross-fade with a small horizontal slide (about 220 ms); sub-pages do not animate on scroll.
- Buttons, tag buttons and dock items spring-scale to 96.5% while pressed.
- The Gooey Plus in the Overlay preview plays one 700 ms reveal and then stays still. There are no infinite animations in the app, so nothing invalidates per frame while idle.

| Tab | What lives there |
| --- | --- |
| **Agent** | Start/Stop, setup checklist (Screen access, Display over other apps, active Model provider), console shortcut, memory status, saved routines with delete, safety note |
| **Models** | Saved providers with Use / Edit / Delete, plus an add/edit page with validation and optional embedding model settings |
| **Overlay** | Live preview and controls for the floating console: size, shape, opacity, behaviour, position reset, **Match active model** palette toggle and manual accent swatches |
| **Prompt** | Read-only view of the system prompt, copy button, loop explanation and limits |

## How it works

```
Agent tab (permissions + active provider)  ->  floating console  ->  AgentEngine
                                                                        |
                        model endpoint  <-  prompt + screen tree  ->  JSON plan
                                                                        |
                        Accessibility service  <-  tap / type / scroll / global actions
                                                                        |
                        fresh screen tree  ->  next step ... until done or 12 steps
```

The agent loop is a small Kotlin coroutine in `agent/AgentEngine.kt`. It keeps a bounded conversation (system prompt, original task, and the latest snapshots), retries once when a reply is not valid JSON, and stops after 12 steps or when the model marks the task done. With an embedding model configured it also embeds the command (for routine recall), each screen (for loop detection), and saves the finished action trace as a routine stored in SharedPreferences.

```
POST {embedBaseUrl}/embeddings   {"model":"nomic-embed-text","input":"..."}   ->  data[0].embedding
```

### Project layout

| Path | Responsibility |
| --- | --- |
| `app/src/main/java/com/smashsus/agentstudio/ui/HomeScreen.kt` | App shell: tab state, ambient backdrop, floating dock |
| `.../ui/AgentTab.kt` | Start/Stop, permission launchers, setup checklist |
| `.../ui/ModelsTab.kt` | Provider list, add/edit form, validation |
| `.../ui/OverlayTab.kt` | Live overlay preview and customisation controls |
| `.../ui/PromptTab.kt` | System prompt inspector and loop notes |
| `.../ui/Glass.kt`, `AgentTheme.kt` | Monochrome components, sliders, fields, dock glyphs, theme |
| `.../ui/GooeyPlus.kt` | Compose Gooey Plus mark used in the overlay preview |
| `.../data/ModelPalette.kt` | Model-family → colour palette mapping |
| `.../overlay/AgentOverlayService.kt` | Foreground service, window flags, drag/resize, live settings |
| `.../overlay/OverlayPanel.kt` | Programmatic floating console: collapsed bar, console, typing mode, glass appearance, model tint |
| `.../overlay/GooeyPlusView.kt` | Animated Gooey Plus mark drawn in the console header |
| `.../overlay/OverlayRuntime.kt` | Shared running state and live overlay settings flow |
| `.../agent/AgentEngine.kt` | Snapshot → model → parse → act → snapshot loop, with optional embedding recall and loop checks |
| `.../agent/LoopDetector.kt` | Turns per-step screen similarity into loop nudges and a stuck stop |
| `.../data/Routines.kt` | Routine model, cosine similarity, recall hint, routine memory, storage codec |
| `.../agent/AgentPrompt.kt` | System prompt, action reference and history trimming |
| `.../agent/AgentPlan.kt` | JSON plan parser and action types |
| `.../agent/ScreenSnapshot.kt` | Accessibility tree to compact model-readable text |
| `.../accessibility/AgentAccessibilityService.kt` | Screen capture, gesture dispatch and node actions |
| `.../net/OpenAiClient.kt` | OpenAI-compatible `/chat/completions` and `/embeddings` client |
| `.../data/Provider.kt`, `AgentStore.kt` | Multi-provider storage (with optional embedding settings), validation rules, JSON codec, routine storage, legacy migration |
| `.../data/OverlaySettings.kt`, `OverlaySettingsStore.kt` | Overlay customisation model and persistence |
| `.../data/SecretVault.kt` | Android Keystore AES-GCM encryption for API keys |

## Requirements

- Android 8.0 (API 26) or newer.
- An OpenAI-compatible chat completions endpoint, model ID and API key. HTTPS is required for remote hosts; plain HTTP is allowed only for localhost and private LAN addresses so a local model server can be used.
- The model needs to follow a strict JSON-only response format reliably. Tool/function-calling support is not required. Vision is not required because the agent reads the accessibility tree rather than screenshots.

## Install and set up

1. Install the debug APK from the [GitHub Actions artifact](../../actions) for the latest `main` build (or build it yourself — see below).
2. Open **Agent Studio**.
3. Open the **Models** tab and tap **Add provider**. Enter the API endpoint (for example `https://api.openai.com/v1`), the model ID and the API key, optionally a name, and tap **Save provider**. Add more providers the same way and use **Use** to choose the active one. The key is encrypted with Android Keystore and is never placed in prompts.
   - Optional: in the same editor, set **Embedding model** to `nomic-embed-text` to turn on loop detection and routine recall. For Ollama on your LAN leave **Embedding endpoint** and **Embedding API key** empty so they reuse the chat ones (for example chat endpoint `http://192.168.1.20:11434/v1`, chat model `qwen3`, embedding model `nomic-embed-text`).
   - Upgrading from the single-provider build? Your saved endpoint is migrated automatically as **My provider**.
4. Back on the **Agent** tab, tap **Enable** next to **Screen access** and turn on Agent Studio under Android Accessibility settings. Password fields are excluded from snapshots.
5. Tap **Allow** next to **Display over other apps** and grant the permission. This is required for the floating console.
6. Optional: open the **Overlay** tab to tune width, opacity, corner radius, colour mode (follow the model palette or pick a fixed accent), auto-collapse and start position. **Prompt** shows exactly what the model is told.
7. Tap **Start agent**. Allow notifications when asked (Android 13+) so the foreground console has a visible notification.
8. The console appears over the screen. Tap **Type a command…**, enter something like `Open YouTube, search for lofi hip hop and play the first result`, and tap **Send**.

While the agent works, the console collapses to a slim bar (unless you turned auto-collapse off). Drag the header with the six-dot grip to move it anywhere; the position is remembered. Tap the bar to see the latest thought and action log; tap **MINIMIZE** to fold it again.

## Build

Requirements: JDK 21 and Android SDK platform 36 / build-tools matching AGP 9.1.1.

```bash
# Tests (pure JVM, no device needed)
./gradlew :app:testDebugUnitTest

# Debug APK -> app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleDebug
```

The GitHub Actions workflow `.github/workflows/build-apk.yml` runs the same tests and uploads `app-debug.apk` as the `agent-studio-debug-apk` artifact on every push to `main`.

The debug build uses `debug.keystore` at the repo root; CI generates one if it is missing. Release builds expect `KEYSTORE_PATH`, `STORE_PASSWORD` and `KEY_PASSWORD` for the `upload` key.

## Privacy and safety

- Screen snapshots and commands are sent to the active model provider you configure. The endpoint's own data handling terms apply.
- With an embedding model configured, the command text and the visible screen labels are also sent to the embedding endpoint. Saved routines (command, action trace and embedding vector) stay on the device and can be deleted from the Agent tab.
- API keys are encrypted at rest with an Android Keystore AES-GCM key and sent only to the configured endpoint.
- The accessibility service skips nodes marked as password fields. It does not read notifications or capture raw pixels.
- The model is instructed not to enter payment details or confirm purchases, transfers, legal agreements or account deletion unless you explicitly asked for that exact action. That is a prompt-level guardrail, not a hard technical lock: review what the agent is doing and stop it if it goes off track.
- Overlay access and Accessibility access can be revoked at any time in Android Settings.

## Credits

- Inspired by [BUADive](https://github.com/AliSharjeell/BUADive) by Ali Sharjeell: a fast, local-first computer-use agent for desktop. Agent Studio brings the same DOM-first, act-and-recheck idea to Android's accessibility tree.
- Early interface direction inspired by [Square](https://github.com/Lelonio/Square): dock navigation and tactile sliders. No Square code is used.
- Fonts: Space Grotesk and JetBrains Mono (SIL Open Font License).
