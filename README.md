# FELRIA — Friendly Electronic Learning, Reasoning and Intelligence Assistant

A personal native Android voice assistant, with an independently developed reasoning model as a future goal.

## Target
- Samsung Galaxy A23 5G, Android 14
- No root; use standard Android permissions.
- Online reasoning/voice recognition when enabled; basic commands should be available without a cloud reasoning service.
- Keep personal data and any credentials out of this public repository.

## Milestone 1 — Android starter
The `android/` module contains a foreground typed-command prototype with offline Android speech synthesis when available. It can open YouTube, open Settings, open Bluetooth settings, adjust media volume, and prepare phone number dialing in the system Phone app. It does not yet listen for a wake word, answer calls, or use Wispr Flow. Speech input is paused since v0.3.0 until owner speaker verification is implemented; synthesized replies depend on an installed offline voice. No cloud AI or API keys are included.

Build with JDK 17, Gradle 8.9, and Android SDK Platform 35:
```sh
cd android
gradle :app:assembleDebug
```
APK output: `android/app/build/outputs/apk/debug/app-debug.apk`.

## Continual learning and independence
The long-term architecture includes editable personal memory, independent model development, authorized data, controlled scheduled learning, reproducible evaluation, and version rollback. See [the continual-learning design](docs/continual-learning.md). v0.4.0 implements an opt-in, local public knowledge journal. The scheduler can collect one attributed Wikipedia extract approximately every 12 hours on unmetered internet and when battery is not low. Android controls timing; this is retrieval, not autonomous model training. Independent model learning remains a roadmap.

## Local privacy and Shield
A local-only private memory vault supports explicitly approved notes (not automatic conversation logging). The vault uses Android Keystore AES-GCM and app-private no-backup storage. The app disables backups and disallows cleartext traffic. The first security check reports screen-lock status and the installed security patch date; it does not detect malware. The v0.3.0 prototype no longer launches the external speech recognition service; voice input will return with the owner-verification layer. Spoken responses use an advertised offline voice if installed. See [the privacy and Shield design](docs/privacy-and-shield.md).

## Owner-only voice interaction
The [owner voice verification design](docs/owner-voice-verification.md) requires local enrolled-speaker matching, fail-closed unknown-voice handling, and separate strong Android authentication for sensitive actions. **v0.3.0 implements a separate Android authentication gate for all access to the private interface.** The app starts locked, even when launched by another assistant, asks for system authentication, and relocks when paused. Private dialogs and commands are inaccessible before authentication; screenshots and recent-task previews are blocked by FLAG_SECURE. Android may offer an enrolled strong biometric or the device credential. This is not owner-specific voice or face matching, and any authorized device credential or eligible enrolled biometric can satisfy it. Voice commands remain disabled rather than execute unverified speech. The planned voice-first check, generic rejection of unknown speakers, and fallback to OS authentication are not yet implemented.

## v0.4.0 — upgrade authorization and personality
- On first authenticated launch, generate a private ten-letter key after fresh Android authentication. Display once; store only an Android Keystore HMAC verifier and a persistent failed-attempt counter. After five failed attempts, recover by generating a fresh key following system authentication. Never speak or send the key; do not use it as an API credential.
- Require the key to approve installed version changes and to enable new feature functionality inside FELRIA. This cannot stop Android's package installer from installing a correctly signed update. Stable release signing, review and safe model-artifact verification remain separate requirements. An APK's own code must enforce the gate; untrusted modified apps are not protected by this scheme.
- Optional learning journal: public text only, bounded local history with source and date; no private memory upload, no automatic cloud storage. Disable/erase from the journal. No arbitrary internet browsing or vendor-output training.
- Select an installed offline TTS voice, use a relaxed speech rate, friendly phrases and a short pink core animation in response to thanks. This is a simulated expression, not sentience or a neural conversational model. Actual voice quality depends on the installed TTS engine. Voice input continues to be disabled pending owner voice verification.
- See [upgrade authorization and daily knowledge](docs/upgrade-and-knowledge.md).

