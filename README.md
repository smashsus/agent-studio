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
- **Stays out of the way.** A floating console shows status and recent actions, collapses to a slim top bar while the agent works, and only takes keyboard focus while you are typing a command.
- **Stops when you say so.** Press `×` on the console, use **Stop agent** in the notification, or press **Stop agent** in the app. Sending a new command while one is running cancels the old run and starts fresh.

### First release scope

This first APK is **screen control with text commands**. Voice input, local speech recognition, screenshots/vision and subscription-CLI sign-in are not included yet.

## How it works

```
Home (permissions + endpoint)  ->  floating console (command)  ->  AgentEngine
                                                                     |
                     model endpoint  <-  prompt + screen tree  ->  JSON plan
                                                                     |
                     Accessibility service  <-  tap / type / scroll / global actions
                                                                     |
                     fresh screen tree  ->  next step ... until done or 12 steps
```

The agent loop is a small Kotlin coroutine in `agent/AgentEngine.kt`. It keeps a bounded conversation (system prompt, original task, and the latest snapshots), retries once when a reply is not valid JSON, and stops after 12 steps or when the model marks the task done.

### Project layout

| Path | Responsibility |
| --- | --- |
| `app/src/main/java/com/smashsus/agentstudio/ui/` | Compose home screen: setup status, provider form, start/stop |
| `.../overlay/AgentOverlayService.kt` | Foreground service, overlay window flags, notification, lifecycle |
| `.../overlay/OverlayPanel.kt` | Programmatic floating console: collapsed bar, console, typing mode |
| `.../agent/AgentEngine.kt` | Snapshot → model → parse → act → snapshot loop |
| `.../agent/AgentPrompt.kt` | System prompt, action reference and history trimming |
| `.../agent/AgentPlan.kt` | JSON plan parser and action types |
| `.../agent/ScreenSnapshot.kt` | Accessibility tree to compact model-readable text |
| `.../accessibility/AgentAccessibilityService.kt` | Screen capture, gesture dispatch and node actions |
| `.../net/OpenAiClient.kt` | OpenAI-compatible `/chat/completions` client |
| `.../data/` | SharedPreferences config and Android Keystore-encrypted API key |

## Requirements

- Android 8.0 (API 26) or newer.
- An OpenAI-compatible chat completions endpoint, model ID and API key. HTTPS is required for remote hosts; plain HTTP is allowed only for localhost and private LAN addresses so a local model server can be used.
- The model needs to follow a strict JSON-only response format reliably. Tool/function-calling support is not required. Vision is not required because the agent reads the accessibility tree rather than screenshots.

## Install and set up

1. Install the debug APK from the [GitHub Actions artifact](../../actions) for the latest `main` build (or build it yourself — see below).
2. Open **Agent Studio**.
3. **Screen access:** tap **Enable** and turn on Agent Studio under Android Accessibility settings. This lets it read visible controls and perform gestures. Password fields are excluded from snapshots.
4. **Display over other apps:** tap **Allow** and grant the permission. This is required for the floating console.
5. **Model connection:** enter the API endpoint (for example `https://api.openai.com/v1`), the model ID, and the API key. Tap **Save**. The key is encrypted with Android Keystore and is never placed in prompts.
6. Tap **Start agent**. Allow notifications when asked (Android 13+) so the foreground console has a visible notification.
7. The console appears over the screen. Tap **Type a command…**, enter something like `Open YouTube, search for lofi hip hop and play the first result`, and tap **Send**.

While the agent works, the console collapses to a top bar. Tap it to see the latest thought and action log; tap **MINIMIZE** to fold it again.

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

- Screen snapshots and commands are sent to the model endpoint you configure. The endpoint's own data handling terms apply.
- API keys are encrypted at rest with an Android Keystore AES-GCM key and sent only to the configured endpoint.
- The accessibility service skips nodes marked as password fields. It does not read notifications or capture raw pixels.
- The model is instructed not to enter payment details or confirm purchases, transfers, legal agreements or account deletion unless you explicitly asked for that exact action. That is a prompt-level guardrail, not a hard technical lock: review what the agent is doing and stop it if it goes off track.
- Overlay access and Accessibility access can be revoked at any time in Android Settings.

## Credits

- Inspired by [BUADive](https://github.com/AliSharjeell/BUADive) by Ali Sharjeell: a fast, local-first computer-use agent for desktop. Agent Studio brings the same DOM-first, act-and-recheck idea to Android's accessibility tree.
- Fonts: Space Grotesk and JetBrains Mono (SIL Open Font License).
