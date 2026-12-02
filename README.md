# Max Ai (`com.max.ai`)

Offline-first Android AI Voice Assistant built in **Kotlin + Jetpack Compose** with a custom **Pulse Voice Orb** UI and **Google OAuth 2.0 (Browser / Custom Tabs)** for Online Gemini — no manual API key required.

## Architecture
- **Offline-First Core**:
  - `VoiceInputManager`: Android `SpeechRecognizer` with `EXTRA_PREFER_OFFLINE` support.
  - `VoiceOutputManager`: Android `TextToSpeech` with utterance state tracking.
  - `DeviceActionExecutor`: Offline actions (open installed apps, toggle flashlight, set alarms, check battery/time/date, save/read offline notes).
  - `OfflineBrainEngine`: Local action routing + math/conversational fallback + `LocalLlmProvider` hook for MediaPipe / `llama.cpp`.
- **Online Gemini (OAuth 2.0, Zero API Keys)**:
  - `AuthRepository` + `GoogleOAuthConfig`: AppAuth PKCE browser sign-in (`com.max.ai:/oauth2redirect`) with `EncryptedSharedPreferences` token storage.
  - `OnlineGeminiEngine`: Calls Gemini `generateContent` using the OAuth Bearer token.

## Setup Google Browser Login (OAuth 2.0)
1. Open [Google Cloud Console](https://console.cloud.google.com/) -> **APIs & Services -> Credentials**.
2. Enable **Generative Language API**.
3. Create **OAuth client ID** -> Application type: **Android**, Package name: `com.max.ai`, and add your debug/release SHA-1 fingerprint.
4. Paste the generated Client ID into `app/src/main/java/com/max/ai/auth/GoogleOAuthConfig.kt` (`CLIENT_ID`).
5. Open the project in Android Studio (or build with Gradle) and run on an Android device.