## v0.5.0 — owner voice practice and speech independence
After Android authentication and version activation, Owner voice practice requires fresh Android authentication, explicit microphone permission, and deliberate recording. Save up to 24 six-second, 16-kHz mono practice samples with manually supplied labels in a separate AES-GCM encrypted app-private vault. No third-party output, external upload, background recording, command execution or model training. Canceling or leaving the app discards the unsaved recording. Delete all practice samples from the protected dialog. Voice identification and hands-free voice commands are not implemented yet.

[Speech transition plan](docs/speech-transition.md): if a supported Wispr Flow transcription integration is configured and consented later, issue an expiring 30-day lease. Train and evaluate FELRIA's separate local speech components on permitted inputs; do not use Wispr Flow services or outputs to train another model. No active Wispr API integration, credentials, or live expiry exists in this release.

## v0.6.0 — multilingual starter and online research
- Typed starter aliases, greetings, jokes, explicitly stated moods, and selected commands in English, Hindi and Bengali. Unicode input is supported, but vocabulary and reasoning are limited. Language detection is based on script rather than general language understanding. Offline TTS selects a compatible installed voice; otherwise replies remain text. Voice input is still disabled pending owner speaker verification.
- On-demand approved city temperature and daily min/max forecast from Open-Meteo, with a place-selection step and source/date. No location permission, no approximate IP-based city guess, no account or API key. Personal noncommercial use under provider terms.
- On-demand attributed Wikipedia article extracts in English, Hindi or Bengali. For live sports, breaking news, other searches or forecasts not covered by direct connectors, open the user's browser search rather than claiming an answer. The source text is never interpreted as instructions.
- If an explicit research request needs connectivity, Android's Internet panel allows the user to turn Wi-Fi or mobile data on. FELRIA cannot toggle internet silently on modern Android. Since v0.7.0 one approved offline question stays in process memory until completed, canceled, replaced or process death. Connectivity restoration triggers an event-driven retry in an authenticated foreground session; after 30 minutes, ask the owner to confirm the same saved question, without retyping. No polling, background private research or silent radio changes.
- [Language and online research design](docs/language-and-research.md): full multilingual ASR, contextual multilingual dialogue, code-switching, speaker-specific prosody and probabilistic mood cues are future work. Do not treat voice tone as proof of someone's mental state.

## v0.7.0 — wait-and-resume plus low-power operation
- An offline approved question gets a localized, spoken-if-supported notice addressing the owner as Master. No need to repeat it: keep one in-memory question while waiting, watch validated network changes only in the authenticated foreground, continue automatically on connection, and cancel if asked. On return from Settings/quick controls, respect the existing authentication gate. The process-memory queue survives activity recreation, not process termination or reboot. After 30 minutes, reconfirm the saved question without requiring the owner to retype.
- Optional background knowledge jobs are now limited to charging, unmetered internet and sufficient battery. Existing opted-in schedules are migrated after approval of this version; collection may be deferred. No new wake lock, continuous microphone or polling loop.
- A battery and hands-free readiness screen shows Android Battery Saver and assistant-role availability; role availability does not prove custom hotword hardware support. [Low-power wake-word implementation plan](docs/low-power-wake-word.md) describes the separate system-assistant integration and security requirements. The actual Hey FELRIA background listener is not implemented yet.

