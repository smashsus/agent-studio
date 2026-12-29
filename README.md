<div align="center">

# Agent Studio

**An Android computer-use agent. Tell your phone what to do; it reads the screen and does it.**

A focused, on-device screen-control agent in the spirit of [BUADive](https://github.com/AliSharjeell/BUADive). Connect any OpenAI-compatible model, type a task in plain text, and Agent Studio reads the current screen through Android Accessibility and taps, types, scrolls and navigates apps until the job is done. No voice, no vision, no workspace bloat — just a black-and-white app, a floating console that takes the active model's colours, and optional embedding memory powered by `nomic-embed-text`.

[![Platform](https://img.shields.io/badge/Platform-Android_8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://www.android.com/)
[![Language](https://img.shields.io/badge/Language-Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![UI](https://img.shields.io/badge/UI-Jetpack_Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Agent](https://img.shields.io/badge/Agent-Screen_Control-0F1214?style=for-the-badge&logo=android&logoColor=white)](https://github.com/smashsus/agent-studio/releases/latest)

[![Latest Release](https://img.shields.io/github/v/release/smashsus/agent-studio?style=flat-square)](https://github.com/smashsus/agent-studio/releases/latest)
[![Total Downloads](https://img.shields.io/github/downloads/smashsus/agent-studio/total?style=flat-square&label=total%20downloads&color=2ea44f)](https://github.com/smashsus/agent-studio/releases)
[![Latest Downloads](https://img.shields.io/github/downloads/smashsus/agent-studio/latest/total?style=flat-square&label=latest%20release%20downloads)](https://github.com/smashsus/agent-studio/releases/latest)
[![Stars](https://img.shields.io/github/stars/smashsus/agent-studio?style=flat-square)](https://github.com/smashsus/agent-studio/stargazers)
[![Issues](https://img.shields.io/github/issues/smashsus/agent-studio?style=flat-square)](https://github.com/smashsus/agent-studio/issues)
[![Build](https://img.shields.io/github/actions/workflow/status/smashsus/agent-studio/build-apk.yml?branch=main&style=flat-square&label=build)](https://github.com/smashsus/agent-studio/actions/workflows/build-apk.yml)

<br/>

[![Download APK](https://img.shields.io/badge/Download_for_Android-Latest_APK-2ea44f?style=for-the-badge&logo=android&logoColor=white)](https://github.com/smashsus/agent-studio/releases/latest)

<sub>No source build required. Download the release APK straight from GitHub Releases.</sub>

</div>

---

## Download tracker

Every release ships a signed release APK, a debug APK and a `SHA256SUMS.txt` file. The badges below are live counters from GitHub's release download API, so they update as people install.

| Tracker | Badge |
| :--- | :--- |
| Downloads across all releases | [![Total downloads](https://img.shields.io/github/downloads/smashsus/agent-studio/total?style=for-the-badge&label=total%20downloads&color=2ea44f)](https://github.com/smashsus/agent-studio/releases) |
| Downloads of the latest release | [![Latest release downloads](https://img.shields.io/github/downloads/smashsus/agent-studio/latest/total?style=for-the-badge&label=latest%20release&color=2ea44f)](https://github.com/smashsus/agent-studio/releases/latest) |
| Latest release version | [![Latest release](https://img.shields.io/github/v/release/smashsus/agent-studio?style=for-the-badge&label=latest&color=0F1214)](https://github.com/smashsus/agent-studio/releases/latest) |

### Releases

| Version | Date | Asset | Downloads | Status |
| :--- | :--- | :--- | :--- | :--- |
| **v1.5.0** | 2026-12-29 | [`Agent-Studio-v1.5.0.apk`](https://github.com/smashsus/agent-studio/releases/download/v1.5.0/Agent-Studio-v1.5.0.apk) | [![v1.5.0 APK downloads](https://img.shields.io/github/downloads/smashsus/agent-studio/v1.5.0/Agent-Studio-v1.5.0.apk?style=flat-square&label=v1.5.0%20APK&color=2ea44f)](https://github.com/smashsus/agent-studio/releases/tag/v1.5.0) | Latest |
| 1.1.0 | 2026-12-04 | [`Agent-studiov110.apk`](https://github.com/smashsus/agent-studio/releases/tag/1.1.0) | [![1.1.0 APK downloads](https://img.shields.io/github/downloads/smashsus/agent-studio/1.1.0/Agent-studiov110.apk?style=flat-square&label=1.1.0%20APK)](https://github.com/smashsus/agent-studio/releases/tag/1.1.0) | Previous workspace app |
| v1.0.0 | 2026-11-22 | [`Agent-Studio.apk`](https://github.com/smashsus/agent-studio/releases/tag/v1.0.0) | [![v1.0.0 APK downloads](https://img.shields.io/github/downloads/smashsus/agent-studio/v1.0.0/Agent-Studio.apk?style=flat-square&label=v1.0.0%20APK)](https://github.com/smashsus/agent-studio/releases/tag/v1.0.0) | Initial workspace app |

> **Upgrading from 1.1.0 or an older debug build?** Uninstall the old Agent Studio once before installing v1.5.0. From v1.5.0 onward every CI build and release shares one stable signing key, so future updates install straight over the top.

Every push to `main` also produces CI artifacts on the [Actions page](https://github.com/smashsus/agent-studio/actions/workflows/build-apk.yml): `agent-studio-release-apk`, `agent-studio-debug-apk` and `agent-studio-test-reports`.

---

## Overview

Agent Studio 1.5 is a rewrite. The earlier chat/workspace app (local Markdown context, skills, MCP, GitHub browser, swarm, 31 tools) has been removed and replaced by one job: **operate the phone for you from a plain-text command.**

- **Provider-neutral.** Any OpenAI-compatible `/chat/completions` endpoint works: OpenAI, OpenRouter, a proxy, or Ollama / llama.cpp on your LAN. Keep several providers saved and switch with one tap.
- **Accessibility-tree screen reading.** The agent never sees pixels. Each step it gets a compact numbered list of visible controls — text, type, state, bounds and supported actions. Password fields are skipped.
- **Strict JSON plans.** The model returns one JSON object with a short thought, up to 8 actions, a `done` flag and a final message. The phone's local executor performs every action; the model never runs code.
- **Memory with embeddings.** An optional embedding model (`nomic-embed-text` is the recommended default) detects stuck screens and recalls the action trace of similar past commands — two small jobs around the planner, never planning itself.
- **Black-and-white app, model-coloured console.** The app chrome is pure white, near-black ink, hairline rules and no cards. The floating console takes the active model's palette (white/silver OpenAI, orange Claude, rainbow Gemini, blue DeepSeek, distinct colours for open-weight families) with a Gooey Plus mark.

---

## Core capabilities

<table>
<tr>
<td width="50%" valign="top">

### Screen control from text
Type a command like `Open YouTube, search for lofi hip hop and play the first result` in the floating console. The agent snapshots the screen, plans, acts and re-reads until the task is done or 12 steps have passed.

</td>
<td width="50%" valign="top">

### Small, fixed action set
`tap`, `long_press`, `type` (with optional Enter/submit), `press_enter`, `scroll` in four directions, `back`, `home`, `recents`, `notifications`, `open_app`, `open_url` and `wait`. Nothing else can be called.

</td>
</tr>
<tr>
<td width="50%" valign="top">

### Optional embedding memory
Add `nomic-embed-text` (Ollama, llama.cpp, LM Studio, OpenAI embeddings) to a provider. Loop detection nudges the model when a screen barely changes and stops a run after three stuck steps. Routine recall reuses traces from similar past commands.

</td>
<td width="50%" valign="top">

### Multiple encrypted providers
Save as many endpoints as you like, each with its own name, model, base URL and Android Keystore AES-GCM encrypted API key. Remote endpoints require HTTPS; plain HTTP is allowed only for localhost and LAN addresses.

</td>
</tr>
<tr>
<td width="50%" valign="top">

### Editable floating console
Width, opacity, corner radius, accent colour, auto-collapse while working, start position and drag-anywhere positioning, all applied live and saved. Match the active model's palette or pick a fixed accent swatch.

</td>
<td width="50%" valign="top">

### Inspectable system prompt
The Prompt tab shows the exact system message sent before every step, with a copy button: output contract, snapshot format, action reference, working method, memory notes, safety and worked examples.

</td>
</tr>
</table>

---

## Download and install

### Requirements
- **OS:** Android 8.0 (API 26) or newer (target SDK 36).
- **Network:** access to your chosen model endpoint. HTTPS for remote hosts; HTTP is accepted for `localhost`, `127.0.0.1`, `::1`, `10.0.2.2`, `*.local`, `192.168.*`, `10.*` and `172.16–31.*`.
- **Permissions:** Accessibility (screen reading and actions), Display over other apps (floating console) and notifications on Android 13+.

### Install
1. Open the [latest release](https://github.com/smashsus/agent-studio/releases/latest) and download `Agent-Studio-v<version>.apk` (or the debug APK if you want to report a bug).
2. Verify the checksum if you want: `sha256sum Agent-Studio-v1.5.0.apk` against `SHA256SUMS.txt` on the release.
3. Open the APK on your device and allow "Install unknown apps" for your browser or file manager if asked.

---

## Quick setup

### 1. Add a chat provider
Open **Models → Add provider** and fill in:

| Field | OpenAI example | Ollama on your LAN |
| :--- | :--- | :--- |
| Name (optional) | `OpenAI` | `Ollama` |
| API endpoint | `https://api.openai.com/v1` | `http://192.168.1.20:11434/v1` |
| Model ID | `gpt-4.1-mini` | `qwen3` |
| API key | `sk-…` | leave empty |

Tap **Save provider**, then **Use** on the provider you want. Add more at any time; **Edit** keeps the saved key when you leave the key field blank.

### 2. Optional: turn on embedding memory
Still in the provider editor, fill the **Embedding model** section:

| Field | Ollama on your LAN | OpenAI embeddings |
| :--- | :--- | :--- |
| Embedding model | `nomic-embed-text` | `text-embedding-3-small` |
| Embedding endpoint (optional) | leave blank to reuse `/v1` | leave blank or set a different URL |
| Embedding API key (optional) | leave blank | leave blank to reuse the chat key |

The app calls `POST {endpoint}/embeddings` with `{"model":"nomic-embed-text","input":"…"}`. Clearing the embedding model turns memory off and drops the stored embedding endpoint and key. Leaving it blank is fully supported: the agent runs with prompt rules only.

### 3. Grant the two permissions
On the **Agent** tab:

1. **Screen access → Enable** opens Android Accessibility settings. Turn on **Agent Studio**. Password fields are excluded from snapshots.
2. **Display over other apps → Allow** grants overlay permission for the floating console.
3. Notifications are requested on the first **Start agent** tap on Android 13+.

### 4. Start and command
Tap **Start agent**. The floating console appears over whatever app is on screen. Tap **Type a command…**, enter the task and tap **Send**. With auto-collapse on, the console folds into a slim top bar while the agent works; tap it to see the latest thought and action log.

---

## How to use each feature

### 1. Agent tab
- **Start / Stop.** Starts or stops the foreground overlay service. If a provider, screen access, overlay access or notification permission is missing, the button walks you to the missing step instead of failing silently.
- **Setup checklist.** Live status for Screen access, Display over other apps and the active Model provider.
- **Memory.** Shows whether loop detection and routine recall are on and which embedding model they use, with a shortcut to add one.
- **Saved routines.** Each successful run with an embedding model configured is stored on-device (newest 24). Rows show the command, step count and use count. **Delete** removes a routine after a confirm tap.

### 2. Models tab
- **Providers list.** Each row shows the display name, model ID, palette label with host, and the embedding model when set. **Use** switches the active provider, **Edit** opens the editor, **Delete** asks for confirmation.
- **Palette preview.** While typing a model ID the editor shows which floating-console palette that model resolves to, with swatch bars.
- **Validation.** Remote endpoints must be HTTPS, a model ID is required, and non-local endpoints need a key. Embedding settings are validated with the same rules but are never required.

### 3. Overlay tab
- **Live preview** of the floating console with your current settings, including the model palette and Gooey Plus mark.
- **Size & shape.** Width, corner radius, opacity.
- **Behaviour.** Auto-collapse while working, start at bottom, reset stored position.
- **Palette.** **Match active model** on by default; turn it off to pick a manual accent colour. Every change applies to the running overlay immediately.

### 4. Prompt tab
- Read-only view of `AgentPrompt.SYSTEM`, the exact system message for every run, with a copy button.
- Loop explanation and privacy limits: password fields skipped, no raw pixels, routines stored locally.

### 5. Floating console
- **Header.** Drag with the grip to move anywhere; the position is remembered. Tap to expand or collapse. `×` stops the service.
- **Model tint.** The console gradient, status label, Send button and Gooey Plus mark follow the active model's palette and restyle live when you switch providers.
- **Toasts.** A short confirmation appears when the console opens and when it closes, alongside the persistent notification.
- **Stopping.** `×` on the console, **Stop agent** in the notification, or **Stop agent** in the app. Sending a new command cancels the current run and starts fresh.

### 6. Loop detection
With an embedding model on, each screen's labels are embedded and compared with the previous screen using cosine similarity:

- Similarity **≥ 0.975** counts as an unchanged screen. The next user message gets a *Note from the engine* telling the model its last actions had little effect and to try a different control, scroll or press Back.
- Three unchanged screens in a row stop the run with a clear "stuck" message instead of burning the remaining steps.
- Any change resets the streak. Embedding calls time out after 8 seconds; a failure is ignored and the run continues.

### 7. Routine recall
- When a run finishes with `done: true` and at least one action, the command, its action trace and the command embedding are saved as a routine.
- A routine whose command is within **≥ 0.90** similarity is refreshed instead of duplicated.
- On a new command, the closest routine at **≥ 0.72** similarity is added to the first user message as a strategy hint, with a warning that the node IDs in it are stale. The planner still reads the current snapshot before acting.

### 8. Model palettes
| Model family | Palette |
| :--- | :--- |
| OpenAI / ChatGPT | Silver-white with charcoal ink |
| Anthropic Claude | Orange |
| Google Gemini | Rainbow gradient |
| DeepSeek | Blue |
| xAI Grok, Llama, Mistral, Qwen, Gemma, Phi, GLM, Kimi, Cohere | Distinct family colours |
| Local or unrecognised | Teal-green fallback |

The app chrome stays black and white. Model colours appear only in the floating console and its Overlay tab preview.

---

## How it works

```
Agent tab (permissions + active provider)
        │
        ▼
Floating console ──► AgentEngine
                        │
        ┌───────────────┼────────────────────────────┐
        ▼               ▼                            ▼
 embed command    chat endpoint               embed screen labels
 (recall routine)  prompt + snapshot           (loop detection)
        │               │                            │
        │               ▼                            │
        │        JSON plan (≤ 8 actions)             │
        │               │                            │
        │               ▼                            │
        │     Accessibility service  ── tap / type / scroll / global actions
        │               │
        │               ▼
        │        fresh snapshot ──► next step … until done or 12 steps
        │               │
        └──────► on done: save routine (command + trace + vector)
```

- **Engine.** `agent/AgentEngine.kt` keeps a bounded conversation: the system prompt, the original task and the latest snapshot pairs (trimmed to 10 messages). An invalid reply is retried once with a correction message; a second failure ends the run with a readable error.
- **Parser.** `agent/AgentPlan.kt` finds the first complete JSON object by tracking brace depth and string state, so prose and code fences around the JSON do not break a run.
- **Snapshot.** `agent/ScreenSnapshot.kt` walks the accessibility tree breadth-first and renders numbered nodes such as `[12] EditText "Search" hint="Search" id=search edit click bounds=[40,180][980,260]`, capped at 140 nodes.
- **Network.** `net/OpenAiClient.kt` is a small OkHttp client for `/chat/completions` and `/embeddings` with no streaming. Remote hosts must be HTTPS.
- **Storage.** SharedPreferences hold providers (keys encrypted individually with Android Keystore AES-GCM), overlay settings and routines. There is no database.

### Project layout

| Path | Role |
| :--- | :--- |
| `app/src/main/java/com/smashsus/agentstudio/MainActivity.kt` | Single-activity Compose entry point, edge-to-edge light bars |
| `.../ui/HomeScreen.kt` | App shell: tab state with animated transitions, flat white dock |
| `.../ui/AgentTab.kt` | Start/Stop, permission launchers, setup checklist, memory status, saved routines |
| `.../ui/ModelsTab.kt` | Provider list, add/edit form with optional embedding settings, validation |
| `.../ui/OverlayTab.kt` | Live overlay preview and customisation controls |
| `.../ui/PromptTab.kt` | System prompt inspector, loop notes and privacy bullets |
| `.../ui/Glass.kt`, `AgentTheme.kt` | Monochrome components, sliders, fields, dock glyphs, theme |
| `.../ui/GooeyPlus.kt` | Compose Gooey Plus mark used in the overlay preview |
| `.../data/ModelPalette.kt` | Model-family → colour palette mapping and white-safe accents |
| `.../overlay/AgentOverlayService.kt` | Foreground service, window flags, drag/resize, live settings, toasts |
| `.../overlay/OverlayPanel.kt` | Programmatic floating console: collapsed bar, console, typing mode, model tint |
| `.../overlay/GooeyPlusView.kt` | Animated Gooey Plus mark drawn in the console header |
| `.../overlay/OverlayRuntime.kt` | Shared running state, live overlay settings and palette flows |
| `.../agent/AgentEngine.kt` | Snapshot → model → parse → act → snapshot loop with optional embedding recall and loop checks |
| `.../agent/LoopDetector.kt` | Turns per-step screen similarity into loop nudges and a stuck stop |
| `.../agent/AgentPrompt.kt` | System prompt, action reference, user-message builders, history trimming |
| `.../agent/AgentPlan.kt` | JSON plan parser and action types |
| `.../agent/ScreenSnapshot.kt` | Accessibility tree to compact model text and embedding text |
| `.../accessibility/AgentAccessibilityService.kt` | Screen capture, gesture dispatch and node actions |
| `.../net/OpenAiClient.kt` | OpenAI-compatible `/chat/completions` and `/embeddings` client |
| `.../data/Provider.kt`, `AgentStore.kt` | Multi-provider storage with optional embedding settings, validation rules, codec, routine storage, legacy migration |
| `.../data/Routines.kt` | Routine model, cosine similarity, recall hints, routine memory, storage codec |
| `.../data/OverlaySettings.kt`, `OverlaySettingsStore.kt` | Overlay customisation model and persistence |
| `.../data/SecretVault.kt` | Android Keystore AES-GCM encryption for API keys |
| `app/src/test/...` | 64 pure-JVM unit tests across 9 classes |

### Tests

```bash
./gradlew :app:testDebugUnitTest
```

| Suite | Tests | Covers |
| :--- | :---: | :--- |
| `AgentPlanParserTest` | 8 | JSON extraction, action parsing, limits, errors |
| `AgentPromptTest` | 8 | Prompt contract, action coverage, routine hint and loop note placement |
| `LoopDetectorTest` | 3 | Streak counting, reset on change, messages |
| `ModelPaletteTest` | 8 | Family mapping, white-background accents and fills |
| `OverlaySettingsTest` | 4 | Clamping, sanitising, flow defaults |
| `ProviderCodecTest` | 7 | Encryption round trips, embedding fields, legacy payloads |
| `RoutinesTest` | 11 | Cosine similarity, recall thresholds, routine memory, codec, provider rules |
| `EmbeddingClientTest` | 7 | `/embeddings` URL resolution, config rules, response parsing |
| `OpenAiClientTest` | 8 | Chat URL resolution, local HTTP rules, chat response parsing |

---

## Build and release

Requirements: JDK 21, Android SDK platform 36 and Gradle 9.3.1 (or use `./gradlew`).

```bash
# Unit tests
./gradlew :app:testDebugUnitTest

# Debug APK -> app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleDebug

# Release APK -> app/build/outputs/apk/release/app-release.apk
./gradlew :app:assembleRelease
```

**Signing.** `debug.keystore` is committed so every debug and release build from CI shares one stable signature and updates install over the top. To sign with your own upload key instead, set repository secrets or environment variables `KEYSTORE_PATH`, `STORE_PASSWORD` and `KEY_PASSWORD`; the release signing config picks them up and falls back to the shared keystore when they are absent.

**Releasing.** The GitHub Actions workflow `.github/workflows/build-apk.yml` runs tests, builds both APKs and uploads them as artifacts on every push to `main`. Pushing a tag matching `v*` runs the same build and then publishes a GitHub Release with `Agent-Studio-v<version>.apk`, `Agent-Studio-v<version>-debug.apk` and `SHA256SUMS.txt`:

```bash
git tag v1.6.0
git push origin v1.6.0
```

---

## Privacy and safety

- Screen snapshots and commands are sent to the active chat provider you configure. The endpoint's own data handling terms apply.
- With an embedding model configured, the command text and the visible screen labels are also sent to the embedding endpoint. Saved routines (command, action trace and embedding vector) stay on the device and can be deleted from the Agent tab.
- API keys are encrypted at rest with an Android Keystore AES-GCM key and sent only to their configured endpoint. They are never placed in prompts.
- The accessibility service skips nodes marked as password fields. It does not read notifications or capture raw pixels.
- The model is instructed never to type passwords, OTP codes, card numbers or banking details, not to confirm purchases, transfers, legal agreements or account deletion unless you explicitly asked for that exact action, and never to claim success it did not see. These are prompt-level guardrails, not a hard technical lock: review what the agent does and stop it if it goes off track.
- Overlay access and Accessibility access can be revoked at any time in Android Settings. This build is text-command screen control only; voice input, vision and background autonomy are not included.

---

## Version history

| Version | Highlights |
| :--- | :--- |
| **1.5.0** | Optional embedding model per provider (`nomic-embed-text`), loop detection, routine recall, saved routines list, memory section in Agent tab, release pipeline with signed release APK and SHA256SUMS |
| 1.4.0 | Black-and-white app theme, Gooey Plus only on the floating console, rewritten system prompt with worked examples, new launcher icon, tab transitions and press feedback |
| 1.3.0 | White background, no cards, flat hairline layout, reveal-only Gooey Plus for a smooth launch |
| 1.2.0 | Model-tinted floating console, Gooey Plus mark, overlay "Match active model", open/close toasts |
| 1.1.0 | Multi-provider store, editable floating overlay, prompt inspector, Square-inspired UI (previous workspace app) |
| 1.0.0 | Initial Agent Studio workspace release (previous app) |

---

## Credits

- Agent direction inspired by [BUADive](https://github.com/AliSharjeell/BUADive).
- Interface lineage inspired by [Square](https://github.com/Lelonio/Square): dock navigation and tactile sliders. No Square code is used.

<div align="center">

**Agent Studio** — your phone, on your word.

[![Download APK](https://img.shields.io/badge/Download_for_Android-Latest_APK-2ea44f?style=for-the-badge&logo=android&logoColor=white)](https://github.com/smashsus/agent-studio/releases/latest)

</div>
