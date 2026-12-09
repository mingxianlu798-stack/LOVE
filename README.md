# Aiqing Shiji (爱情拾记)

A local-first Android AI companion app built with Kotlin, Jetpack Compose, Room, and an offline 3D VRM/GLB rendering stage (`Three.js` + `@pixiv/three-vrm`).

一款注重隐私、100% 本地数据留存的 Android 伴侣应用，采用 Kotlin + Jetpack Compose + Room + 离线 3D VRM/GLB 实时渲染引擎构建。

## Features / 核心特性

- **100% Local Privacy / 纯本地隐私优先**: No accounts, no forced cloud telemetry. Conversations, memory neurons, diaries, and API keys stay strictly on your device, with one-tap JSON backup & restore.
- **Synaptic Memory & Evening Diary / 类脑联想记忆与晚间日记**: Builds a local associative memory constellation with traceable original messages and generates daily journals grounded in real conversations.
- **Offline 3D VRM/GLB Stage / 离线 3D 实时舞台**: Renders standard `.vrm` and `.glb` models offline with natural blinking, breathing, SpringBone hair physics, gaze tracking, mood-driven BlendShapes, and bone-mounted 3D accessories.
- **Pluggable Microkernel Architecture / 一核多肢扩展架构**: Bring your own OpenAI-compatible LLM endpoint (e.g., DeepSeek) and optional self-hosted AI Creative Hub for 3-pick-1 image generation and asset hot-loading.
- **Bilingual UI / 中英文界面切换**: Switch between System, Simplified Chinese, and English directly in Settings.

## Getting Started / 快速开始

1. Clone this repository and open it in Android Studio (or build via Gradle: `./gradlew :app:assembleDebug`).
2. Launch the app and open **Settings**:
   - Choose your preferred **Language** (`System` / `简体中文` / `English`).
   - Enter your own OpenAI-compatible **API Key**, **Base URL**, and **Model Name** (stored locally on your device only).
   - *(Optional)* Configure your self-hosted **AI Creative Hub** `BASE_URL` and `Bearer Token` to enable 3-pick-1 image generation and remote 3D asset sync.

## Security & Privacy Notice / 隐私与安全说明

- No personal API keys, server URLs, bearer tokens, or private screenshots are included in this repository.
- Never commit `.env`, `local.properties`, release keystores (`*.jks`), or exported backups containing API keys.

## License

MIT License — see [LICENSE](LICENSE) for details.