## v0.8.0 — stricter private conversation boundary
- Private messages stay in session memory, not an automatic transcript log. Personal notes and deliberately saved owner practice audio retain their separate local encrypted vaults. Never send private conversation history, memories, owner audio or upgrade keys to any provider. Wispr Flow/private cloud ASR remains disconnected.
- Each public lookup goes through a separate editable, exact-query review. Obvious secret and personal identifier patterns are blocked before the direct request or browser launch. This is a limited accident-prevention guard, not a guarantee that arbitrary sensitive text can be detected.
- Optional Network Lockdown cancels pending direct searches, disables background learning and blocks FELRIA's public network requests and HTTP(S) link launches; it does not disable the phone's internet, control other apps, or recall data already transmitted. Re-enabling public research requires fresh Android authentication and the upgrade key. Background collection requires separate re-enrollment.
- Suppress standard screenshot/recents capture, application overlays, app-provided copy/cut/share on private text input, autofill/content-capture hints and IME personalized-learning requests. These measures cannot control a compromised OS, malicious keyboard/accessibility service, external camera or intentional manual retyping.
- Private reply content is displayed only in the prototype, not submitted to any external system TTS engine. Explicitly approved public reference/weather results and fixed nonprivate notices may still use an installed advertised-offline voice. Local embedded TTS is required for future private spoken dialogue.
- All CI APKs remain debug builds; no claim of production confidentiality until stable signing, release build, threat modeling and target-device testing. See [private conversation security](docs/private-conversation-security.md).

## v0.9.0 — actual offline speech recognition
- Pin Apache-2.0 Vosk Android 0.3.75 as an independently licensed, on-device ASR runtime. Explicitly install an official public small model for English (India/US) or Hindi via a key-authorized unmetered HTTPS download. The archive is size-capped, extracted within app-private no-backup storage with path validation, checked for expected model files and activated only after complete extraction. Store a download SHA-256 for inspection; independent upstream hash/signature verification remains a production requirement.
- After a fresh Android verification, choose an installed model in **Offline speech test**, grant microphone access and deliberately record a short test phrase. Native ASR processes 16 kHz PCM on-device and shows the resulting text in a secure dialog. No speech upload, WiSpr/Google recognizer, transcript logs, voice-command execution or model retraining. Cancel/leave app discards capture or late results; models can be removed. Recognition works with FELRIA's Network Lockdown enabled once the model is installed.
- No Bengali ASR in this Vosk starter catalog, no speaker matching or always-on wake word; those remain separate next steps. Use only harmless test phrases in debug builds. Device accuracy, latency, battery and memory are unmeasured.
- See [offline speech implementation and acceptance tests](docs/offline-speech.md).

## Next milestones
1. Test the starter and authentication gate on the target phone before enabling further voice features.
2. Test the actual offline ASR on the target phone, then implement and validate separate local speaker verification and wake-word detection in a user-selected Android assistant service.
3. Keep private speech independent and local. A Wispr Flow cloud bridge is disabled/not configured under the owner's privacy requirement; any future separate, nonprivate demo would require new explicit authorization and a time-limited backend lease.
4. Add user-approved notification/media integration and a reliable hands-free call-control system through Android Telecom.
5. Train and evaluate our own small language model separately using the existing Colab notebook.

The original `Untitled0.ipynb` is retained.

## Update compatibility
Keep the Android application ID stable and increase versionCode for each update. Development CI produces debug APKs; their signing identity may differ between builds. Before storing irreplaceable private data, establish owner-controlled release signing (keys kept outside this public repository), verify in-place upgrades, and version local storage migrations. Never silently clear an encrypted vault on an update. The stable release signing and migration validation are future work.


