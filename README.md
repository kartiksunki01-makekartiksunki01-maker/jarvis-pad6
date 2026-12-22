# JARVIS Pad 6 — Always-On Multi-AI Android Assistant (v1.1.0)

A native Kotlin + Jetpack Compose Android app engineered specifically for the **Xiaomi Pad 6** (HyperOS, 11-inch 2880×1800 display, landscape split-pane HUD + Split-Screen/Floating Window support).

## Use All AIs Inside the SAME App (No API Key Needed!)
Launch straight into the **Unified Workspace** with persistent keep-alive tabs — switch between AIs instantly with zero reload:
- **Single Mode**: Full-screen **ChatGPT**, **Claude Pro**, **Google Gemini**, or **Antigravity** right inside JARVIS.
- **Split 2× Mode**: Any two live AIs side-by-side on your Xiaomi Pad 6 landscape screen.
- **Council 4× Mode**: All 4 live AIs in a **2×2 grid** inside the same window.
- **Unified Broadcast Bar**: Type or speak once at the bottom and JARVIS injects the prompt directly into the active AI pane(s) (and logs every prompt in **JARVIS Log**).
- **Persistent Cookies**: Sign in once with email/password or magic link inside ChatGPT / Claude Pro; logins stay saved inside JARVIS.
- **Smart Google Sign-In Overlay Sheet**: Because Google blocks `accounts.google.com` OAuth logins inside embedded Android WebViews (`disallowed_useragent`), tapping **Continue with Google** automatically opens a partial-height Chrome Custom Tab sheet right over JARVIS so sign-in finishes smoothly without bypassing Google security.

## Connected AIs
- **ChatGPT (OpenAI)** — `gpt-6.2-sol`, `gpt-6.3-astra`, `gpt-6.1-terra`, `gpt-6-luna`
- **Claude Pro (Anthropic)** — `claude-sonnet-5-6`, `claude-opus-5-6`, `claude-haiku-5-5`, `claude-fable-5-2`
- **Google Gemini** — `gemini-4-hydrogen`, `gemini-4-neon`, `gemini-4-carbon`, `gemini-3.8-flash`, `gemini-3.5-flash-lite`
- **Google Antigravity Managed Agent** — `antigravity-preview-09-2026` via Gemini Interactions API (`v1beta/interactions` + remote cron `v1beta/triggers`)
- **All-AI Council** — live 2×2 in-app broadcast grid (plus optional API-key parallel synthesis inside **JARVIS Log**)
- **Auto Router** — routes every request automatically to the best connected AI

## Sign-In Without API Keys (Account-Safe!)
In **Connect** and **AI Portal**, you get one-tap buttons for:
- **Sign in with Google Gemini**
- **Sign in with Claude Pro**
- **Sign in with ChatGPT**
- **Sign in with Antigravity**

JARVIS uses **Chrome Custom Tabs** (so Google OAuth works without `disallowed_useragent` errors) and **official native Android apps** (`ACTION_SEND` prompt handoff), plus an optional **Dock Inside** split-pane WebView for ChatGPT and Claude.

> **Why no cookie scraping / unofficial OAuth wrappers?** Anthropic and Google explicitly prohibit routing consumer Claude Pro / Google AI Pro / Antigravity OAuth tokens through third-party proxies or wrappers, which can trigger account suspensions. Using official browser tabs & apps keeps your accounts safe while giving instant zero-key access.

For **fully unattended background Council synthesis, live streaming replies, vision analysis, and Antigravity cloud cron triggers**, expand **Power Mode** in **Connect** to add optional API keys (stored encrypted via **Android Keystore AES-256-GCM**), claim free/monthly Gemini AI Studio credits, connect a custom OpenAI-compatible server (OpenRouter / Ollama), or supply your own registered OpenAI `oaiapp_` Client ID for official PKCE **Sign in with ChatGPT**.

## Install on Xiaomi Pad 6
1. Copy `app/build/outputs/apk/debug/app-debug.apk` to your Xiaomi Pad 6 (or install via USB: `adb install -r app/build/outputs/apk/debug/app-debug.apk`).
2. Allow installing from unknown sources if prompted.
3. Open **JARVIS Pad 6 → Connect** and complete the **HyperOS Keep-Alive Wizard**:
   - Grant **Microphone** & **Notifications**
   - Enable **Display over other apps** (for the floating Arc-Reactor HUD bubble)
   - Set **Battery → Unrestricted**
   - Enable **Autostart** in HyperOS Security → Permissions
   - Open Recents → long-press **JARVIS Pad 6** → tap the **Padlock icon** so HyperOS never clears it
4. Optional: Pull down HyperOS Control Center → Edit → add the **JARVIS** Quick Settings Tile.

## Switching Models Anytime
Tap the top mode strip, use the **Active Brain & Model** dropdown, tap the floating HUD chip, or simply **say/type**:
- `"Switch to Claude Opus"`
- `"Use gpt-6.3-astra"`
- `"Ask Gemini Neon what causes auroras"`
- `"Switch to Antigravity Carbon"`
- `"Council mode"` / `"Auto mode"`