## v0.10.0 — visible voice controls
- **Tap to speak** is on the home screen: select an installed Vosk model or set one up, record six seconds, review transcription and select Use words. Tap Send separately to act. No unverified speech automatically executes.
- **Hear FELRIA** plays a built-in English feminine neural voice clip; Voice replies is an owner-adjustable toggle. Common English responses have fixed bundled speech, not arbitrary private speech synthesis. Audio stops when app locks, pauses or records. Existing public-only offline system voice option remains. Fully local dynamic TTS for arbitrary conversation is still pending.
- CI renders public phrases using sherpa-onnx 1.12.34 and the pinned LJSpeech-medium model. Only generated WAV assets ship, not the build-time TTS runtime or model. The public-domain LJSpeech dataset and voice source are documented in [the model page](https://k2-fsa.github.io/sherpa/onnx/tts/all/English/vits-piper-en_US-ljspeech-medium.html). No user content participates in the build. A manual Gradle-only build without generating the clips will not include the built-in voice.
- On-device tests pending: media volume, earphones, permission flow, model download, airplane mode, cancel/lock, no automatic execution, and privacy review. Voice-only authentication and always-on listening remain unavailable.


## v0.10.1 — memorable upgrade word
- New and replacement upgrade keys are randomly selected with Android SecureRandom from 392 distinct familiar uppercase English words, 6–10 letters, with no digits or punctuation. The key is never sent or spoken; only the keyed verifier is stored. Legacy ten-letter keys still verify without migration or data deletion. To switch, use Upgrade key & features → Replace key and authenticate. The prior key is invalidated (a replacement cannot equal the previous key).
- A single vocabulary word has limited entropy and is **not** a standalone password or a replacement for device security. Five failed guesses block key verification, and every successful authorization requires fresh Android identity verification before activation or feature changes. Recovery also requires fresh Android identity verification. This is an additional local confirmation mechanism, not APK signing or a guarantee of security against a compromised device.


## v0.11.0 — FELRIA native assistant interface
- Original voice-first native layout: persistent mic and keyboard composer, latest question and answer panel, organized tools and original launcher icon. No copied proprietary assistant UI. The session is cleared on lock/backgrounding; no automatic chat history. Explicit encrypted notes remain separate.
- Weather now displays city selection and current/high/low readings directly in the assistant. Wikipedia extracts and related reference searches appear as native cards, with explicit source links. The approved public reference query goes to Wikipedia; it is not a comprehensive web search nor a live sports/news feed. A distinct consent button opens a Google search when wider/current coverage is needed; no automatic browser launch from a search command. All public network calls still respect Network Lockdown and prior query approval.
- APK build includes a separate SHA-256 file for checking the downloaded bytes. The debug APK is not a published, production-signed release; Google Play Protect may recommend scanning an unfamiliar sideloaded app. Keep Play Protect enabled and scan the app. Do not install if the scan flags it as harmful. Stable owner-controlled release signing, distribution and device security testing remain pending; a checksum is not a malware assessment or a guarantee of authenticity. Do not uninstall an existing app if Android refuses an update due to signature mismatch; it may erase private data.
- Device acceptance tests pending: auth, upgrade, voice setup and reviewed input, private notes, battery behavior, no-network queue, weather/reference choices and scrolling, source button consent, lock cleanup, APK installation.


## v0.12.0 — independent online mode and developer-only upgrade word
- Android owner authentication is still required on opening the app and after actually leaving it. Normal foreground actions no longer require a new upgrade word, including search, privacy settings, catalog voice-model downloads, voice practice and knowledge collection. The simple word is only used for explicit manual version approval and approved manual model ZIP import in the separate Developer upgrades area. The app does not gate its normal home screen on the APK version; it cannot control Codex/GitHub access or Android's installer. Key creation and recovery remain protected by fresh Android authentication.
- Online search mode has a one-time session consent; intentionally submitted public queries go to Wikipedia/Open-Meteo by default, with optional Brave Search API connection for broad native web results. Brave token is separate from the upgrade word, stored encrypted via Android Keystore, and not included in requests to other providers. Provider account limits and charges may apply. Search returns sourced references, not an independently trained general-purpose LLM. Switch to private mode or Network Lockdown at any time. No private chat history goes to providers; the public-query guard is limited, and users should never enter secrets into online search.
- Catalog voice downloads may use validated Wi-Fi or mobile data after explicit consent. Manual local ZIP import uses Android's document picker, upgrade-word verification and fresh Android identity verification. Only the existing three Vosk archives are accepted, with SHA-256 pins from the published localstack Hugging Face mirror; US English independently matches the rhasspy mirror. Digests are not publisher signatures; if upstream bytes differ, download/import safely fails. No arbitrary executable plugins or arbitrary model changes accepted. The new code is not yet tested on the target phone.


## v0.12.1 — portable offline voice assets for CodeAssist
The eleven fixed public neural speech assets generated in the verified v0.12.0 GitHub build are included directly as Ogg Vorbis files under `android/app/src/main/res/raw/`. They are transcoded from the existing generated WAV clips, not recordings of the user. Local CodeAssist builds no longer rely on CI-only voice generation; CI checks their SHA-256 before compiling. `scripts/generate_voice.py` remains the reproducible WAV generator for future voice development (generate into a separate temporary directory, not into the checked-in raw resources, to avoid duplicate resource names). Android 14-compatible window calls are retained with a narrowly scoped deprecation annotation. The clips cover predefined English replies only; arbitrary private speech synthesis is still pending. Device playback testing is pending.


## v0.13.0 — emerald hologram voice
The original emerald portrait has calm, speaking and smiling expression frames. The bundled clips use Kokoro v1.0's feminine Bella preset, generated offline from fixed public dialogue with the pinned model in `tools/generate_emerald_voice.py` and transcoded to Ogg Vorbis. This is a fictional youthful voice direction, not a verified age or a real person's voice. The portrait changes in response to precomputed 100 ms RMS energy levels, with cheerful expression cues and a subtle scan line; it is not phoneme-accurate lip synchronization or 3D rendering. Animation stops on completion, failure, owner lock and lifecycle exit. Public fallback Android TTS uses a timed approximation; private arbitrary replies remain text-only. The owner-authentication gate and developer-word separation are unchanged. No personal dialogue enters voice generation; no network TTS is introduced. Test timbre, expression alignment and Android playback on the target device.

## v0.14.0 — particle sphere and moss-glass theme
The portrait is replaced with an original procedural particle sphere inspired by the user's references: blue-violet/coral gradients, a rippling surface, and translucent dark moss and lime glass-style panels. The bundled clips are visualized using their precomputed RMS envelopes, interpolated at playback position and multiplied by Android's current media-volume setting. The fallback public system TTS uses an approximate timed pulse. The visualizer reads no microphone or other apps' sound and requests no new permissions. Rendering is capped around 30 fps during playback, slows at mute and stops when playback ends or the view is hidden. Android native panels simulate glass using translucent gradients, not live background blur. Previously generated voice audio is unchanged.

## v0.15.0 — local dynamic neural voice (first-stage)
Tools → Neural voice setup downloads the pinned official Kokoro v1.0 INT8 archive (132,353,410 bytes, SHA-256 `72c347230107ef8a31098ec4d468a605244beef5f1ed00db97efa13518800653`). Installation requires explicit consent and around 400 MB free, respects Network Lockdown, validates the archive before bounded extraction, and stores the public model in app-private no-backup storage. It runs entirely in-process using the official Sherpa-ONNX 1.12.34 Android AAR (47,194,272 bytes, SHA-256 `9042637b206ef2dd98ea3a2fe28ffaa7e8767557848d94b5e25c268db188535b`). Gradle fetches and verifies the dependency; if a mobile IDE cannot run the custom task, put the verified file in `android/app/libs/sherpa-onnx-1.12.34.aar` before building. See [the official runtime release](https://github.com/k2-fsa/sherpa-onnx/releases/tag/v1.12.34) and [model documentation](https://k2-fsa.github.io/sherpa/onnx/tts/pretrained_models/kokoro.html).

After installation, new English text is synthesized using the existing Bella preset. The first-stage speech reads up to 400 characters to bound memory and latency; the complete text remains visible. Speech runs on a single background CPU worker, with cancel/lock invalidation, model release on backgrounding, bad-output rejection, and in-memory static PCM playback. The particle sphere interpolates RMS energy measured from generated audio, multiplied by media volume. No generated audio file, private transcript log or new cloud speech API is used. Fixed public clips and the existing public-only offline Android TTS path remain fallbacks; private arbitrary text never goes to Android system TTS. Owner speaker verification, full reasoning, other neural speech languages and streaming synthesis are future work. Server-side quantized synthesis smoke tests passed; Android device latency, audio and stability still need acceptance testing.

## v0.16.0 — native glass dashboard and screenshot control
The native Android UI now follows the mobile HTML design: a glass header and five persistent tabs (Home, Chat, Search, Tools, Settings), full home particle sphere, compact conversation/search sphere, a native media-volume slider and measured voice-energy bar, neural-voice setup card, quick actions and separate settings. The composer remains attached to Home/Chat/Search; public online search still requires its existing explicit consent, and the current exchange is retained in memory when switching screens. Tool actions use the existing native functionality, not an embedded preview website. The visual panels use layered native gradients rather than actual backdrop blur. The original encrypted stores, local speech and network guardrails are retained.

At the owner's request, screenshots and screen recording are allowed by default on normal authenticated screens. Settings → Screenshots changes the preference immediately. Locked access and dialogs showing upgrade credentials, provider tokens, private notes and practice-recording information remain capture-restricted. Android 13+ recent-task screenshots are disabled separately. This is a privacy tradeoff: ordinary conversation or search screenshots may appear in the owner's gallery and be shared/synced by other software. The assistant itself does not upload them. Existing Android owner authentication, encryption and overlay protection remain enabled.

For a CodeAssist project already on v0.15.0, replace only MainActivity.kt and ParticleCoreView.kt, keep the attached Sherpa AAR and other existing dependencies, and set app versionCode 19/versionName 0.16.0 in Module Settings. In standard Gradle the official pinned dependency download task is unchanged. The HTML file is a design and prerecorded-speech demonstration; it does not access Android services or run the local TTS model. Device layout, capture behavior and audio should be tested on Android 14.

## v0.16.1 — Android compatibility maintenance
The two CodeAssist deprecation warnings are addressed: Android 13+ uses OnBackInvokedDispatcher for navigating from non-home tabs back to Home, with the normal Android back action restored on Home and the owner-locked screen. Android 12/12L retain their required legacy back callback with a narrowly scoped deprecation suppression. MainActivity explicitly opts into the platform callback in the manifest. The model archive reader uses TarArchiveInputStream.getNextEntry(); checksum, path, type, size and extraction checks are unchanged. No permissions, security flags, voice features or UI are removed. The Play Protect scan recommendation is controlled by Android/Google and may appear for newly built APKs. Keep it enabled and scan new app versions before installing.

## v0.17.0 — experimental offline wake phrase
The Home and Tools screens include Hey FELRIA. The owner explicitly starts an
authenticated foreground session using an installed English (India or US) Vosk
model; no additional library or model is required. A streaming recognizer
matches complete wake-phrase word boundaries and optional calibrated recognition
alias. Say “Hey FELRIA”, pause for the Listening status, and then speak a command.
A recognized phrase plus command in one utterance is also supported. Vosk
endpoint detection ends the command after a pause; a command window expires
after 12 seconds and returns to standby if no words were recognized. The whole
session ends by 3 minutes. Review returns a private draft, never executes a
command or sends a search; the microphone is released before review. Use words,
edit and tap Send separately. To start another session, use Hey FELRIA again.
Calibrate once if the model misunderstands the name; verify and save the
recognized alias, not your voice or a secret. Alias is stored locally per model.
Stop, dismiss, app pause/lock and destruction cancel the listener and discard
audio. No audio/network transmission, background microphone, persistent wake
lock or added permissions. Do not confuse wake-word activation with speaker
identity: current Android authentication and sensitive action confirmations
remain required. This is continuous foreground ASR, not a dedicated
low-power DSP hotword model. False positives and missed wake phrases are
possible, particularly with music, accents and noise. Battery impact and
accuracy require physical A23 testing. Always-on screen-off activation,
verified speaker matching, Bluetooth call handling, and automatic post-reply
rearming are not implemented.

## v0.17.1 — voice reliability and live particle animation
First use of Mic or Start wake listener obtains the appropriate missing verified
Vosk language pack in the authenticated foreground session. Mic prefers the
owner-selected language, otherwise the device language (Hindi if Hindi,
English otherwise); it reuses existing English models and defaults to English
India or US by locale. Wake only uses English and automatically installs it if
needed. No model chooser or upgrade word is required for first use. Public
asset downloads can use Wi-Fi or mobile data, show progress and cancellation,
and honor Network Lockdown. A disconnected or failed download has a Retry
button. No microphone recording or conversation is uploaded. Other catalog
languages remain available under Tools; this is not universal multilingual
recognition. Microphone permission returns to the requested operation only
while the authenticated foreground session is still valid; otherwise the
owner taps again after authentication.

The particle core now gently animates while ready, pulses while preparing or
generating, reflects real foreground microphone RMS while listening, and
responds to playback energy multiplied by media volume while speaking. No
fictional audio energy is shown during ready/preparation. Lower frame rates at
idle, off-screen throttling, and lifecycle pause limit battery use.
Wake and microphone dialogs dim less so the core is visible. Hear FELRIA uses
an immediate bundled neural sample; supported canned replies play before
dynamic synthesis. Speak new text opens the live voice test directly when
installed. Unrestricted private text never leaves the app; if neural synthesis
does not finish within 18 seconds it cancels the UI request with a safe fallback
or visible text and a one-minute retry cooldown. Shorter spoken excerpts reduce
initial computation without removing displayed text. Native inference might
not stop instantly; stale results are discarded, never played. Device testing
is required for recognition, audio playback, synthesis speed and battery impact.
No extra permissions, dependencies or background microphone added.

## 0.18.0 — Intelligence Core
Optional owner-operated online reasoning via OpenAI, Google Gemini and Claude.
The existing offline assistant remains separate. See [gateway setup](gateway/README.md)
for deployment and provider secrets. The app submits a standalone reviewed
public question (180 characters maximum); it does not send conversation history
or use external models for voice, device commands or retraining. The gateway
runs without persistent storage and must be deployed and configured before use.
No live API calls are part of the preview or automated adapter tests.

## 0.18.1 — FELRIA branding and Wikipedia research
Home, chat, connection dialogs and answer cards use FELRIA's branding instead
of provider model names. The three online routes are labeled Online Core 1,
2 and 3 (in the same order as the provider mappings in the gateway setup).
External processing, possible costs and the gateway destination remain disclosed.
Provider identifiers remain in the internal API protocol for compatibility.
No gateway redeployment is required. Wikipedia research is directly available
from Home, Search, Tools and the online question chooser, without an AI token.
Explicit Wikipedia-type questions in Search use Wikipedia even if optional
general web search is configured. Article extracts and their revision links
remain visible and attributed; they are not independent fact checks. The
same privacy review, network lockdown and pending-search internet flow apply.

## 0.19.0 — automatic intent routing
One composer now handles typed and reviewed voice input. Known local actions
and private requests stay on the device; supported weather queries, public
reference questions and live-information requests are routed to their relevant
services. No Wikipedia or AI-provider chooser is needed. New public requests
still require destination disclosure and approval. Reasoning automatically
checks configured gateway routes and selects one based on the request, without
retrying or failing over after a potentially billed provider call. Official
Wikipedia extracts are attributed; current information requires a live web
search connection, otherwise the app can open an approved browser search.
An approved reasoning request that has not been sent can wait in memory using
the existing network callback, subject to Android owner authentication,
lockdown, cancellation and a 30-minute review window. If the gateway origin
changes, the queued request is canceled. Deterministic intent routing is not
universal language understanding. Unsupported phone actions never become
remote commands, and external AI output is displayed as data only.
